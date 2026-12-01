package com.ankiwear.shared.model

import kotlinx.serialization.Serializable

/**
 * Офлайн-оценка карточки, записанная на часах и ожидающая отправки в AnkiDroid.
 * Поле [reviewId] гарантирует идемпотентность: повторная отправка при обрыве Bluetooth
 * никогда не применит оценку к AnkiDroid дважды.
 */
@Serializable
data class PendingReview(
    val reviewId: String,
    val noteId: Long,
    val cardOrd: Int,
    val deckId: Long,
    val ease: Int,
    val timeTakenMs: Long,
    val reviewedAtMs: Long
) {
    val cardKey: String
        get() = "$noteId:$cardOrd"
}
