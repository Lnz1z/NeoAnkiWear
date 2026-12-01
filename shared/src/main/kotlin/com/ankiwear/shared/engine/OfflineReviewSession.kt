package com.ankiwear.shared.engine

import com.ankiwear.shared.model.AnkiEase
import com.ankiwear.shared.model.PendingReview
import com.ankiwear.shared.model.WearCard
import com.ankiwear.shared.protocol.WearSyncProtocol
import java.util.UUID

/**
 * Снимок состояния текущей сессии повторения на часах.
 * Хранит стек истории [history], чтобы пользователь мог вернуться к прошлой карточке
 * на один или несколько шагов назад.
 */
data class ReviewSessionState(
    val deckId: Long,
    val deckTitle: String,
    val queue: List<WearCard>,
    val isAnswerShown: Boolean = false,
    val cardShownAtMs: Long = 0L,
    val reviewedCount: Int = 0,
    val againCount: Int = 0,
    val history: List<UndoEntry> = emptyList()
) {
    val currentCard: WearCard?
        get() = queue.firstOrNull()

    val remainingCount: Int
        get() = queue.size

    val isComplete: Boolean
        get() = queue.isEmpty()

    val canUndo: Boolean
        get() = history.isNotEmpty()

    val lastUndoEntry: UndoEntry?
        get() = history.lastOrNull()
}

data class UndoEntry(
    val previousQueue: List<WearCard>,
    val reviewId: String,
    val wasAgain: Boolean
)

data class AnswerResult(
    val nextState: ReviewSessionState,
    val pendingReview: PendingReview
)

data class UndoResult(
    val restoredState: ReviewSessionState,
    val cancelledReviewId: String,
    val wasAgain: Boolean
)

/**
 * Чистый функциональный движок офлайн-сессии повторения на часах.
 * - При оценке «Снова» (AGAIN) карточка возвращается в очередь через 2 карточки.
 * - Поддерживает многошаговый возврат к прошлым карточкам (до 50 шагов назад).
 */
object OfflineReviewSessionEngine {

    private const val AGAIN_REINSERT_OFFSET = 2
    private const val MAX_HISTORY_STEPS = 50

    fun start(
        deckId: Long,
        deckTitle: String,
        cards: List<WearCard>,
        nowMs: Long
    ): ReviewSessionState = ReviewSessionState(
        deckId = deckId,
        deckTitle = deckTitle,
        queue = cards.sortedBy { it.dueOrder },
        isAnswerShown = false,
        cardShownAtMs = nowMs,
        reviewedCount = 0,
        againCount = 0,
        history = emptyList()
    )

    fun revealAnswer(state: ReviewSessionState): ReviewSessionState {
        if (state.currentCard == null || state.isAnswerShown) return state
        return state.copy(isAnswerShown = true)
    }

    fun hideAnswer(state: ReviewSessionState): ReviewSessionState {
        if (!state.isAnswerShown) return state
        return state.copy(isAnswerShown = false)
    }

    fun answerCurrent(
        state: ReviewSessionState,
        ease: AnkiEase,
        nowMs: Long,
        reviewIdProvider: () -> String = { UUID.randomUUID().toString() }
    ): AnswerResult? {
        val card = state.currentCard ?: return null
        val elapsedRaw = (nowMs - state.cardShownAtMs).coerceAtLeast(0L)
        val clampedTime = WearSyncProtocol.clampReviewTimeMs(elapsedRaw)
        val reviewId = reviewIdProvider()

        val tail = state.queue.drop(1).toMutableList()
        val isAgain = ease == AnkiEase.AGAIN
        if (isAgain) {
            val insertIndex = AGAIN_REINSERT_OFFSET.coerceAtMost(tail.size)
            tail.add(insertIndex, card)
        }

        val entry = UndoEntry(
            previousQueue = state.queue,
            reviewId = reviewId,
            wasAgain = isAgain
        )
        val updatedHistory = (state.history + entry).takeLast(MAX_HISTORY_STEPS)

        val pending = PendingReview(
            reviewId = reviewId,
            noteId = card.noteId,
            cardOrd = card.cardOrd,
            deckId = card.deckId,
            ease = ease.ankiValue,
            timeTakenMs = clampedTime,
            reviewedAtMs = nowMs
        )

        val nextState = state.copy(
            queue = tail,
            isAnswerShown = false,
            cardShownAtMs = nowMs,
            reviewedCount = state.reviewedCount + 1,
            againCount = state.againCount + if (isAgain) 1 else 0,
            history = updatedHistory
        )
        return AnswerResult(nextState = nextState, pendingReview = pending)
    }

    fun undoLast(state: ReviewSessionState, nowMs: Long): UndoResult? {
        val entry = state.history.lastOrNull() ?: return null
        val restored = state.copy(
            queue = entry.previousQueue,
            isAnswerShown = false,
            cardShownAtMs = nowMs,
            reviewedCount = (state.reviewedCount - 1).coerceAtLeast(0),
            againCount = (state.againCount - if (entry.wasAgain) 1 else 0).coerceAtLeast(0),
            history = state.history.dropLast(1)
        )
        return UndoResult(
            restoredState = restored,
            cancelledReviewId = entry.reviewId,
            wasAgain = entry.wasAgain
        )
    }
}
