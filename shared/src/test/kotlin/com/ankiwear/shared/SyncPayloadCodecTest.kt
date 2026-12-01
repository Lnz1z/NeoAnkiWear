package com.ankiwear.shared

import com.ankiwear.shared.engine.DemoDeckFactory
import com.ankiwear.shared.model.PendingReview
import com.ankiwear.shared.model.ReviewBatch
import com.ankiwear.shared.model.SyncAck
import com.ankiwear.shared.model.SyncRequest
import com.ankiwear.shared.protocol.SyncPayloadCodec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SyncPayloadCodecTest {

    @Test
    fun `roundtrips gzipped snapshot and saves bandwidth`() {
        val snapshot = DemoDeckFactory.createDemoSnapshot(nowMs = 1_750_000_000_000L)
        val encoded = SyncPayloadCodec.encodeSnapshot(snapshot)
        val decoded = SyncPayloadCodec.decodeSnapshot(encoded)

        assertEquals(snapshot, decoded)
        val rawJsonBytes = SyncPayloadCodec.json.encodeToString(
            com.ankiwear.shared.model.SyncSnapshot.serializer(),
            snapshot
        ).toByteArray()
        assertTrue(encoded.size < rawJsonBytes.size, "GZIP payload should be smaller than raw JSON")
    }

    @Test
    fun `roundtrips review batch sync ack and sync request`() {
        val batch = ReviewBatch(
            sentAtMs = 123456L,
            reviews = listOf(
                PendingReview(
                    reviewId = "rev-1",
                    noteId = 42L,
                    cardOrd = 0,
                    deckId = 1L,
                    ease = 3,
                    timeTakenMs = 3200L,
                    reviewedAtMs = 123400L
                )
            ),
            requestFreshSnapshot = true
        )
        assertEquals(batch, SyncPayloadCodec.decodeReviewBatch(SyncPayloadCodec.encodeReviewBatch(batch)))

        val ack = SyncAck(
            processedAtMs = 123500L,
            acceptedReviewIds = listOf("rev-1"),
            appliedCount = 1,
            skippedCount = 0
        )
        assertEquals(ack, SyncPayloadCodec.decodeSyncAck(SyncPayloadCodec.encodeSyncAck(ack)))

        val req = SyncRequest(requestedAtMs = 123600L, maxCardsPerDeck = 40, maxTotalCards = 150)
        assertEquals(req, SyncPayloadCodec.decodeSyncRequest(SyncPayloadCodec.encodeSyncRequest(req)))
    }
}
