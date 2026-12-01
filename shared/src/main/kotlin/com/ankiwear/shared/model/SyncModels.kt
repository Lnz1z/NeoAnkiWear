package com.ankiwear.shared.model

import kotlinx.serialization.Serializable

/**
 * Полный компактный снимок состояния колод и карточек к повторению,
 * отправляемый с телефона (из AnkiDroid) на часы в GZIP-виде.
 */
@Serializable
data class SyncSnapshot(
    val protocolVersion: Int = 1,
    val generatedAtMs: Long,
    val decks: List<DeckSummary>,
    val cards: List<WearCard>,
    val totalDueAllDecks: Int,
    val sourceInfo: String = "AnkiDroid",
    val acceptedReviewIds: List<String> = emptyList()
)

/**
 * Пакет оценок, накопленных на часах за сессию.
 * Отправляется одним коротким всплеском Bluetooth вместо пробуждения радиомодуля на каждой карточке.
 */
@Serializable
data class ReviewBatch(
    val protocolVersion: Int = 1,
    val sentAtMs: Long,
    val reviews: List<PendingReview>,
    val requestFreshSnapshot: Boolean = true
)

/**
 * Подтверждение от телефона после применения оценок в AnkiDroid.
 */
@Serializable
data class SyncAck(
    val protocolVersion: Int = 1,
    val processedAtMs: Long,
    val acceptedReviewIds: List<String> = emptyList(),
    val appliedCount: Int = 0,
    val skippedCount: Int = 0,
    val errorMessage: String? = null
)

/**
 * Запрос с часов на обновление снимка из AnkiDroid.
 */
@Serializable
data class SyncRequest(
    val protocolVersion: Int = 1,
    val requestedAtMs: Long,
    val maxCardsPerDeck: Int = 50,
    val maxTotalCards: Int = 200
)
