package com.ankiwear.shared

import com.ankiwear.shared.engine.DemoDeckFactory
import com.ankiwear.shared.engine.OfflineReviewSessionEngine
import com.ankiwear.shared.model.AnkiEase
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class OfflineReviewSessionTest {

    @Test
    fun `again reinserts card into local queue while recording pending review`() {
        val cards = DemoDeckFactory.createDemoSnapshot(1000L).cards
        var state = OfflineReviewSessionEngine.start(
            deckId = DemoDeckFactory.DEMO_TOPIC_PEOPLE_ID,
            deckTitle = "Demo",
            cards = cards,
            nowMs = 1000L
        )
        val firstCard = state.currentCard!!
        state = OfflineReviewSessionEngine.revealAnswer(state)
        assertTrue(state.isAnswerShown)

        val result = OfflineReviewSessionEngine.answerCurrent(
            state = state,
            ease = AnkiEase.AGAIN,
            nowMs = 4500L,
            reviewIdProvider = { "id-1" }
        )!!

        assertEquals(AnkiEase.AGAIN.ankiValue, result.pendingReview.ease)
        assertEquals(3500L, result.pendingReview.timeTakenMs)
        assertEquals(cards.size, result.nextState.remainingCount)
        assertEquals(firstCard.cardKey, result.nextState.queue[2].cardKey)
        assertEquals(1, result.nextState.againCount)
        assertFalse(result.nextState.isAnswerShown)
    }

    @Test
    fun `supports multi-step going back to previous cards`() {
        val cards = DemoDeckFactory.createDemoSnapshot(1000L).cards.take(3)
        var state = OfflineReviewSessionEngine.start(1L, "Test", cards, nowMs = 10_000L)

        // Отвечаем на 2 карточки подряд
        state = OfflineReviewSessionEngine.answerCurrent(
            state = OfflineReviewSessionEngine.revealAnswer(state),
            ease = AnkiEase.GOOD,
            nowMs = 12_000L,
            reviewIdProvider = { "rev-1" }
        )!!.nextState

        state = OfflineReviewSessionEngine.answerCurrent(
            state = OfflineReviewSessionEngine.revealAnswer(state),
            ease = AnkiEase.EASY,
            nowMs = 14_000L,
            reviewIdProvider = { "rev-2" }
        )!!.nextState

        assertEquals(1, state.remainingCount)
        assertEquals(cards[2].cardKey, state.currentCard?.cardKey)

        // Шаг назад #1 -> возвращаемся ко 2-й карточке
        val undo1 = OfflineReviewSessionEngine.undoLast(state, nowMs = 15_000L)
        assertNotNull(undo1)
        assertEquals("rev-2", undo1!!.cancelledReviewId)
        assertEquals(cards[1].cardKey, undo1.restoredState.currentCard?.cardKey)
        assertTrue(undo1.restoredState.canUndo)

        // Шаг назад #2 -> возвращаемся к 1-й карточке
        val undo2 = OfflineReviewSessionEngine.undoLast(undo1.restoredState, nowMs = 16_000L)
        assertNotNull(undo2)
        assertEquals("rev-1", undo2!!.cancelledReviewId)
        assertEquals(cards[0].cardKey, undo2.restoredState.currentCard?.cardKey)
        assertEquals(3, undo2.restoredState.remainingCount)
        assertFalse(undo2.restoredState.canUndo)
        assertFalse(undo2.restoredState.isAnswerShown)

        // Возврат с экрана ответа к лицевой стороне той же карточки
        val shown = OfflineReviewSessionEngine.revealAnswer(undo2.restoredState)
        assertTrue(shown.isAnswerShown)
        val backToFront = OfflineReviewSessionEngine.hideAnswer(shown)
        assertFalse(backToFront.isAnswerShown)
        assertEquals(cards[0].cardKey, backToFront.currentCard?.cardKey)
    }
}
