package com.ankiwear.wear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.ButtonDefaults
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.ListHeader
import androidx.wear.compose.material3.ScreenScaffold
import androidx.wear.compose.material3.Text
import androidx.wear.compose.material3.TimeText
import com.ankiwear.wear.data.settings.WearSettings
import com.ankiwear.wear.ui.components.bezelScrollable
import com.ankiwear.wear.ui.theme.GoogleWearColors

@Composable
fun SettingsScreen(
    settings: WearSettings,
    onCycleFontSize: () -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleIntervals: () -> Unit,
    onCycleDailyGoal: () -> Unit,
    onLoadDemoDeck: () -> Unit
) {
    val listState = rememberScalingLazyListState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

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
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item(key = "title") {
                ListHeader {
                    Text(
                        text = "Настройки",
                        color = GoogleWearColors.OnSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            item(key = "font") {
                GoogleSettingButton(
                    title = "Шрифт",
                    subtitle = settings.fontSize.labelRu,
                    onClick = onCycleFontSize
                )
            }

            item(key = "haptics") {
                GoogleSettingButton(
                    title = "Вибрация",
                    subtitle = if (settings.hapticsEnabled) "Вкл" else "Выкл",
                    onClick = onToggleHaptics
                )
            }

            item(key = "intervals") {
                GoogleSettingButton(
                    title = "Интервалы на кнопках",
                    subtitle = if (settings.showIntervalHints) "Показаны" else "Скрыты",
                    onClick = onToggleIntervals
                )
            }

            item(key = "goal") {
                GoogleSettingButton(
                    title = "Цель на день",
                    subtitle = "${settings.dailyGoal} карт.",
                    onClick = onCycleDailyGoal
                )
            }

            item(key = "demo") {
                FilledTonalButton(
                    onClick = onLoadDemoDeck,
                    modifier = Modifier.fillMaxWidth(),
                    shape = CircleShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = GoogleWearColors.SurfaceDim,
                        contentColor = GoogleWearColors.OnSurfaceVariant
                    )
                ) {
                    Text("Загрузить демо", fontSize = 12.sp)
                }
            }

            item(key = "battery_note") {
                Text(
                    text = "AMOLED #000 · без фоновых опросов",
                    color = GoogleWearColors.TextMuted,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
    }
}

@Composable
private fun GoogleSettingButton(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = CircleShape,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = GoogleWearColors.Surface,
            contentColor = GoogleWearColors.OnSurface
        )
    ) {
        Column {
            Text(
                text = title,
                color = GoogleWearColors.OnSurface,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                color = GoogleWearColors.Primary,
                fontSize = 11.sp
            )
        }
    }
}
