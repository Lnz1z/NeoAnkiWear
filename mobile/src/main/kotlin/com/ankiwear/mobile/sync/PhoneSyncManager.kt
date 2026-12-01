package com.ankiwear.mobile.sync

import android.content.Context
import com.ankiwear.mobile.anki.AnkiDroidBridge
import com.ankiwear.mobile.data.MobileSyncStore
import com.ankiwear.shared.model.ReviewBatch
import com.ankiwear.shared.model.SyncAck
import com.ankiwear.shared.model.SyncRequest
import com.ankiwear.shared.model.SyncSnapshot
import com.ankiwear.shared.protocol.SyncPayloadCodec
import com.ankiwear.shared.protocol.WearSyncProtocol
import com.google.android.gms.wearable.Asset
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

data class WatchConnectionInfo(
    val connected: Boolean,
    val displayName: String? = null,
    val nodeId: String? = null
)

data class SyncRunResult(
    val success: Boolean,
    val summary: String,
    val cardsSent: Int = 0,
    val appliedReviews: Int = 0,
    val payloadKb: Float = 0f
)

/**
 * Координатор полной двусторонней синхронизации AnkiDroid <-> Galaxy Watch.
 *
 * Гарантирует:
 * - При запуске синхронизации с ТЕЛЕФОНА сначала забирает накопленные оценки с часов,
 *   применяет их в AnkiDroid и только затем шлёт свежие карточки обратно.
 * - Список подтверждённых reviewId передаётся прямо внутри SyncSnapshot (атомарно, без гонок).
 */
