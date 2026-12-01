package com.ankiwear.wear.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalDate

private val Context.wearPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ankiwear_watch_prefs"
)

enum class CardFontSize(val labelRu: String, val scale: Float) {
    SMALL("Мелкий", 0.88f),
    MEDIUM("Средний", 1.0f),
    LARGE("Крупный", 1.15f);

    fun next(): CardFontSize = when (this) {
        SMALL -> MEDIUM
        MEDIUM -> LARGE
        LARGE -> SMALL
    }

    companion object {
        fun fromName(name: String?): CardFontSize =
            entries.firstOrNull { it.name == name } ?: MEDIUM
    }
}

data class WearSettings(
    val fontSize: CardFontSize = CardFontSize.MEDIUM,
    val hapticsEnabled: Boolean = true,
    val showIntervalHints: Boolean = false,
    val dailyGoal: Int = 30,
    val todayReviewed: Int = 0,
    val cachedTotalDue: Int = 0,
    val lastSyncAtMs: Long = 0L,
    val lastSyncSource: String = ""
)

/**
 * Хранит лёгкие настройки и сводные счётчики для Tile и Complication.
 * Tile и Complication читают ТОЛЬКО DataStore — без открытия Room и пробуждения CPU.
 */
class WearSettingsRepository(private val context: Context) {

    private object Keys {
        val FONT_SIZE = stringPreferencesKey("font_size")
        val HAPTICS = booleanPreferencesKey("haptics_enabled")
        val SHOW_INTERVALS = booleanPreferencesKey("show_intervals")
        val DAILY_GOAL = intPreferencesKey("daily_goal")
        val TODAY_EPOCH_DAY = longPreferencesKey("today_epoch_day")
        val TODAY_REVIEWED = intPreferencesKey("today_reviewed")
        val CACHED_TOTAL_DUE = intPreferencesKey("cached_total_due")
        val LAST_SYNC_AT_MS = longPreferencesKey("last_sync_at_ms")
        val LAST_SYNC_SOURCE = stringPreferencesKey("last_sync_source")
    }

    val settingsFlow: Flow<WearSettings> = context.wearPrefsDataStore.data.map { prefs ->
        val today = LocalDate.now().toEpochDay()
        val storedDay = prefs[Keys.TODAY_EPOCH_DAY] ?: today
        val reviewedToday = if (storedDay == today) (prefs[Keys.TODAY_REVIEWED] ?: 0) else 0

        WearSettings(
            fontSize = CardFontSize.fromName(prefs[Keys.FONT_SIZE]),
            hapticsEnabled = prefs[Keys.HAPTICS] ?: true,
            showIntervalHints = prefs[Keys.SHOW_INTERVALS] ?: false,
            dailyGoal = prefs[Keys.DAILY_GOAL] ?: 30,
            todayReviewed = reviewedToday,
            cachedTotalDue = prefs[Keys.CACHED_TOTAL_DUE] ?: 0,
            lastSyncAtMs = prefs[Keys.LAST_SYNC_AT_MS] ?: 0L,
            lastSyncSource = prefs[Keys.LAST_SYNC_SOURCE] ?: ""
        )
    }

    suspend fun getSnapshot(): WearSettings = settingsFlow.first()

    suspend fun cycleFontSize() {
        context.wearPrefsDataStore.edit { prefs ->
            val current = CardFontSize.fromName(prefs[Keys.FONT_SIZE])
            prefs[Keys.FONT_SIZE] = current.next().name
        }
    }

    suspend fun setHapticsEnabled(enabled: Boolean) {
        context.wearPrefsDataStore.edit { it[Keys.HAPTICS] = enabled }
    }

    suspend fun setShowIntervalHints(show: Boolean) {
        context.wearPrefsDataStore.edit { it[Keys.SHOW_INTERVALS] = show }
    }

    suspend fun cycleDailyGoal() {
        context.wearPrefsDataStore.edit { prefs ->
            val current = prefs[Keys.DAILY_GOAL] ?: 30
            val next = when (current) {
                20 -> 30
                30 -> 50
                50 -> 100
                else -> 20
            }
            prefs[Keys.DAILY_GOAL] = next
        }
    }

    suspend fun recordCardReviewed(deltaDue: Int = -1) {
        val today = LocalDate.now().toEpochDay()
        context.wearPrefsDataStore.edit { prefs ->
            val storedDay = prefs[Keys.TODAY_EPOCH_DAY] ?: today
            val currentToday = if (storedDay == today) (prefs[Keys.TODAY_REVIEWED] ?: 0) else 0
            prefs[Keys.TODAY_EPOCH_DAY] = today
            prefs[Keys.TODAY_REVIEWED] = (currentToday + 1).coerceAtLeast(0)

            val currentDue = prefs[Keys.CACHED_TOTAL_DUE] ?: 0
            prefs[Keys.CACHED_TOTAL_DUE] = (currentDue + deltaDue).coerceAtLeast(0)
        }
    }

    suspend fun undoCardReviewed(restoreDue: Boolean) {
        val today = LocalDate.now().toEpochDay()
        context.wearPrefsDataStore.edit { prefs ->
            val storedDay = prefs[Keys.TODAY_EPOCH_DAY] ?: today
            if (storedDay == today) {
                val currentToday = prefs[Keys.TODAY_REVIEWED] ?: 0
                prefs[Keys.TODAY_REVIEWED] = (currentToday - 1).coerceAtLeast(0)
            }
            if (restoreDue) {
                val currentDue = prefs[Keys.CACHED_TOTAL_DUE] ?: 0
                prefs[Keys.CACHED_TOTAL_DUE] = currentDue + 1
            }
        }
    }

    suspend fun updateSyncMetadata(
        totalDue: Int,
        syncedAtMs: Long,
        sourceInfo: String
    ) {
        context.wearPrefsDataStore.edit { prefs ->
            prefs[Keys.CACHED_TOTAL_DUE] = totalDue.coerceAtLeast(0)
            prefs[Keys.LAST_SYNC_AT_MS] = syncedAtMs
            prefs[Keys.LAST_SYNC_SOURCE] = sourceInfo
        }
    }
}
