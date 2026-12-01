package com.ankiwear.mobile.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.ankiwear.shared.protocol.WearSyncProtocol
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.mobileSyncDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ankiwear_mobile_sync"
)

data class MobileSyncConfig(
    val selectedDeckIds: Set<Long> = emptySet(), // Пустой набор = синхронизировать все колоды с карточками
    val maxCardsPerDeck: Int = WearSyncProtocol.DEFAULT_MAX_CARDS_PER_DECK,
    val maxTotalCards: Int = WearSyncProtocol.DEFAULT_MAX_TOTAL_CARDS,
    val lastSyncAtMs: Long = 0L,
    val lastSyncSummary: String = "Ещё не синхронизировано",
    val totalReviewsAppliedToAnki: Int = 0
)

/**
 * Хранилище настроек компаньона и журнала применённых reviewId (гарантия идемпотентности).
 */
class MobileSyncStore(private val context: Context) {

    private object Keys {
        val SELECTED_DECK_IDS = stringSetPreferencesKey("selected_deck_ids")
        val MAX_CARDS_PER_DECK = intPreferencesKey("max_cards_per_deck")
        val MAX_TOTAL_CARDS = intPreferencesKey("max_total_cards")
        val LAST_SYNC_AT_MS = longPreferencesKey("last_sync_at_ms")
        val LAST_SYNC_SUMMARY = stringPreferencesKey("last_sync_summary")
        val TOTAL_REVIEWS_APPLIED = intPreferencesKey("total_reviews_applied")
        val APPLIED_REVIEW_IDS = stringPreferencesKey("applied_review_ids_fifo")
    }

    val configFlow: Flow<MobileSyncConfig> = context.mobileSyncDataStore.data.map { prefs ->
        val selected = prefs[Keys.SELECTED_DECK_IDS]
            ?.mapNotNull { it.toLongOrNull() }
            ?.toSet()
            ?: emptySet()

        MobileSyncConfig(
            selectedDeckIds = selected,
            maxCardsPerDeck = prefs[Keys.MAX_CARDS_PER_DECK] ?: WearSyncProtocol.DEFAULT_MAX_CARDS_PER_DECK,
            maxTotalCards = prefs[Keys.MAX_TOTAL_CARDS] ?: WearSyncProtocol.DEFAULT_MAX_TOTAL_CARDS,
            lastSyncAtMs = prefs[Keys.LAST_SYNC_AT_MS] ?: 0L,
            lastSyncSummary = prefs[Keys.LAST_SYNC_SUMMARY] ?: "Ещё не синхронизировано",
            totalReviewsAppliedToAnki = prefs[Keys.TOTAL_REVIEWS_APPLIED] ?: 0
        )
    }

    suspend fun getConfig(): MobileSyncConfig = configFlow.first()

    suspend fun toggleDeckSelection(deckId: Long) {
        context.mobileSyncDataStore.edit { prefs ->
            val current = prefs[Keys.SELECTED_DECK_IDS]?.toMutableSet() ?: mutableSetOf()
            val key = deckId.toString()
            if (!current.add(key)) {
                current.remove(key)
            }
            prefs[Keys.SELECTED_DECK_IDS] = current
        }
    }

    suspend fun clearDeckSelection() {
        context.mobileSyncDataStore.edit { it.remove(Keys.SELECTED_DECK_IDS) }
    }

    suspend fun setCardLimits(maxPerDeck: Int, maxTotal: Int) {
        context.mobileSyncDataStore.edit { prefs ->
            prefs[Keys.MAX_CARDS_PER_DECK] = maxPerDeck.coerceIn(10, 200)
            prefs[Keys.MAX_TOTAL_CARDS] = maxTotal.coerceIn(20, 500)
        }
    }

    suspend fun getAppliedReviewIds(): Set<String> {
        val raw = context.mobileSyncDataStore.data.first()[Keys.APPLIED_REVIEW_IDS].orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',').filter { it.isNotBlank() }.toSet()
    }

    suspend fun markReviewsApplied(newIds: List<String>, appliedDelta: Int) {
        if (newIds.isEmpty()) return
        context.mobileSyncDataStore.edit { prefs ->
            val existing = prefs[Keys.APPLIED_REVIEW_IDS]
                .orEmpty()
                .split(',')
                .filter { it.isNotBlank() }
                .toMutableList()
            val existingSet = existing.toHashSet()
            for (id in newIds) {
                if (existingSet.add(id)) {
                    existing.add(id)
                }
            }
            // Храним скользящее окно из последних 2000 reviewId
            val trimmed = if (existing.size > 2000) existing.takeLast(2000) else existing
            prefs[Keys.APPLIED_REVIEW_IDS] = trimmed.joinToString(",")
            prefs[Keys.TOTAL_REVIEWS_APPLIED] = (prefs[Keys.TOTAL_REVIEWS_APPLIED] ?: 0) + appliedDelta
        }
    }

    suspend fun recordSyncOutcome(summary: String, syncedAtMs: Long = System.currentTimeMillis()) {
        context.mobileSyncDataStore.edit { prefs ->
            prefs[Keys.LAST_SYNC_AT_MS] = syncedAtMs
            prefs[Keys.LAST_SYNC_SUMMARY] = summary
        }
    }
}
