package com.ankiwear.wear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.items
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.ankiwear.shared.engine.DeckNode
import com.ankiwear.shared.model.DeckSummary
import com.ankiwear.wear.data.settings.WearSettings
import com.ankiwear.wear.data.sync.WatchSyncUiState
import com.ankiwear.wear.ui.components.bezelScrollable
import com.ankiwear.wear.ui.theme.GoogleWearColors

private val RootDeckShape = RoundedCornerShape(20.dp)
private val SubdeckShape = RoundedCornerShape(16.dp)
private val BannerShape = RoundedCornerShape(18.dp)

/**
 * Экран колод и подтем в стиле Google Wear OS Material 3.
 *
 * Оптимизации 60 FPS на Galaxy Watch 6:
 * - Нет динамического EdgeButton в ScreenScaffold (ноль re-measure/relayout списка на каждом кадре скролла)
 * - Компактные строки без тяжёлых offscreen-слоёв
 * - Синхронный поворотный безель dispatchRawDelta
 */
@Composable
fun DeckListScreen(
    nodes: List<DeckNode>,
    parentNode: DeckNode?,
    settings: WearSettings,
    pendingReviewCount: Int,
    syncState: WatchSyncUiState,
    onOpenFolder: (DeckNode) -> Unit,
    onStudyDeck: (DeckSummary) -> Unit,
    onSyncClick: () -> Unit,
    onLoadDemoClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onDismissSyncBanner: () -> Unit
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }
    var showCompleted by remember { mutableStateOf(false) }

    val (activeNodes, completedNodes) = remember(nodes) {
        nodes.partition {
            it.deck.totalDue > 0 || (it.hasChildren && it.children.any { c -> c.deck.totalDue > 0 })
        }
    }

    LaunchedEffect(parentNode?.deck?.name) {
        focusRequester.requestFocus()
    }

    val isInsideFolder = parentNode != null

    ScreenScaffold(
        scrollState = listState,
        timeText = { TimeText() }
    ) { contentPadding ->
        ScalingLazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(GoogleWearColors.Background)
                .bezelScrollable(listState, focusRequester),
            state = listState,
            contentPadding = PaddingValues(
                top = 26.dp,
                bottom = 38.dp,
                start = 10.dp,
                end = 10.dp
            ),
            verticalArrangement = Arrangement.spacedBy(if (isInsideFolder) 4.dp else 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "header") {
                ListHeader {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = parentNode?.deck?.shortName ?: "AnkiWear",
                            color = GoogleWearColors.OnSurface,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        val sub = if (parentNode == null) {
                            "Сегодня ${settings.todayReviewed} из ${settings.dailyGoal}"
                        } else {
                            "${parentNode.directChildrenCount} тем"
                        }
                        Text(
                            text = sub,
                            color = GoogleWearColors.TextMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            if (parentNode == null && syncState !is WatchSyncUiState.Idle) {
                item(key = "sync_banner") {
                    GoogleSyncBanner(
                        syncState = syncState,
                        onClick = onDismissSyncBanner
                    )
                }
            }

            // Внутри главной колоды — компактная Google-кнопка «Учить всё» сверху
            if (parentNode != null && parentNode.deck.totalDue > 0) {
                item(key = "study_all_btn") {
                    GooglePillAction(
                        text = "Учить всё",
                        bg = GoogleWearColors.Primary,
                        fg = GoogleWearColors.OnPrimary,
                        onClick = { onStudyDeck(parentNode.deck) }
                    )
                }
            }

            if (nodes.isEmpty()) {
                if (parentNode == null) {
                    item(key = "empty_card") {
                        GoogleEmptyOnboarding(onLoadDemoClick = onLoadDemoClick)
                    }
                }
            } else {
                items(
                    items = activeNodes,
                    key = { it.deck.name }
                ) { node ->
                    GoogleDeckItem(
                        node = node,
                        compact = isInsideFolder,
                        onClick = {
                            if (node.hasChildren) {
                                onOpenFolder(node)
                            } else if (node.deck.totalDue > 0) {
                                onStudyDeck(node.deck)
                            }
                        }
                    )
                }

                if (completedNodes.isNotEmpty()) {
                    if (activeNodes.isNotEmpty()) {
                        item(key = "toggle_completed") {
                            GooglePillAction(
                                text = if (showCompleted) {
                                    "Скрыть изученные"
                                } else {
                                    "Изученные (${completedNodes.size})"
                                },
                                bg = GoogleWearColors.SurfaceDim,
                                fg = GoogleWearColors.TextMuted,
                                onClick = { showCompleted = !showCompleted }
                            )
                        }
                    }

                    if (showCompleted || activeNodes.isEmpty()) {
                        items(
                            items = completedNodes,
                            key = { "done_${it.deck.name}" }
                        ) { node ->
                            GoogleDeckItem(
                                node = node,
                                compact = isInsideFolder,
                                onClick = {
                                    if (node.hasChildren) onOpenFolder(node)
                                }
                            )
                        }
                    }
                }
            }

            if (parentNode == null) {
                item(key = "sync_btn") {
                    val label = when {
                        syncState is WatchSyncUiState.Syncing -> "Обновление…"
                        pendingReviewCount > 0 -> "Синхр. · $pendingReviewCount"
                        else -> "Синхр."
                    }
                    GooglePillAction(
                        text = label,
                        bg = GoogleWearColors.Primary,
                        fg = GoogleWearColors.OnPrimary,
                        onClick = onSyncClick
                    )
                }

                item(key = "settings_btn") {
                    GooglePillAction(
                        text = "Настройки",
                        bg = GoogleWearColors.Surface,
                        fg = GoogleWearColors.OnSurfaceVariant,
                        onClick = onSettingsClick
                    )
                }
            }
        }
    }
}

@Composable
private fun GoogleDeckItem(
    node: DeckNode,
    compact: Boolean,
    onClick: () -> Unit
) {
    val deck = node.deck
    val hasDue = deck.totalDue > 0
    val isFolder = node.hasChildren
    val enabled = hasDue || isFolder

    val shape = if (compact) SubdeckShape else RootDeckShape
    val bg = if (enabled) GoogleWearColors.Surface else GoogleWearColors.SurfaceDim
    val vPad = if (compact) 7.dp else 10.dp
    val hPad = if (compact) 11.dp else 13.dp
    val titleSize = if (compact) 11.5.sp else 13.sp
    val titleLineHeight = if (compact) 13.5.sp else 15.5.sp

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg, shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = hPad, vertical = vPad),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = deck.shortName,
                color = if (enabled) GoogleWearColors.OnSurface else GoogleWearColors.TextMuted,
                fontSize = titleSize,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = titleLineHeight
            )
            if (isFolder) {
                Text(
                    text = "${node.directChildrenCount} тем",
                    color = GoogleWearColors.TextMuted,
                    fontSize = 9.5.sp
                )
            }
        }

        Spacer(modifier = Modifier.width(6.dp))

        if (hasDue) {
            AnkiCounters(deck = deck, compact = compact)
        } else {
            Text(
                text = "✓",
                color = GoogleWearColors.AnkiReview,
                fontSize = if (compact) 11.5.sp else 12.5.sp,
                fontWeight = FontWeight.Medium
            )
        }

        if (isFolder) {
            Spacer(modifier = Modifier.width(3.dp))
            Text(
                text = "›",
                color = GoogleWearColors.Primary,
                fontSize = if (compact) 14.sp else 15.sp
            )
        }
    }
}

