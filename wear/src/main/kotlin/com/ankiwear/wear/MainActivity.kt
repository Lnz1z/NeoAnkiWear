package com.ankiwear.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import com.ankiwear.wear.ui.navigation.AnkiWearNavHost
import com.ankiwear.wear.ui.theme.AnkiWearTheme
import com.ankiwear.wear.ui.viewmodel.WearMainViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: WearMainViewModel by viewModels {
        val app = application as AnkiWearApp
        WearMainViewModel.Factory(
            dao = app.database.dao(),
            settingsRepo = app.settingsRepository,
            syncClient = app.syncClient,
            haptics = app.haptics
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        setContent {
            AnkiWearTheme {
                AnkiWearNavHost(viewModel = viewModel)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Однократное обновление плитки/компликации и пакетная отправка оценок по Bluetooth
        viewModel.onAppBackgrounded()
    }
}
