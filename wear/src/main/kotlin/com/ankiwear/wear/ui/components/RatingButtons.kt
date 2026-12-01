package com.ankiwear.wear.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Text
import com.ankiwear.shared.model.AnkiEase
import com.ankiwear.shared.model.WearCard
import com.ankiwear.wear.ui.theme.GoogleWearColors
import kotlin.math.sqrt

/**
 * Вычисляет безопасный горизонтальный отступ для круглого дисплея диаметром [diameterDp]
 * на высоте [distFromBottomDp] от нижнего края, чтобы ни один пиксель кнопок не вышел за круг.
 *
 * Формула хорды окружности: W(d) = 2 * sqrt(D * d - d^2), inset = (D - W(d)) / 2 + safetyMargin.
 */
internal fun circularHorizontalInset(
    diameterDp: Float,
    distFromBottomDp: Float,
    extraMarginDp: Float = 6f
): Dp {
    val d = distFromBottomDp.coerceIn(1f, diameterDp / 2f)
    val chord = 2f * sqrt((diameterDp * d - d * d).coerceAtLeast(0f))
    val inset = ((diameterDp - chord) / 2f + extraMarginDp).coerceAtLeast(16f)
    return inset.dp
}

/**
 * Чистая панель оценок Anki в стиле Google Material 3 Wear OS:
 * 2 компактных ряда мягких капсул (CircleShape), математически вписанных в круглую рамку часов.
 */
@Composable
fun CircularAnkiRatingGrid(
    screenDiameterDp: Float,
    card: WearCard,
    showIntervalHints: Boolean,
    onRate: (AnkiEase) -> Unit,
    modifier: Modifier = Modifier
) {
    val bottomPadding = 22.dp
    val rowHeight = if (showIntervalHints) 36.dp else 32.dp
    val rowGap = 5.dp

    // Точный расчёт отступов от реального диаметра экрана (Galaxy Watch 40/43/44/47mm)
    val bottomRowInset = circularHorizontalInset(
        diameterDp = screenDiameterDp,
        distFromBottomDp = bottomPadding.value + 4f,
        extraMarginDp = 4f
    )
    val topRowInset = circularHorizontalInset(
        diameterDp = screenDiameterDp,
        distFromBottomDp = bottomPadding.value + rowHeight.value + rowGap.value + 4f,
        extraMarginDp = 6f
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = bottomPadding),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Верхний ряд (широкая хорда): Снова / Трудно
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = topRowInset),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            GoogleRatingPill(
                label = AnkiEase.AGAIN.labelRu,
                interval = if (showIntervalHints) card.intervalLabelFor(AnkiEase.AGAIN) else null,
                bg = GoogleWearColors.AgainContainer,
                fg = GoogleWearColors.AgainOnContainer,
                height = rowHeight,
                onClick = { onRate(AnkiEase.AGAIN) },
                modifier = Modifier.weight(1f)
            )
            GoogleRatingPill(
                label = AnkiEase.HARD.labelRu,
                interval = if (showIntervalHints) card.intervalLabelFor(AnkiEase.HARD) else null,
                bg = GoogleWearColors.HardContainer,
                fg = GoogleWearColors.HardOnContainer,
                height = rowHeight,
                onClick = { onRate(AnkiEase.HARD) },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(rowGap))

        // Нижний ряд (узкая хорда ближе к безелю): Хорошо / Легко
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = bottomRowInset),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            GoogleRatingPill(
                label = AnkiEase.GOOD.labelRu,
                interval = if (showIntervalHints) card.intervalLabelFor(AnkiEase.GOOD) else null,
                bg = GoogleWearColors.GoodContainer,
                fg = GoogleWearColors.GoodOnContainer,
                height = rowHeight,
                onClick = { onRate(AnkiEase.GOOD) },
                modifier = Modifier.weight(1f)
            )
            GoogleRatingPill(
                label = AnkiEase.EASY.labelRu,
                interval = if (showIntervalHints) card.intervalLabelFor(AnkiEase.EASY) else null,
                bg = GoogleWearColors.EasyContainer,
                fg = GoogleWearColors.EasyOnContainer,
                height = rowHeight,
                onClick = { onRate(AnkiEase.EASY) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun GoogleRatingPill(
    label: String,
    interval: String?,
    bg: Color,
    fg: Color,
    height: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(height)
            .background(bg, CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = label,
                color = fg,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 12.sp
            )
            if (!interval.isNullOrBlank()) {
                Text(
                    text = interval,
                    color = fg.copy(alpha = 0.78f),
                    fontSize = 8.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    lineHeight = 9.5.sp
                )
            }
        }
    }
}