@Composable
private fun GooglePillAction(
    text: String,
    bg: androidx.compose.ui.graphics.Color,
    fg: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .background(bg, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = fg,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AnkiCounters(deck: DeckSummary, compact: Boolean) {
    val size = if (compact) 11.sp else 12.sp
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        if (deck.newCount > 0) {
            Text(
                text = deck.newCount.toString(),
                color = GoogleWearColors.AnkiNew,
                fontSize = size,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (deck.learnCount > 0) {
            Text(
                text = deck.learnCount.toString(),
                color = GoogleWearColors.AnkiLearn,
                fontSize = size,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (deck.reviewCount > 0) {
            Text(
                text = deck.reviewCount.toString(),
                color = GoogleWearColors.AnkiReview,
                fontSize = size,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
private fun GoogleEmptyOnboarding(onLoadDemoClick: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(GoogleWearColors.Surface, RootDeckShape)
            .clickable(role = Role.Button, onClick = onLoadDemoClick)
            .padding(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Нет колод",
            color = GoogleWearColors.OnSurface,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Синхронизируйте с телефона или нажмите для демо",
            color = GoogleWearColors.OnSurfaceVariant,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp
        )
    }
}

@Composable
private fun GoogleSyncBanner(
    syncState: WatchSyncUiState,
    onClick: () -> Unit
) {
    val (bg, fg, msg) = when (syncState) {
        is WatchSyncUiState.Syncing -> Triple(
            GoogleWearColors.EasyContainer, GoogleWearColors.EasyOnContainer, syncState.message
        )
        is WatchSyncUiState.Done -> Triple(
            GoogleWearColors.GoodContainer, GoogleWearColors.GoodOnContainer, syncState.message
        )
        is WatchSyncUiState.Error -> Triple(
            GoogleWearColors.AgainContainer, GoogleWearColors.AgainOnContainer, syncState.message
        )
        WatchSyncUiState.Idle -> return
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg, BannerShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = msg,
            color = fg,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            lineHeight = 14.sp
        )
    }
}
