package com.ankiwear.wear.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ankiwear.shared.engine.DeckNode
import com.ankiwear.shared.engine.DeckTreeBuilder
import com.ankiwear.shared.engine.DemoDeckFactory
import com.ankiwear.shared.engine.OfflineReviewSessionEngine
import com.ankiwear.shared.engine.ReviewSessionState
import com.ankiwear.shared.model.AnkiEase
import com.ankiwear.shared.model.DeckSummary
import com.ankiwear.wear.data.db.AnkiWearDao
import com.ankiwear.wear.data.db.CardEntity
import com.ankiwear.wear.data.db.PendingReviewEntity
import com.ankiwear.wear.data.settings.WearSettings
import com.ankiwear.wear.data.settings.WearSettingsRepository
import com.ankiwear.wear.data.sync.WatchSyncUiState
import com.ankiwear.wear.data.sync.WearSyncClient
import com.ankiwear.wear.feedback.WatchHaptics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class WearMainViewModel(
    private val dao: AnkiWearDao,
    private val settingsRepo: WearSettingsRepository,
    private val syncClient: WearSyncClient,
    private val haptics: WatchHaptics
) : ViewModel() {

    val decks: StateFlow<List<DeckSummary>> = dao.observeDecks()
        .map { entities -> entities.map { it.toModel() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Дерево колод Anki строится на Dispatchers.Default, не нагружая UI-поток часов.
     */
    val deckRoots: StateFlow<List<DeckNode>> = dao.observeDecks()
        .map { entities -> DeckTreeBuilder.buildRoots(entities.map { it.toModel() }) }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val pendingReviewCount: StateFlow<Int> = dao.observePendingReviewCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val settings: StateFlow<WearSettings> = settingsRepo.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WearSettings())

    val syncState: StateFlow<WatchSyncUiState> = syncClient.uiState

    private val _session = MutableStateFlow<ReviewSessionState?>(null)
    val session: StateFlow<ReviewSessionState?> = _session.asStateFlow()

    private val _sessionCardsNotCached = MutableStateFlow(false)
    val sessionCardsNotCached: StateFlow<Boolean> = _sessionCardsNotCached.asStateFlow()

    @Volatile
    private var surfacesDirty: Boolean = false

    init {
        viewModelScope.launch {
            syncClient.pullLatestSnapshotFromDataLayer()
        }
    }

    fun startDeck(deck: DeckSummary, onReady: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val allDecks = dao.getAllDecksOnce()
            val prefix = "${deck.name}::"
            val targetDeckIds = allDecks
                .filter { it.id == deck.id || it.name.startsWith(prefix) }
                .map { it.id }
                .ifEmpty { listOf(deck.id) }

            val cards = dao.getCardsForDecks(targetDeckIds).map { it.toModel() }
            _sessionCardsNotCached.value = cards.isEmpty() && deck.totalDue > 0

            val newSession = OfflineReviewSessionEngine.start(
                deckId = deck.id,
                deckTitle = deck.shortName,
                cards = cards,
                nowMs = System.currentTimeMillis()
            )
            _session.value = newSession
            launch(Dispatchers.Main) { onReady() }
        }
    }

    fun revealAnswer() {
        val current = _session.value ?: return
        if (!current.isAnswerShown) {
            haptics.lightTick(settings.value.hapticsEnabled)
            _session.value = OfflineReviewSessionEngine.revealAnswer(current)
        }
    }

    /**
     * Кнопка «Назад» в режиме решения карточек:
     * - если открыт ответ — возвращает к самой карточке (вопросу);
     * - если открыт вопрос — возвращает к вопросу прошлой карточки.
     */
    fun stepBackInReview() {
        val current = _session.value ?: return
        if (current.isAnswerShown) {
            haptics.lightTick(settings.value.hapticsEnabled)
            _session.value = OfflineReviewSessionEngine.hideAnswer(current)
        } else {
            undoLastReview()
        }
    }

    fun rateCard(ease: AnkiEase, onSessionCompleted: () -> Unit) {
        val current = _session.value ?: return
        val card = current.currentCard ?: return
        val result = OfflineReviewSessionEngine.answerCurrent(
            state = current,
            ease = ease,
            nowMs = System.currentTimeMillis()
        ) ?: return

        haptics.confirmTick(settings.value.hapticsEnabled)
        _session.value = result.nextState
        surfacesDirty = true

        val isDemoCard = DemoDeckFactory.isDemoDeckId(card.deckId)
        val isAgain = ease == AnkiEase.AGAIN

        viewModelScope.launch(Dispatchers.IO) {
            val deckIdsToDecrement = if (!isAgain) resolveDeckAndAncestorIds(card.deckId) else emptyList()
            dao.recordAnswerTransaction(
                pendingReview = if (!isDemoCard) PendingReviewEntity.fromModel(result.pendingReview) else null,
                cardKeyToDelete = if (!isAgain) card.cardKey else null,
                deckIdsToDecrement = deckIdsToDecrement
            )
            settingsRepo.recordCardReviewed(deltaDue = if (isAgain) 0 else -1)

            if (result.nextState.isComplete) {
                if (surfacesDirty) {
                    surfacesDirty = false
                    syncClient.requestWatchSurfacesRefresh()
                }
                if (!isDemoCard) {
                    syncClient.flushPendingReviewsQuietly()
                }
                launch(Dispatchers.Main) { onSessionCompleted() }
            }
        }
    }

    fun undoLastReview(onRestored: (() -> Unit)? = null) {
        val current = _session.value ?: return
        val undoResult = OfflineReviewSessionEngine.undoLast(
            state = current,
            nowMs = System.currentTimeMillis()
        ) ?: return

        val restoredCard = undoResult.restoredState.currentCard
        val wasAgain = undoResult.wasAgain

        haptics.lightTick(settings.value.hapticsEnabled)
        _session.value = undoResult.restoredState
        surfacesDirty = true
        onRestored?.invoke()

        viewModelScope.launch(Dispatchers.IO) {
            val deckIdsToIncrement = if (restoredCard != null && !wasAgain) {
                resolveDeckAndAncestorIds(restoredCard.deckId)
            } else {
                emptyList()
            }
            dao.undoAnswerTransaction(
                reviewIdToDelete = undoResult.cancelledReviewId,
                cardToRestore = if (restoredCard != null && !wasAgain) CardEntity.fromModel(restoredCard) else null,
                deckIdsToIncrement = deckIdsToIncrement
            )
            settingsRepo.undoCardReviewed(restoreDue = !wasAgain)
        }
    }

    private suspend fun resolveDeckAndAncestorIds(cardDeckId: Long): List<Long> {
        val allDecks = dao.getAllDecksOnce()
        val ids = mutableListOf(cardDeckId)
        val leaf = allDecks.firstOrNull { it.id == cardDeckId }
        if (leaf != null) {
            var path = leaf.name
            while (path.contains("::")) {
                path = path.substringBeforeLast("::")
                val parent = allDecks.firstOrNull { it.name == path }
                if (parent != null) ids.add(parent.id)
            }
        }
        return ids
    }

    fun triggerSyncNow() {
        viewModelScope.launch {
            syncClient.syncNow()
        }
    }

    fun onAppBackgrounded() {
        viewModelScope.launch {
            if (surfacesDirty) {
                surfacesDirty = false
                syncClient.requestWatchSurfacesRefresh()
            }
            syncClient.flushPendingReviewsQuietly()
        }
    }

    fun loadDemoDeck() {
        viewModelScope.launch {
            syncClient.loadDemoDeck()
        }
    }

    fun cycleFontSize() {
        viewModelScope.launch { settingsRepo.cycleFontSize() }
    }

    fun toggleHaptics() {
        viewModelScope.launch {
            val next = !settings.value.hapticsEnabled
            settingsRepo.setHapticsEnabled(next)
            if (next) haptics.lightTick(true)
        }
    }

    fun toggleShowIntervals() {
        viewModelScope.launch {
            settingsRepo.setShowIntervalHints(!settings.value.showIntervalHints)
        }
    }

    fun cycleDailyGoal() {
        viewModelScope.launch { settingsRepo.cycleDailyGoal() }
    }

    fun clearSyncBanner() {
        syncClient.clearStatusMessage()
    }

    class Factory(
        private val dao: AnkiWearDao,
        private val settingsRepo: WearSettingsRepository,
        private val syncClient: WearSyncClient,
        private val haptics: WatchHaptics
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            WearMainViewModel(dao, settingsRepo, syncClient, haptics) as T
    }
}
