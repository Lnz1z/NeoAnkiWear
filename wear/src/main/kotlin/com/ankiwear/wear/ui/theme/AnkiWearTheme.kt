package com.ankiwear.wear.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.wear.compose.material3.ColorScheme
import androidx.wear.compose.material3.MaterialTheme

/**
 * Официальная палитра Google Material 3 / Material You для Wear OS (AMOLED Dark):
 * как в Google Keep, Google Tasks, Google Clock на Wear OS.
 */
object GoogleWearColors {
    val Background = Color(0xFF000000)         // Чистый AMOLED #000 (экономия батареи)
    val Surface = Color(0xFF1F2329)            // Мягкая карточка/кнопка Google M3
    val SurfaceHigh = Color(0xFF282D35)        // Выделенная поверхность
    val SurfaceDim = Color(0xFF15181C)

    val OnSurface = Color(0xFFE3E3E3)          // Основной текст Google Dark
    val OnSurfaceVariant = Color(0xFFC4C7C5)   // Вторичный текст
    val TextMuted = Color(0xFF8E918F)

    // Фирменный Google Blue (Material You Dark)
    val Primary = Color(0xFFA8C7FA)
    val OnPrimary = Color(0xFF062E6F)
    val PrimaryContainer = Color(0xFF0842A0)
    val OnPrimaryContainer = Color(0xFFD3E3FD)

    // Спокойные пастельные Google-цвета (300-тон) для счётчиков и оценок Anki
    val AnkiNew = Color(0xFF8AB4F8)            // Синий — новые
    val AnkiLearn = Color(0xFFF28B82)          // Красный — изучаемые
    val AnkiReview = Color(0xFF81C995)         // Зелёный — на повторение
    val AnkiHard = Color(0xFFFDD663)           // Жёлтый — трудно

    // Тональные подложки кнопок оценки (Material 3 Tonal)
    val AgainContainer = Color(0xFF531B1C)
    val AgainOnContainer = Color(0xFFFFDAD6)

    val HardContainer = Color(0xFF473709)
    val HardOnContainer = Color(0xFFFFE599)

    val GoodContainer = Color(0xFF124224)
    val GoodOnContainer = Color(0xFFC4EED0)

    val EasyContainer = Color(0xFF0B3B6B)
    val EasyOnContainer = Color(0xFFD3E3FD)
}

private val GoogleWearColorScheme = ColorScheme(
    primary = GoogleWearColors.Primary,
    onPrimary = GoogleWearColors.OnPrimary,
    primaryContainer = GoogleWearColors.PrimaryContainer,
    onPrimaryContainer = GoogleWearColors.OnPrimaryContainer,
    secondary = GoogleWearColors.AnkiReview,
    onSecondary = Color(0xFF072711),
    secondaryContainer = GoogleWearColors.GoodContainer,
    onSecondaryContainer = GoogleWearColors.GoodOnContainer,
    background = GoogleWearColors.Background,
    onBackground = GoogleWearColors.OnSurface,
    surfaceContainerLow = GoogleWearColors.SurfaceDim,
    surfaceContainer = GoogleWearColors.Surface,
    surfaceContainerHigh = GoogleWearColors.SurfaceHigh,
    onSurface = GoogleWearColors.OnSurface,
    onSurfaceVariant = GoogleWearColors.OnSurfaceVariant,
    error = GoogleWearColors.AnkiLearn,
    onError = Color(0xFF601410),
    errorContainer = GoogleWearColors.AgainContainer,
    onErrorContainer = GoogleWearColors.AgainOnContainer
)

@Composable
fun AnkiWearTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = GoogleWearColorScheme,
        content = content
    )
}
