package com.ankiwear.wear.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.wear.compose.material3.AppScaffold
import androidx.wear.compose.navigation.SwipeDismissableNavHost
import androidx.wear.compose.navigation.composable
import androidx.wear.compose.navigation.rememberSwipeDismissableNavController
import com.ankiwear.shared.engine.DeckTreeBuilder
import com.ankiwear.wear.ui.screens.DeckListScreen
import com.ankiwear.wear.ui.screens.ReviewScreen
import com.ankiwear.wear.ui.screens.SessionCompleteScreen
import com.ankiwear.wear.ui.screens.SettingsScreen
import com.ankiwear.wear.ui.viewmodel.WearMainViewModel

object WearRoutes {
    const val DECKS = "decks"
    const val FOLDER_ARG = "path"
    const val FOLDER = "folder/{$FOLDER_ARG}"
    const val REVIEW = "review"
    const val COMPLETE = "complete"
    const val SETTINGS = "settings"

    fun folderRoute(fullDeckPath: String): String =
        "folder/${Uri.encode(fullDeckPath)}"
}

/**
 * Каждый экран подписывается ТОЛЬКО на нужные ему StateFlow внутри своего composable-маршрута,
 * чтобы ответ на карточку не вызывал перекомпозицию всего NavHost и скрытых экранов в backstack.
 */
@Composable
fun AnkiWearNavHost(viewModel: WearMainViewModel) {
    val navController = rememberSwipeDismissableNavController()

    AppScaffold(timeText = {}) {
        SwipeDismissableNavHost(
            navController = navController,
            startDestination = WearRoutes.DECKS
        ) {
            composable(WearRoutes.DECKS) {
                val deckRoots by viewModel.deckRoots.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val pendingCount by viewModel.pendingReviewCount.collectAsStateWithLifecycle()
                val syncState by viewModel.syncState.collectAsStateWithLifecycle()

                DeckListScreen(
                    nodes = deckRoots,
                    parentNode = null,
                    settings = settings,
                    pendingReviewCount = pendingCount,
                    syncState = syncState,
                    onOpenFolder = { folderNode ->
                        navController.navigate(WearRoutes.folderRoute(folderNode.deck.name))
                    },
                    onStudyDeck = { deck ->
                        viewModel.startDeck(deck) {
                            navController.navigate(WearRoutes.REVIEW)
                        }
                    },
                    onSyncClick = viewModel::triggerSyncNow,
                    onLoadDemoClick = viewModel::loadDemoDeck,
                    onSettingsClick = { navController.navigate(WearRoutes.SETTINGS) },
                    onDismissSyncBanner = viewModel::clearSyncBanner
                )
            }

            composable(WearRoutes.FOLDER) { backStackEntry ->
                val deckRoots by viewModel.deckRoots.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val pendingCount by viewModel.pendingReviewCount.collectAsStateWithLifecycle()
                val syncState by viewModel.syncState.collectAsStateWithLifecycle()

                val encodedPath = backStackEntry.arguments?.getString(WearRoutes.FOLDER_ARG).orEmpty()
                val decodedPath = remember(encodedPath) { Uri.decode(encodedPath) }
                val currentFolder = remember(deckRoots, decodedPath) {
                    DeckTreeBuilder.findNodeByPath(deckRoots, decodedPath)
                }

                DeckListScreen(
                    nodes = currentFolder?.children.orEmpty(),
                    parentNode = currentFolder,
                    settings = settings,
                    pendingReviewCount = pendingCount,
                    syncState = syncState,
                    onOpenFolder = { subFolder ->
                        navController.navigate(WearRoutes.folderRoute(subFolder.deck.name))
                    },
                    onStudyDeck = { deck ->
                        viewModel.startDeck(deck) {
                            navController.navigate(WearRoutes.REVIEW)
                        }
                    },
                    onSyncClick = viewModel::triggerSyncNow,
                    onLoadDemoClick = viewModel::loadDemoDeck,
                    onSettingsClick = { navController.navigate(WearRoutes.SETTINGS) },
                    onDismissSyncBanner = viewModel::clearSyncBanner
                )
            }

            composable(WearRoutes.REVIEW) {
                val session by viewModel.session.collectAsStateWithLifecycle()
                val cardsNotCached by viewModel.sessionCardsNotCached.collectAsStateWithLifecycle()
                val settings by viewModel.settings.collectAsStateWithLifecycle()

                val activeSession = session
                if (activeSession != null) {
                    ReviewScreen(
                        session = activeSession,
                        cardsNotCached = cardsNotCached,
                        settings = settings,
                        onRevealAnswer = viewModel::revealAnswer,
                        onRate = { ease ->
                            viewModel.rateCard(ease) {
                                navController.navigate(WearRoutes.COMPLETE) {
                                    popUpTo(WearRoutes.REVIEW) { inclusive = true }
                                }
                            }
                        },
                        onPreviousCard = viewModel::stepBackInReview,
                        onSyncNow = {
                            viewModel.triggerSyncNow()
                            navController.popBackStack(WearRoutes.DECKS, inclusive = false)
                        },
                        onBackToDecks = { navController.popBackStack() }
                    )
                }
            }

            composable(WearRoutes.COMPLETE) {
                val done by viewModel.session.collectAsStateWithLifecycle()
                val pendingCount by viewModel.pendingReviewCount.collectAsStateWithLifecycle()

                SessionCompleteScreen(
                    deckTitle = done?.deckTitle ?: "Колода",
                    reviewedCount = done?.reviewedCount ?: 0,
                    againCount = done?.againCount ?: 0,
                    canGoPrevious = done?.canUndo == true,
                    pendingSyncCount = pendingCount,
                    onPreviousCard = {
                        viewModel.undoLastReview {
                            navController.navigate(WearRoutes.REVIEW) {
                                popUpTo(WearRoutes.COMPLETE) { inclusive = true }
                            }
                        }
                    },
                    onSyncNow = {
                        viewModel.triggerSyncNow()
                        navController.popBackStack()
                    },
                    onBackToDecks = {
                        navController.popBackStack()
                    }
                )
            }

            composable(WearRoutes.SETTINGS) {
                val settings by viewModel.settings.collectAsStateWithLifecycle()

                SettingsScreen(
                    settings = settings,
                    onCycleFontSize = viewModel::cycleFontSize,
                    onToggleHaptics = viewModel::toggleHaptics,
                    onToggleIntervals = viewModel::toggleShowIntervals,
                    onCycleDailyGoal = viewModel::cycleDailyGoal,
                    onLoadDemoDeck = {
                        viewModel.loadDemoDeck()
                        navController.popBackStack(WearRoutes.DECKS, inclusive = false)
                    }
                )
            }
        }
    }
}
