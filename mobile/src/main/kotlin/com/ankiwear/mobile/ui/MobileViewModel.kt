package com.ankiwear.mobile.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.ankiwear.mobile.anki.AnkiDroidBridge
import com.ankiwear.mobile.data.MobileSyncConfig
import com.ankiwear.mobile.data.MobileSyncStore
import com.ankiwear.mobile.sync.PhoneSyncManager
import com.ankiwear.mobile.sync.WatchConnectionInfo
import com.ankiwear.shared.model.DeckSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class MobileUiState(
    val isAnkiDroidInstalled: Boolean = false,
    val hasAnkiPermission: Boolean = false,
    val watchInfo: WatchConnectionInfo = WatchConnectionInfo(false),
    val decks: List<DeckSummary> = emptyList(),
    val isSyncing: Boolean = false,
    val statusBanner: String? = null
)

class MobileViewModel(
    private val ankiBridge: AnkiDroidBridge,
    private val syncStore: MobileSyncStore,
    private val syncManager: PhoneSyncManager
) : ViewModel() {

    val config: StateFlow<MobileSyncConfig> = syncStore.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MobileSyncConfig())

    private val _uiState = MutableStateFlow(MobileUiState())
    val uiState: StateFlow<MobileUiState> = _uiState.asStateFlow()

    init {
        refreshAll()
    }

    fun refreshAll() {
        viewModelScope.launch {
            val installed = ankiBridge.isAnkiDroidInstalled()
            val permitted = ankiBridge.hasPermission()
            val watchInfo = syncManager.getConnectedWatchInfo()
            val decks = if (installed && permitted) ankiBridge.fetchDecks() else emptyList()

            _uiState.update {
                it.copy(
                    isAnkiDroidInstalled = installed,
                    hasAnkiPermission = permitted,
                    watchInfo = watchInfo,
                    decks = decks
                )
            }
        }
    }

    fun syncToWatchNow() {
        if (_uiState.value.isSyncing) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, statusBanner = "Обмен с часами и AnkiDroid…") }
            val result = syncManager.syncTwoWayFromPhone()
            val decks = if (ankiBridge.hasPermission()) ankiBridge.fetchDecks() else emptyList()
            val watch = syncManager.getConnectedWatchInfo()
            _uiState.update {
                it.copy(
                    isSyncing = false,
                    statusBanner = result.summary,
                    decks = decks,
                    watchInfo = watch
                )
            }
        }
    }

    fun toggleDeck(deckId: Long) {
        viewModelScope.launch {
            syncStore.toggleDeckSelection(deckId)
        }
    }

    fun selectAllDecks() {
        viewModelScope.launch {
            syncStore.clearDeckSelection()
        }
    }

    fun setLimitPreset(maxPerDeck: Int) {
        viewModelScope.launch {
            syncStore.setCardLimits(
                maxPerDeck = maxPerDeck,
                maxTotal = (maxPerDeck * 12).coerceIn(500, 1200)
            )
        }
    }

    class Factory(
        private val ankiBridge: AnkiDroidBridge,
        private val syncStore: MobileSyncStore,
        private val syncManager: PhoneSyncManager
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            MobileViewModel(ankiBridge, syncStore, syncManager) as T
    }
}
