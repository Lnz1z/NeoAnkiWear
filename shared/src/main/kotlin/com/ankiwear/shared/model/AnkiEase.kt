package com.ankiwear.shared.model

/**
 * Оценки повторения Anki / AnkiDroid.
 * Значения [ankiValue] строго соответствуют FlashCardsContract.ReviewInfo.EASE (1..4).
 */
enum class AnkiEase(
    val ankiValue: Int,
    val labelRu: String,
    val defaultInterval: String
) {
    AGAIN(ankiValue = 1, labelRu = "Снова", defaultInterval = "<1м"),
    HARD(ankiValue = 2, labelRu = "Трудно", defaultInterval = "6м"),
    GOOD(ankiValue = 3, labelRu = "Хорошо", defaultInterval = "10м"),
    EASY(ankiValue = 4, labelRu = "Легко", defaultInterval = "4д");

    companion object {
        fun fromAnkiValue(value: Int): AnkiEase =
            entries.firstOrNull { it.ankiValue == value } ?: GOOD
    }
}
