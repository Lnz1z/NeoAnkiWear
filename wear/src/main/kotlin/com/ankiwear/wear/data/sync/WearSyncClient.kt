package com.ankiwear.wear.data.sync

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.ankiwear.shared.engine.DemoDeckFactory
import com.ankiwear.shared.model.PendingReview
import com.ankiwear.shared.model.ReviewBatch
import com.ankiwear.shared.model.SyncAck
import com.ankiwear.shared.model.SyncRequest
import com.ankiwear.shared.model.SyncSnapshot
import com.ankiwear.shared.protocol.SyncPayloadCodec
import com.ankiwear.shared.protocol.WearSyncProtocol
import com.ankiwear.wear.complication.DueCardsComplicationService
import com.ankiwear.wear.data.db.AnkiWearDao
import com.ankiwear.wear.data.db.CardEntity
import com.ankiwear.wear.data.db.DeckEntity
import com.ankiwear.wear.data.settings.WearSettingsRepository
import com.ankiwear.wear.tile.AnkiTileService
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext

sealed interface WatchSyncUiState {
    data object Idle : WatchSyncUiState
    data class Syncing(val message: String) : WatchSyncUiState
    data class Done(val message: String) : WatchSyncUiState
    data class Error(val message: String) : WatchSyncUiState
}

/**
 * Управляет энергоэффективной двусторонней синхронизацией с компаньоном на телефоне (AnkiDroid)
 * через Wear OS Data Layer API.
 */
