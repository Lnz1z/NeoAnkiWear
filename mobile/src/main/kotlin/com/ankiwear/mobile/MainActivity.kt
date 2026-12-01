package com.ankiwear.mobile

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ankiwear.mobile.anki.FlashCardsContract
import com.ankiwear.mobile.ui.MobileDashboardScreen
import com.ankiwear.mobile.ui.MobileViewModel

private val GoogleFallbackDarkScheme = darkColorScheme(
    primary = Color(0xFFA8C7FA),
    onPrimary = Color(0xFF062E6F),
    primaryContainer = Color(0xFF0842A0),
    onPrimaryContainer = Color(0xFFD3E3FD),
    secondary = Color(0xFF81C995),
    onSecondary = Color(0xFF072711),
    background = Color(0xFF111318),
    onBackground = Color(0xFFE3E3E3),
    surface = Color(0xFF111318),
    onSurface = Color(0xFFE3E3E3),
    surfaceVariant = Color(0xFF1E2228),
    onSurfaceVariant = Color(0xFFC4C7C5),
    outlineVariant = Color(0xFF2F353F),
    error = Color(0xFFF28B82),
    onError = Color(0xFF601410)
)

class MainActivity : ComponentActivity() {

    private val viewModel: MobileViewModel by viewModels {
        val app = application as AnkiWearMobileApp
        MobileViewModel.Factory(
            ankiBridge = app.ankiBridge,
            syncStore = app.syncStore,
            syncManager = app.syncManager
        )
    }

    private val requestAnkiPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.refreshAll()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            val context = LocalContext.current
            val colorScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context)
            } else {
                GoogleFallbackDarkScheme
            }

            MaterialTheme(colorScheme = colorScheme) {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val config by viewModel.config.collectAsStateWithLifecycle()

                MobileDashboardScreen(
                    uiState = uiState,
                    config = config,
                    onRequestPermission = {
                        requestAnkiPermissionLauncher.launch(FlashCardsContract.PERMISSION_READ_WRITE)
                    },
                    onRefresh = viewModel::refreshAll,
                    onSyncNow = viewModel::syncToWatchNow,
                    onToggleDeck = viewModel::toggleDeck,
                    onSelectAllDecks = viewModel::selectAllDecks,
                    onSelectLimit = viewModel::setLimitPreset
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshAll()
    }
}
