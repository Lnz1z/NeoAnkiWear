package com.ankiwear.wear

import android.app.Application
import com.ankiwear.wear.data.db.AnkiWearDatabase
import com.ankiwear.wear.data.settings.WearSettingsRepository
import com.ankiwear.wear.data.sync.WearSyncClient
import com.ankiwear.wear.feedback.WatchHaptics

/**
 * Лёгкий Application с ленивой инициализацией зависимостей (без тяжёлых DI-фреймворков):
 * быстрый холодный старт и минимальный расход RAM на Galaxy Watch.
 */
class AnkiWearApp : Application() {

    val database: AnkiWearDatabase by lazy { AnkiWearDatabase.getInstance(this) }
    val settingsRepository: WearSettingsRepository by lazy { WearSettingsRepository(this) }
    val haptics: WatchHaptics by lazy { WatchHaptics(this) }
    val syncClient: WearSyncClient by lazy {
        WearSyncClient(
            context = this,
            dao = database.dao(),
            settingsRepo = settingsRepository
        )
    }
}
