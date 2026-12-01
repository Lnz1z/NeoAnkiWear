package com.ankiwear.wear.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.ankiwear.shared.model.DeckSummary
import com.ankiwear.shared.model.PendingReview
import com.ankiwear.shared.model.WearCard

@Entity(tableName = "decks")
data class DeckEntity(
    @PrimaryKey val id: Long,
    val name: String,
    val newCount: Int,
    val learnCount: Int,
    val reviewCount: Int,
    val isFiltered: Boolean
) {
    fun toModel(): DeckSummary = DeckSummary(
        id = id,
        name = name,
        newCount = newCount,
        learnCount = learnCount,
        reviewCount = reviewCount,
        isFiltered = isFiltered
    )

    companion object {
        fun fromModel(model: DeckSummary): DeckEntity = DeckEntity(
            id = model.id,
            name = model.name,
            newCount = model.newCount,
            learnCount = model.learnCount,
            reviewCount = model.reviewCount,
            isFiltered = model.isFiltered
        )
    }
}

@Entity(
    tableName = "cards",
    indices = [Index("deckId"), Index("dueOrder")]
)
data class CardEntity(
    @PrimaryKey val cardKey: String,
    val noteId: Long,
    val cardOrd: Int,
    val deckId: Long,
    val front: String,
    val back: String,
    val intervalsPacked: String,
    val buttonCount: Int,
    val hasAudio: Boolean,
    val hasImage: Boolean,
    val dueOrder: Int
) {
    fun toModel(): WearCard = WearCard(
        noteId = noteId,
        cardOrd = cardOrd,
        deckId = deckId,
        front = front,
        back = back,
        nextIntervals = if (intervalsPacked.isEmpty()) emptyList() else intervalsPacked.split("\u001F"),
        buttonCount = buttonCount,
        hasAudio = hasAudio,
        hasImage = hasImage,
        dueOrder = dueOrder
    )

    companion object {
        fun fromModel(model: WearCard): CardEntity = CardEntity(
            cardKey = model.cardKey,
            noteId = model.noteId,
            cardOrd = model.cardOrd,
            deckId = model.deckId,
            front = model.front,
            back = model.back,
            intervalsPacked = model.nextIntervals.joinToString("\u001F"),
            buttonCount = model.buttonCount,
            hasAudio = model.hasAudio,
            hasImage = model.hasImage,
            dueOrder = model.dueOrder
        )
    }
}

@Entity(
    tableName = "pending_reviews",
    indices = [Index("reviewedAtMs")]
)
data class PendingReviewEntity(
    @PrimaryKey val reviewId: String,
    val noteId: Long,
    val cardOrd: Int,
    val deckId: Long,
    val ease: Int,
    val timeTakenMs: Long,
    val reviewedAtMs: Long
) {
    fun toModel(): PendingReview = PendingReview(
        reviewId = reviewId,
        noteId = noteId,
        cardOrd = cardOrd,
        deckId = deckId,
        ease = ease,
        timeTakenMs = timeTakenMs,
        reviewedAtMs = reviewedAtMs
    )

    companion object {
        fun fromModel(model: PendingReview): PendingReviewEntity = PendingReviewEntity(
            reviewId = model.reviewId,
            noteId = model.noteId,
            cardOrd = model.cardOrd,
            deckId = model.deckId,
            ease = model.ease,
            timeTakenMs = model.timeTakenMs,
            reviewedAtMs = model.reviewedAtMs
        )
    }
}
