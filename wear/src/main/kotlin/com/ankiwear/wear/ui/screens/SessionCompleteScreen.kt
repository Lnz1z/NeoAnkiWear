package com.ankiwear.wear.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.wear.compose.material3.Button
import androidx.wear.compose.material3.FilledTonalButton
import androidx.wear.compose.material3.Text
import com.ankiwear.wear.ui.theme.GoogleWearColors

/**
 * Экран завершения темы в стиле Google Wear OS Material 3.
 * Позволяет вернуться к прошлой карточке, если последняя была оценена случайно.
 */
@Composable
fun SessionCompleteScreen(
    deckTitle: String,
    reviewedCount: Int,
    againCount: Int,
    canGoPrevious: Boolean,
    pendingSyncCount: Int,
    onPreviousCard: () -> Unit,
    onSyncNow: () -> Unit,
    onBackToDecks: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(GoogleWearColors.Background)
            .padding(horizontal = 28.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "✓ Готово",
            color = GoogleWearColors.AnkiReview,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = deckTitle,
            color = GoogleWearColors.OnSurface,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
        Text(
            text = "Карточек: $reviewedCount" +
                if (againCount > 0) " · Снова: $againCount" else "",
            color = GoogleWearColors.TextMuted,
            fontSize = 10.5.sp,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (pendingSyncCount > 0) {
            Button(
                onClick = onSyncNow,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Отправить ($pendingSyncCount)", fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(5.dp))
        }

        FilledTonalButton(
            onClick = onBackToDecks,
            shape = CircleShape,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("К темам", fontSize = 12.sp)
        }

        if (canGoPrevious) {
            Spacer(modifier = Modifier.height(4.dp))
            FilledTonalButton(
                onClick = onPreviousCard,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("← Прошлая", fontSize = 11.sp)
            }
        }
    }
}
