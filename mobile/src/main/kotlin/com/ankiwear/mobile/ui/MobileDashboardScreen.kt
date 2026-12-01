package com.ankiwear.mobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ankiwear.mobile.data.MobileSyncConfig
import com.ankiwear.shared.engine.DeckNode
import com.ankiwear.shared.engine.DeckTreeBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val GoogleCardShape = RoundedCornerShape(22.dp)
private val GoogleDeckShape = RoundedCornerShape(18.dp)
private val GoogleAnkiBlue = Color(0xFF8AB4F8)
private val GoogleAnkiRed = Color(0xFFF28B82)
private val GoogleAnkiGreen = Color(0xFF81C995)

/**
 * Экран компаньона на телефоне в стиле официальных приложений Google (Material 3 / Material You)
 * с древовидной структурой колод AnkiDroid.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MobileDashboardScreen(
    uiState: MobileUiState,
    config: MobileSyncConfig,
    onRequestPermission: () -> Unit,
    onRefresh: () -> Unit,
    onSyncNow: () -> Unit,
    onToggleDeck: (Long) -> Unit,
    onSelectAllDecks: () -> Unit,
    onSelectLimit: (Int) -> Unit
) {
    val flatTreeNodes = remember(uiState.decks) {
        DeckTreeBuilder.flatten(DeckTreeBuilder.buildRoots(uiState.decks))
    }

    Scaffold(
        topBar = {
            LargeTopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Text(
                        text = "AnkiWear",
                        fontWeight = FontWeight.Normal
                    )
                },
                actions = {
                    TextButton(onClick = onRefresh) {
                        Text("Обновить")
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Статус подключений
            item(key = "status_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = GoogleCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        StatusRow(
                            label = "AnkiDroid",
                            value = when {
                                !uiState.isAnkiDroidInstalled -> "Не установлен"
                                !uiState.hasAnkiPermission -> "Нужен доступ"
                                else -> "Подключён"
                            },
                            isOk = uiState.isAnkiDroidInstalled && uiState.hasAnkiPermission
                        )
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                        )
                        StatusRow(
                            label = "Часы Wear OS",
                            value = if (uiState.watchInfo.connected) {
                                uiState.watchInfo.displayName ?: "Galaxy Watch"
                            } else {
                                "Не найдены"
                            },
                            isOk = uiState.watchInfo.connected
                        )

                        if (uiState.isAnkiDroidInstalled && !uiState.hasAnkiPermission) {
                            Spacer(modifier = Modifier.height(2.dp))
                            Button(
                                onClick = onRequestPermission,
                                shape = CircleShape,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Выдать доступ к AnkiDroid")
                            }
                        }
                    }
                }
            }

            // 2. Синхронизация
            item(key = "sync_card") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = GoogleCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onSyncNow,
                            enabled = !uiState.isSyncing &&
                                uiState.isAnkiDroidInstalled &&
                                uiState.hasAnkiPermission,
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                        ) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier
                                        .height(18.dp)
                                        .width(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Синхронизация…")
                            } else {
                                Text("Синхронизировать с часами")
                            }
                        }

                        Text(
                            text = uiState.statusBanner ?: config.lastSyncSummary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (config.lastSyncAtMs > 0L) {
                            val timeText = remember(config.lastSyncAtMs) {
                                SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                                    .format(Date(config.lastSyncAtMs))
                            }
                            Text(
                                text = "Последний обмен: $timeText · Применено оценок: ${config.totalReviewsAppliedToAnki}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // 3. Лимит карточек
            item(key = "battery_limits") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = GoogleCardShape,
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Лимит карточек на тему",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30, 50, 100).forEach { limit ->
                                FilterChip(
                                    selected = config.maxCardsPerDeck == limit,
                                    onClick = { onSelectLimit(limit) },
                                    shape = CircleShape,
                                    label = { Text("$limit") }
                                )
                            }
                        }
                    }
                }
            }

            // 4. Колоды (дерево)
            item(key = "decks_header") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, start = 4.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (config.selectedDeckIds.isEmpty()) {
                            "Колоды AnkiDroid"
                        } else {
                            "Выбрано: ${config.selectedDeckIds.size}"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium
                    )
                    if (config.selectedDeckIds.isNotEmpty()) {
                        FilledTonalButton(
                            onClick = onSelectAllDecks,
                            shape = CircleShape
                        ) {
                            Text("Все")
                        }
                    }
                }
            }

            if (flatTreeNodes.isEmpty()) {
                item(key = "no_decks") {
                    Text(
                        text = if (uiState.hasAnkiPermission) {
                            "В AnkiDroid пока нет колод."
                        } else {
                            "Выдайте доступ к AnkiDroid, чтобы увидеть список колод."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            } else {
                items(items = flatTreeNodes, key = { it.deck.name }) { node ->
                    val checked = config.selectedDeckIds.isEmpty() || node.deck.id in config.selectedDeckIds
                    GoogleDeckTreeRow(
                        node = node,
                        checked = checked,
                        onToggle = {
                            if (!node.isVirtualGroup) onToggleDeck(node.deck.id)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusRow(label: String, value: String, isOk: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (isOk) GoogleAnkiGreen else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun GoogleDeckTreeRow(
    node: DeckNode,
    checked: Boolean,
    onToggle: () -> Unit
) {
    val deck = node.deck
    val indentDp = (node.depth * 18).dp
    val isParent = node.hasChildren

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = indentDp)
            .clickable(enabled = !node.isVirtualGroup, onClick = onToggle),
        shape = GoogleDeckShape,
        colors = CardDefaults.cardColors(
            containerColor = if (isParent) {
                MaterialTheme.colorScheme.surfaceContainerHighest
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(end = 12.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(
                checked = checked,
                enabled = !node.isVirtualGroup,
                onCheckedChange = { onToggle() }
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = deck.shortName,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (isParent) FontWeight.Medium else FontWeight.Normal,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (isParent) {
                    Text(
                        text = "${node.directChildrenCount} тем",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (deck.newCount > 0) {
                    Text(deck.newCount.toString(), color = GoogleAnkiBlue, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
                if (deck.learnCount > 0) {
                    Text(deck.learnCount.toString(), color = GoogleAnkiRed, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
                if (deck.reviewCount > 0) {
                    Text(deck.reviewCount.toString(), color = GoogleAnkiGreen, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
                if (deck.totalDue == 0) {
                    Text("✓", color = GoogleAnkiGreen, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
            }
        }
    }
}
