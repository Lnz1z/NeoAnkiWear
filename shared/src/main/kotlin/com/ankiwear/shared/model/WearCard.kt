package com.ankiwear.shared.model

import kotlinx.serialization.Serializable

/**
 * Карточка, подготовленная телефоном для быстрого и энергоэффективного отображения на часах.
 * HTML уже очищен на стороне телефона — часам не нужен WebView и тяжёлый парсинг.
 */
@Serializable
data class WearCard(
    val noteId: Long,
    val cardOrd: Int,
    val deckId: Long,
    val front: String,
    val back: String,
    val nextIntervals: List<String> = emptyList(),
    val buttonCount: Int = 4,
    val hasAudio: Boolean = false,
    val hasImage: Boolean = false,
    val dueOrder: Int = 0
) {
    val cardKey: String
        get() = "$noteId:$cardOrd"

    /**
     * Возвращает подпись следующего интервала для кнопки оценки,
     * используя реальные расчёты FSRS/SM-2 из AnkiDroid, либо компактный фолбэк.
     */
    fun intervalLabelFor(ease: AnkiEase): String {
        val index = when (buttonCount) {
            2 -> if (ease == AnkiEase.AGAIN) 0 else 1
            3 -> when (ease) {
                AnkiEase.AGAIN -> 0
                AnkiEase.HARD, AnkiEase.GOOD -> 1
                AnkiEase.EASY -> 2
            }
            else -> (ease.ankiValue - 1).coerceIn(0, 3)
        }
        return nextIntervals.getOrNull(index)?.takeIf { it.isNotBlank() } ?: ease.defaultInterval
    }
}
