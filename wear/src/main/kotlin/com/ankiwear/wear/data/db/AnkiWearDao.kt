package com.ankiwear.wear.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface AnkiWearDao {

    @Query("SELECT * FROM decks ORDER BY (newCount + learnCount + reviewCount) DESC, name ASC")
    fun observeDecks(): Flow<List<DeckEntity>>

    @Query("SELECT * FROM decks WHERE id = :deckId LIMIT 1")
    suspend fun getDeckById(deckId: Long): DeckEntity?

    @Query("SELECT * FROM cards WHERE deckId = :deckId ORDER BY dueOrder ASC")
    suspend fun getCardsForDeck(deckId: Long): List<CardEntity>

    @Query("SELECT * FROM cards WHERE deckId IN (:deckIds) ORDER BY dueOrder ASC")
    suspend fun getCardsForDecks(deckIds: List<Long>): List<CardEntity>

    @Query("SELECT * FROM decks")
    suspend fun getAllDecksOnce(): List<DeckEntity>

    @Query("SELECT COUNT(*) FROM cards")
    suspend fun countCachedCards(): Int

    @Query("SELECT COUNT(*) FROM cards WHERE deckId = :deckId")
    suspend fun countCardsInDeck(deckId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDecks(decks: List<DeckEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCards(cards: List<CardEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCard(card: CardEntity)

    @Query("DELETE FROM decks")
    suspend fun clearDecks()

    @Query("DELETE FROM cards")
    suspend fun clearCards()

    @Query("DELETE FROM cards WHERE cardKey = :cardKey")
    suspend fun deleteCardByKey(cardKey: String)

    @Query(
        """
        UPDATE decks
        SET
            reviewCount = CASE WHEN reviewCount > 0 THEN reviewCount - 1 ELSE reviewCount END,
            learnCount = CASE WHEN reviewCount = 0 AND learnCount > 0 THEN learnCount - 1 ELSE learnCount END,
            newCount = CASE WHEN reviewCount = 0 AND learnCount = 0 AND newCount > 0 THEN newCount - 1 ELSE newCount END
        WHERE id = :deckId
        """
    )
    suspend fun decrementDeckDue(deckId: Long)

    @Query("UPDATE decks SET reviewCount = reviewCount + 1 WHERE id = :deckId")
    suspend fun incrementDeckDue(deckId: Long)

    // Очередь офлайн-оценок для пакетной отправки в AnkiDroid
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingReview(review: PendingReviewEntity)

    @Query("SELECT * FROM pending_reviews ORDER BY reviewedAtMs ASC")
    suspend fun getAllPendingReviews(): List<PendingReviewEntity>

    @Query("SELECT COUNT(*) FROM pending_reviews")
    fun observePendingReviewCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM pending_reviews")
    suspend fun countPendingReviews(): Int

    @Query("DELETE FROM pending_reviews WHERE reviewId = :reviewId")
    suspend fun deletePendingReviewById(reviewId: String)

    @Query("DELETE FROM pending_reviews WHERE reviewId IN (:reviewIds)")
    suspend fun deletePendingReviewsByIds(reviewIds: List<String>)

    @Query("DELETE FROM pending_reviews")
    suspend fun clearPendingReviews()

    @Transaction
    suspend fun replaceSnapshot(
        decks: List<DeckEntity>,
        cards: List<CardEntity>
    ) {
        clearDecks()
        clearCards()
        if (decks.isNotEmpty()) upsertDecks(decks)
        if (cards.isNotEmpty()) upsertCards(cards)
    }

    /**
     * Атомарная запись ответа за 1 транзакцию SQLite (вместо 5 отдельных fsync на часах).
     */
    @Transaction
    suspend fun recordAnswerTransaction(
        pendingReview: PendingReviewEntity?,
        cardKeyToDelete: String?,
        deckIdsToDecrement: List<Long>
    ) {
        if (pendingReview != null) {
            insertPendingReview(pendingReview)
        }
        if (cardKeyToDelete != null) {
            deleteCardByKey(cardKeyToDelete)
        }
        for (id in deckIdsToDecrement) {
            decrementDeckDue(id)
        }
    }

    /**
     * Атомарная отмена последнего ответа за 1 транзакцию SQLite.
     */
    @Transaction
    suspend fun undoAnswerTransaction(
        reviewIdToDelete: String,
        cardToRestore: CardEntity?,
        deckIdsToIncrement: List<Long>
    ) {
        deletePendingReviewById(reviewIdToDelete)
        if (cardToRestore != null) {
            upsertCard(cardToRestore)
        }
        for (id in deckIdsToIncrement) {
            incrementDeckDue(id)
        }
    }
}