class PhoneSyncManager(
    private val context: Context,
    private val ankiBridge: AnkiDroidBridge,
    private val store: MobileSyncStore
) {
    private val dataClient by lazy { Wearable.getDataClient(context) }
    private val messageClient by lazy { Wearable.getMessageClient(context) }
    private val capabilityClient by lazy { Wearable.getCapabilityClient(context) }
    private val nodeClient by lazy { Wearable.getNodeClient(context) }

    private val syncMutex = Mutex()

    @Volatile
    private var pendingWatchPullDeferred: CompletableDeferred<SyncRunResult>? = null

    suspend fun getConnectedWatchInfo(): WatchConnectionInfo = withContext(Dispatchers.IO) {
        runCatching {
            val capInfo = capabilityClient
                .getCapability(WearSyncProtocol.CAPABILITY_WATCH, CapabilityClient.FILTER_REACHABLE)
                .await()
            val watchNode = capInfo.nodes.firstOrNull { it.isNearby } ?: capInfo.nodes.firstOrNull()
            if (watchNode != null) {
                return@runCatching WatchConnectionInfo(
                    connected = true,
                    displayName = watchNode.displayName,
                    nodeId = watchNode.id
                )
            }

            val connected = nodeClient.connectedNodes.await()
            val fallback = connected.firstOrNull { it.isNearby } ?: connected.firstOrNull()
            if (fallback != null) {
                WatchConnectionInfo(true, fallback.displayName, fallback.id)
            } else {
                WatchConnectionInfo(false)
            }
        }.getOrDefault(WatchConnectionInfo(false))
    }

    /**
     * Полная двусторонняя синхронизация по кнопке на ТЕЛЕФОНЕ:
     * 1) Запрашивает у часов накопленные оценки (/ankiwear/v1/pull_reviews).
     * 2) Если часы ответили в течение 2.5 сек — оценки уже применены в AnkiDroid и свежий снимок отправлен.
     * 3) Если часы спят/не ответили — всё равно пушит свежий снимок из AnkiDroid в DataClient.
     */
    suspend fun syncTwoWayFromPhone(): SyncRunResult = withContext(Dispatchers.IO) {
        val watch = getConnectedWatchInfo()
        if (watch.connected && watch.nodeId != null) {
            val deferred = CompletableDeferred<SyncRunResult>()
            pendingWatchPullDeferred = deferred

            val sent = runCatching {
                messageClient
                    .sendMessage(watch.nodeId, WearSyncProtocol.PATH_MSG_PULL_REVIEWS, ByteArray(0))
                    .await()
                true
            }.getOrDefault(false)

            if (sent) {
                val twoWayResult = withTimeoutOrNull(3_500L) { deferred.await() }
                pendingWatchPullDeferred = null
                if (twoWayResult != null) {
                    return@withContext twoWayResult
                }
            } else {
                pendingWatchPullDeferred = null
            }
        }

        // Если часы не ответили на pull_reviews — просто пушим актуальный снимок
        pushFreshSnapshotToWatch()
    }

    suspend fun pushFreshSnapshotToWatch(
        overrideMaxPerDeck: Int? = null,
        overrideMaxTotal: Int? = null
    ): SyncRunResult = syncMutex.withLock {
        pushFreshSnapshotUnlocked(
            overrideMaxPerDeck = overrideMaxPerDeck,
            overrideMaxTotal = overrideMaxTotal,
            acceptedReviewIds = emptyList(),
            appliedReviewsCount = 0
        )
    }

    private suspend fun pushFreshSnapshotUnlocked(
        overrideMaxPerDeck: Int? = null,
        overrideMaxTotal: Int? = null,
        acceptedReviewIds: List<String> = emptyList(),
        appliedReviewsCount: Int = 0
    ): SyncRunResult = withContext(Dispatchers.IO) {
        if (!ankiBridge.isAnkiDroidInstalled()) {
            val msg = "AnkiDroid не установлен на телефоне"
            store.recordSyncOutcome(msg)
            return@withContext SyncRunResult(false, msg)
        }
        if (!ankiBridge.hasPermission()) {
            val msg = "Нет доступа к базе AnkiDroid"
            store.recordSyncOutcome(msg)
            return@withContext SyncRunResult(false, msg)
        }

        return@withContext runCatching {
            val config = store.getConfig()
            val maxPerDeck = overrideMaxPerDeck ?: config.maxCardsPerDeck
            val maxTotal = overrideMaxTotal ?: config.maxTotalCards

            val allDecks = ankiBridge.fetchDecks()
            val visibleDecks = if (config.selectedDeckIds.isEmpty()) {
                allDecks
            } else {
                allDecks.filter { it.id in config.selectedDeckIds }
            }

            val dueCards = ankiBridge.fetchDueCards(
                decks = allDecks,
                selectedDeckIds = config.selectedDeckIds,
                maxPerDeck = maxPerDeck,
                maxTotal = maxTotal
            )

            val allVisibleNames = visibleDecks.map { it.name }.toSet()
            val topLevelDue = visibleDecks
                .filter { deck ->
                    val parent = deck.name.substringBeforeLast("::", missingDelimiterValue = "")
                    parent.isEmpty() || parent !in allVisibleNames
                }
                .sumOf { it.totalDue }

            val now = System.currentTimeMillis()
            val snapshot = SyncSnapshot(
                protocolVersion = WearSyncProtocol.PROTOCOL_VERSION,
                generatedAtMs = now,
                decks = visibleDecks,
                cards = dueCards,
                totalDueAllDecks = topLevelDue.coerceAtLeast(dueCards.size),
                sourceInfo = "AnkiDroid",
                acceptedReviewIds = acceptedReviewIds
            )

            val gzipBytes = SyncPayloadCodec.encodeSnapshot(snapshot)
            val request = PutDataMapRequest.create(WearSyncProtocol.PATH_SNAPSHOT_DATA).apply {
                dataMap.putAsset(WearSyncProtocol.KEY_PAYLOAD_ASSET, Asset.createFromBytes(gzipBytes))
                dataMap.putLong(WearSyncProtocol.KEY_TIMESTAMP, now)
                dataMap.putInt(WearSyncProtocol.KEY_CARD_COUNT, dueCards.size)
            }.asPutDataRequest().setUrgent()

            dataClient.putDataItem(request).await()

            val payloadKb = gzipBytes.size / 1024f
            val appliedPrefix = if (appliedReviewsCount > 0) {
                "В AnkiDroid: +$appliedReviewsCount отв. · "
            } else {
                ""
            }
            val summary = "${appliedPrefix}На часы: ${dueCards.size} карт. (${String.format("%.1f", payloadKb)} КБ)"
            store.recordSyncOutcome(summary, now)
            SyncRunResult(
                success = true,
                summary = summary,
                cardsSent = dueCards.size,
                appliedReviews = appliedReviewsCount,
                payloadKb = payloadKb
            )
        }.getOrElse { error ->
            val msg = "Ошибка синхронизации: ${error.localizedMessage ?: "неизвестно"}"
            store.recordSyncOutcome(msg)
            SyncRunResult(false, msg)
        }
    }

    /**
     * Обрабатывает запрос часов `/ankiwear/v1/sync_request`.
     */
    suspend fun handleSyncRequestFromWatch(request: SyncRequest, sourceNodeId: String) {
        val result = pushFreshSnapshotToWatch(
            overrideMaxPerDeck = request.maxCardsPerDeck,
            overrideMaxTotal = request.maxTotalCards
        )
        if (!result.success) {
            sendAck(
                nodeId = sourceNodeId,
                ack = SyncAck(
                    processedAtMs = System.currentTimeMillis(),
                    errorMessage = result.summary
                )
            )
        }
    }

    /**
     * Принимает пакет оценок с часов, идемпотентно записывает их в AnkiDroid,
     * отправляет ACK и сразу пушит свежий снимок (включая acceptedReviewIds прямо в снимке).
     */
    suspend fun handleIncomingReviewBatch(
        batch: ReviewBatch,
        sourceNodeId: String?
    ): SyncAck = syncMutex.withLock {
        withContext(Dispatchers.IO) {
            if (!ankiBridge.hasPermission()) {
                val err = "Выдайте доступ к AnkiDroid в приложении на телефоне"
                val ack = SyncAck(
                    processedAtMs = System.currentTimeMillis(),
                    errorMessage = err
                )
                sendAckToWatch(sourceNodeId, ack)
                pendingWatchPullDeferred?.complete(SyncRunResult(false, err))
                return@withContext ack
            }

            val alreadyApplied = store.getAppliedReviewIds()
            val acceptedIds = mutableListOf<String>()
            var appliedCount = 0
            var skippedCount = 0
            var lastError: String? = null
            var lastWarmedDeckId: Long? = null

            val ordered = batch.reviews.sortedBy { it.reviewedAtMs }
            for (review in ordered) {
                if (review.reviewId in alreadyApplied) {
                    acceptedIds.add(review.reviewId)
                    skippedCount++
                    continue
                }

                // Прогреваем планировщик AnkiDroid при смене колоды
                if (lastWarmedDeckId != review.deckId) {
                    ankiBridge.warmUpDeckSchedule(review.deckId)
                    lastWarmedDeckId = review.deckId
                }

                val res = ankiBridge.submitReview(review)
                when {
                    res.applied -> {
                        acceptedIds.add(review.reviewId)
                        appliedCount++
                    }
                    res.notInQueue -> {
                        // Карточка уже отвечена в AnkiDroid или снята с очереди —
                        // подтверждаем reviewId, чтобы не зацикливать блокировку на часах!
                        acceptedIds.add(review.reviewId)
                        skippedCount++
                    }
                    else -> {
                        lastError = res.error ?: "AnkiDroid отклонил оценку"
                    }
                }
            }

            if (acceptedIds.isNotEmpty()) {
                store.markReviewsApplied(acceptedIds, appliedCount)
            }

            val ack = SyncAck(
                processedAtMs = System.currentTimeMillis(),
                acceptedReviewIds = acceptedIds,
                appliedCount = appliedCount,
                skippedCount = skippedCount,
                errorMessage = if (appliedCount == 0 && lastError != null) lastError else null
            )
            sendAckToWatch(sourceNodeId, ack)

            if (batch.requestFreshSnapshot) {
                val pushResult = pushFreshSnapshotUnlocked(
                    acceptedReviewIds = acceptedIds,
                    appliedReviewsCount = appliedCount
                )
                pendingWatchPullDeferred?.complete(pushResult)
            } else {
                val msg = if (lastError != null && appliedCount == 0) {
                    "Ошибка AnkiDroid: $lastError"
                } else {
                    "Принято с часов в AnkiDroid: $appliedCount отв."
                }
                store.recordSyncOutcome(msg)
                pendingWatchPullDeferred?.complete(
                    SyncRunResult(success = lastError == null, summary = msg, appliedReviews = appliedCount)
                )
            }

            ack
        }
    }

    suspend fun readAssetBytes(asset: Asset): ByteArray? = withContext(Dispatchers.IO) {
        runCatching {
            val result = dataClient.getFdForAsset(asset).await()
            try {
                result.inputStream.use { it.readBytes() }
            } finally {
                result.release()
            }
        }.getOrNull()
    }

    private suspend fun sendAckToWatch(preferredNodeId: String?, ack: SyncAck) {
        val targetNode = preferredNodeId ?: getConnectedWatchInfo().nodeId ?: return
        sendAck(targetNode, ack)
    }

    private suspend fun sendAck(nodeId: String, ack: SyncAck) {
        runCatching {
            val bytes = SyncPayloadCodec.encodeSyncAck(ack)
            messageClient
                .sendMessage(nodeId, WearSyncProtocol.PATH_MSG_SYNC_ACK, bytes)
                .await()
        }
    }
}
