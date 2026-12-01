package com.ankiwear.wear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Text
import com.ankiwear.shared.engine.ReviewSessionState
import com.ankiwear.shared.model.AnkiEase
import com.ankiwear.wear.data.settings.WearSettings
import com.ankiwear.wear.ui.components.CircularAnkiRatingGrid
import com.ankiwear.wear.ui.components.bezelScrollable
import com.ankiwear.wear.ui.components.circularHorizontalInset
import com.ankiwear.wear.ui.theme.GoogleWearColors
import kotlin.math.min

/**
 * Экран решения карточки в стиле Google Wear OS Material 3:
 * - Без BoxWithConstraints (ноль subcomposition) и без тяжёлого Path-пересчёта EdgeButton
 * - Вверху только кнопка возврата к вопросу/прошлой карточке (←) и счётчик оставшихся
 * - Внизу — лёгкая Google-капсула «Ответ» или строго вписанная в круг панель 4 оценок
 */
@Composable
fun ReviewScreen(
    session: ReviewSessionState,
    cardsNotCached: Boolean,
    settings: WearSettings,
    onRevealAnswer: () -> Unit,
    onRate: (AnkiEase) -> Unit,
    onPreviousCard: () -> Unit,
    onSyncNow: () -> Unit,
    onBackToDecks: () -> Unit
) {
    val card = session.currentCard
    if (card == null) {
        if (cardsNotCached) {
            CardsNotCachedScreen(
                deckTitle = session.deckTitle,
                onSyncNow = onSyncNow,
                onBackToDecks = onBackToDecks
            )
        } else {
            SessionCompleteScreen(
                deckTitle = session.deckTitle,
                reviewedCount = session.reviewedCount,
                againCount = session.againCount,
                canGoPrevious = session.canUndo,
                pendingSyncCount = 0,
                onPreviousCard = onPreviousCard,
                onSyncNow = onSyncNow,
                onBackToDecks = onBackToDecks
            )
        }
        return
    }

    val config = LocalConfiguration.current
    val diameterDp = remember(config.screenWidthDp, config.screenHeightDp) {
        min(config.screenWidthDp, config.screenHeightDp).toFloat()
    }
    val answerBtnInset = remember(diameterDp) {
        circularHorizontalInset(diameterDp = diameterDp, distFromBottomDp = 22f, extraMarginDp = 6f)
    }

    val scrollState = rememberScrollState()
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    LaunchedEffect(card.cardKey, session.isAnswerShown) {
        if (scrollState.value != 0) {
            scrollState.scrollTo(0)
        }
    }

    val scale = settings.fontSize.scale
    val displayText = remember(card.cardKey, session.isAnswerShown) {
        highlightCloze(if (session.isAnswerShown) card.back else card.front)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoogleWearColors.Background),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // 1. Минималистичная верхняя панель: возврат к вопросу / прошлой карточке (←) и счётчик
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp, start = 44.dp, end = 44.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            if (session.isAnswerShown || session.canUndo) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .background(GoogleWearColors.SurfaceHigh, CircleShape)
                        .clickable(role = Role.Button, onClick = onPreviousCard),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "←",
                        color = GoogleWearColors.OnSurface,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
            }

            Text(
                text = "${session.remainingCount}",
                color = GoogleWearColors.Primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // 2. Текст карточки (только вопрос или только ответ)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .bezelScrollable(scrollState, focusRequester)
                .verticalScroll(scrollState)
                .clickable(
                    enabled = !session.isAnswerShown,
                    onClick = onRevealAnswer
                )
                .padding(horizontal = 20.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            val rawLen = if (session.isAnswerShown) card.back.length else card.front.length
            val fontSizeSp = smartCardFontSize(rawLen, scale)
            Text(
                text = displayText,
                color = GoogleWearColors.OnSurface,
                fontSize = fontSizeSp.sp,
                fontWeight = if (rawLen <= 22) FontWeight.Medium else FontWeight.Normal,
                lineHeight = (fontSizeSp * 1.28f).sp,
                textAlign = TextAlign.Center
            )
        }

        // 3. Нижняя зона управления (строго вписана в круг, быстрый плоский рендер)
        if (!session.isAnswerShown) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = answerBtnInset, end = answerBtnInset, bottom = 18.dp)
                    .height(38.dp)
                    .background(GoogleWearColors.Primary, CircleShape)
                    .clickable(role = Role.Button, onClick = onRevealAnswer),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Ответ",
                    color = GoogleWearColors.OnPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
            }
        } else {
            CircularAnkiRatingGrid(
                screenDiameterDp = diameterDp,
                card = card,
                showIntervalHints = settings.showIntervalHints,
                onRate = onRate
            )
        }
    }
}

@Composable
private fun CardsNotCachedScreen(
    deckTitle: String,
    onSyncNow: () -> Unit,
    onBackToDecks: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoogleWearColors.Background)
            .padding(horizontal = 24.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = deckTitle,
            color = GoogleWearColors.Primary,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Карточки не загружены в часы",
            color = GoogleWearColors.OnSurfaceVariant,
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(10.dp))
        Button(
            onClick = onSyncNow,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Синхр.", fontSize = 12.sp)
        }
        Spacer(modifier = Modifier.height(6.dp))
        FilledTonalButton(
            onClick = onBackToDecks,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Назад", fontSize = 12.sp)
        }
    }
}

private fun smartCardFontSize(length: Int, userScale: Float): Float {
    val base = when {
        length <= 16 -> 20f
        length <= 45 -> 16.5f
        length <= 110 -> 14f
        else -> 12.5f
    }
    return (base * userScale).coerceIn(11f, 24f)
}

private val clozeHighlightRegex = Regex("(\\[\\.\\.\\.\\]|«[^»]+»)")

private fun highlightCloze(text: String): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    for (match in clozeHighlightRegex.findAll(text)) {
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        withStyle(
            SpanStyle(
                color = GoogleWearColors.Primary,
                fontWeight = FontWeight.SemiBold
            )
        ) {
            append(match.value)
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}