class WearSyncClient(
    private val context: Context,
    private val dao: AnkiWearDao,
    private val settingsRepo: WearSettingsRepository
) {
    private val messageClient by lazy { Wearable.getMessageClient(context) }
    private val dataClient by lazy { Wearable.getDataClient(context) }
    private val capabilityClient by lazy { Wearable.getCapabilityClient(context) }
    private val nodeClient by lazy { Wearable.getNodeClient(context) }

    private val _uiState = MutableStateFlow<WatchSyncUiState>(WatchSyncUiState.Idle)
    val uiState: StateFlow<WatchSyncUiState> = _uiState.asStateFlow()

    suspend fun findPhoneNodeId(): String? = withContext(Dispatchers.IO) {
        runCatching {
            val info = capabilityClient
                .getCapability(WearSyncProtocol.CAPABILITY_PHONE, CapabilityClient.FILTER_REACHABLE)
                .await()
            val capable = info.nodes.firstOrNull { it.isNearby } ?: info.nodes.firstOrNull()
            if (capable != null) return@runCatching capable.id

            val connected = nodeClient.connectedNodes.await()
            (connected.firstOrNull { it.isNearby } ?: connected.firstOrNull())?.id
        }.getOrNull()
    }

    /**
     * Полная двусторонняя синхронизация по нажатию пользователя на часах.
     */
    suspend fun syncNow(): Boolean = withContext(Dispatchers.IO) {
        _uiState.value = WatchSyncUiState.Syncing("Поиск телефона…")

        val phoneNodeId = findPhoneNodeId()
        if (phoneNodeId == null) {
            val pulledCached = pullLatestSnapshotFromDataLayer(force = true)
            if (pulledCached) {
                _uiState.value = WatchSyncUiState.Done("Загружено из буфера")
                return@withContext true
            }
            _uiState.value = WatchSyncUiState.Error("Телефон не найден.\nОткройте AnkiWear на телефоне")
            return@withContext false
        }

        val syncStartedAt = System.currentTimeMillis()
        val sentOk = runCatching {
            val pending = dao.getAllPendingReviews().map { it.toModel() }
            if (pending.isNotEmpty()) {
                _uiState.value = WatchSyncUiState.Syncing("Отправка ${pending.size} отв…")
                sendReviewBatch(phoneNodeId, pending, requestFreshSnapshot = true)
            } else {
                _uiState.value = WatchSyncUiState.Syncing("Запрос из AnkiDroid…")
                val req = SyncRequest(
                    requestedAtMs = syncStartedAt,
                    maxCardsPerDeck = WearSyncProtocol.DEFAULT_MAX_CARDS_PER_DECK,
                    maxTotalCards = WearSyncProtocol.DEFAULT_MAX_TOTAL_CARDS
                )
                val payload = SyncPayloadCodec.encodeSyncRequest(req)
                messageClient
                    .sendMessage(phoneNodeId, WearSyncProtocol.PATH_MSG_SYNC_REQUEST, payload)
                    .await()
            }
            _uiState.value = WatchSyncUiState.Syncing("Ждём ответ AnkiDroid…")
            true
        }.getOrElse { error ->
            _uiState.value = WatchSyncUiState.Error(
                "Ошибка связи: ${error.localizedMessage ?: "Bluetooth"}"
            )
            false
        }

        if (!sentOk) return@withContext false

        // Страховка на случай, если система Wear OS задержала onDataChanged в фоне:
        // через 3.5 сек проверяем DataClient напрямую, если снимок ещё не пришёл.
        delay(3_500L)
        if (_uiState.value is WatchSyncUiState.Syncing) {
            val pulled = pullLatestSnapshotFromDataLayer(force = false)
            if (!pulled && _uiState.value is WatchSyncUiState.Syncing) {
                val pendingLeft = dao.countPendingReviews()
                _uiState.value = if (pendingLeft > 0) {
                    WatchSyncUiState.Error("Нет ответа от телефона.\nОткройте AnkiWear на телефоне")
                } else {
                    WatchSyncUiState.Done("Актуально")
                }
            }
        }
        true
    }

    /**
     * Ответ на команду телефона `/ankiwear/v1/pull_reviews`:
     * сразу отправляет все накопленные оценки на телефон, чтобы телефон применил их в AnkiDroid
     * и выслал свежую порцию карточек обратно.
     */
    suspend fun respondToPhonePullRequest(phoneNodeId: String) = withContext(Dispatchers.IO) {
        runCatching {
            val pending = dao.getAllPendingReviews().map { it.toModel() }
            sendReviewBatch(
                phoneNodeId = phoneNodeId,
                reviews = pending,
                requestFreshSnapshot = true
            )
        }
    }

    /**
     * Тихая пакетная отправка оценок при выходе из экрана/приложения (onStop) или завершении колоды.
     */
    suspend fun flushPendingReviewsQuietly() = withContext(Dispatchers.IO) {
        val pending = dao.getAllPendingReviews().map { it.toModel() }
        if (pending.isEmpty()) return@withContext

        val phoneNodeId = findPhoneNodeId() ?: return@withContext
        runCatching {
            sendReviewBatch(phoneNodeId, pending, requestFreshSnapshot = true)
        }
    }

    private suspend fun sendReviewBatch(
        phoneNodeId: String,
        reviews: List<PendingReview>,
        requestFreshSnapshot: Boolean
    ) {
        val batch = ReviewBatch(
            sentAtMs = System.currentTimeMillis(),
            reviews = reviews,
            requestFreshSnapshot = requestFreshSnapshot
        )
        val compressed = SyncPayloadCodec.encodeReviewBatch(batch)
        if (compressed.size <= WearSyncProtocol.MAX_DIRECT_MESSAGE_BYTES) {
            messageClient
                .sendMessage(phoneNodeId, WearSyncProtocol.PATH_MSG_SUBMIT_REVIEWS, compressed)
                .await()
        } else {
            val request = PutDataMapRequest.create(WearSyncProtocol.PATH_REVIEWS_UPLOAD_DATA).apply {
                dataMap.putAsset(WearSyncProtocol.KEY_PAYLOAD_ASSET, Asset.createFromBytes(compressed))
                dataMap.putLong(WearSyncProtocol.KEY_TIMESTAMP, batch.sentAtMs)
            }.asPutDataRequest().setUrgent()
            dataClient.putDataItem(request).await()
        }
    }

    /**
     * Атомарно применяет полученный с телефона снимок AnkiDroid:
     * 1) Сначала удаляет подтверждённые телефоном reviewId (исключает гонку ACK vs DataItem).
     * 2) Оставшиеся ещё не отправленные оценки аккуратно вычитает и из карточек, и из счётчиков колод.
     */
    suspend fun applyIncomingSnapshot(snapshot: SyncSnapshot) = withContext(Dispatchers.IO) {
        if (snapshot.acceptedReviewIds.isNotEmpty()) {
            dao.deletePendingReviewsByIds(snapshot.acceptedReviewIds)
        }

        val remainingPending = dao.getAllPendingReviews()
        val pendingDoneKeys = remainingPending
            .filter { it.ease > 1 }
            .map { "${it.noteId}:${it.cardOrd}" }
            .toSet()

        val filteredCards = snapshot.cards.filterNot { it.cardKey in pendingDoneKeys }
        val deckEntities = snapshot.decks.map { DeckEntity.fromModel(it) }
        val cardEntities = filteredCards.map { CardEntity.fromModel(it) }

        dao.replaceSnapshot(deckEntities, cardEntities)

        // Если какие-то локальные оценки ещё не успели уйти в AnkiDroid — уменьшаем счётчики локально
        if (pendingDoneKeys.isNotEmpty()) {
            val allDecks = dao.getAllDecksOnce()
            for (pending in remainingPending) {
                if (pending.ease <= 1) continue
                dao.decrementDeckDue(pending.deckId)
                val leaf = allDecks.firstOrNull { it.id == pending.deckId }
                if (leaf != null) {
                    var path = leaf.name
                    while (path.contains("::")) {
                        path = path.substringBeforeLast("::")
                        val parent = allDecks.firstOrNull { it.name == path }
                        if (parent != null) dao.decrementDeckDue(parent.id)
                    }
                }
            }
        }

        settingsRepo.updateSyncMetadata(
            totalDue = snapshot.totalDueAllDecks.coerceAtLeast(filteredCards.size),
            syncedAtMs = snapshot.generatedAtMs,
            sourceInfo = snapshot.sourceInfo
        )
        requestWatchSurfacesRefresh()
        _uiState.value = WatchSyncUiState.Done("Карточек: ${filteredCards.size}")
    }

    suspend fun applyIncomingAck(ack: SyncAck) = withContext(Dispatchers.IO) {
        if (ack.acceptedReviewIds.isNotEmpty()) {
            dao.deletePendingReviewsByIds(ack.acceptedReviewIds)
        }
        val err = ack.errorMessage
        if (err != null) {
            _uiState.value = WatchSyncUiState.Error(err)
        } else if (ack.appliedCount > 0) {
            _uiState.value = WatchSyncUiState.Done("В AnkiDroid: +${ack.appliedCount}")
        }
    }

    suspend fun pullLatestSnapshotFromDataLayer(force: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val lastKnownSyncMs = settingsRepo.getSnapshot().lastSyncAtMs
            val uri = Uri.Builder()
                .scheme("wear")
                .path(WearSyncProtocol.PATH_SNAPSHOT_DATA)
                .build()
            val items = dataClient.getDataItems(uri).await()
            var applied = false
            try {
                for (item in items) {
                    val dataMap = DataMapItem.fromDataItem(item).dataMap
                    val itemTimestamp = dataMap.getLong(WearSyncProtocol.KEY_TIMESTAMP, 0L)
                    if (!force && itemTimestamp > 0L && itemTimestamp <= lastKnownSyncMs) {
                        continue
                    }
                    val asset = dataMap.getAsset(WearSyncProtocol.KEY_PAYLOAD_ASSET) ?: continue
                    val bytes = readAssetBytes(asset) ?: continue
                    val snapshot = SyncPayloadCodec.decodeSnapshot(bytes)
                    applyIncomingSnapshot(snapshot)
                    applied = true
                }
            } finally {
                items.release()
            }
            applied
        }.getOrDefault(false)
    }

    suspend fun readAssetBytes(asset: Asset): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val result = dataClient.getFdForAsset(asset).await()
            try {
                result.inputStream.use { it.readBytes() }
            } finally {
                result.release()
            }
        }.getOrNull()
    }

    suspend fun loadDemoDeck() = withContext(Dispatchers.IO) {
        val snapshot = DemoDeckFactory.createDemoSnapshot(System.currentTimeMillis())
        dao.clearPendingReviews()
        dao.replaceSnapshot(
            decks = snapshot.decks.map { DeckEntity.fromModel(it) },
            cards = snapshot.cards.map { CardEntity.fromModel(it) }
        )
        settingsRepo.updateSyncMetadata(
            totalDue = snapshot.totalDueAllDecks,
            syncedAtMs = snapshot.generatedAtMs,
            sourceInfo = snapshot.sourceInfo
        )
        requestWatchSurfacesRefresh()
        _uiState.value = WatchSyncUiState.Done("Демо-колода загружена")
    }

    fun clearStatusMessage() {
        _uiState.value = WatchSyncUiState.Idle
    }

    fun requestWatchSurfacesRefresh() {
        runCatching {
            TileService.getUpdater(context).requestUpdate(AnkiTileService::class.java)
        }
        runCatching {
            ComplicationDataSourceUpdateRequester.create(
                context = context,
                complicationDataSourceComponent = ComponentName(
                    context,
                    DueCardsComplicationService::class.java
                )
            ).requestUpdateAll()
        }
    }
}
