package com.ankiwear.mobile.sync

import com.ankiwear.mobile.AnkiWearMobileApp
import com.ankiwear.shared.protocol.SyncPayloadCodec
import com.ankiwear.shared.protocol.WearSyncProtocol
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Фоновый мост на телефоне: реагирует на запросы синхронизации и пакеты оценок с Galaxy Watch
 * даже когда экран телефона выключен, мгновенно применяя их в AnkiDroid.
 */
class PhoneWearableListenerService : WearableListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val app = application as AnkiWearMobileApp
        val syncManager = app.syncManager
        val sourceNodeId = messageEvent.sourceNodeId
        val payload = messageEvent.data

        when (messageEvent.path) {
            WearSyncProtocol.PATH_MSG_SYNC_REQUEST -> {
                serviceScope.launch {
                    runCatching {
                        val req = SyncPayloadCodec.decodeSyncRequest(payload)
                        syncManager.handleSyncRequestFromWatch(req, sourceNodeId)
                    }
                }
            }

            WearSyncProtocol.PATH_MSG_SUBMIT_REVIEWS -> {
                serviceScope.launch {
                    runCatching {
                        val batch = SyncPayloadCodec.decodeReviewBatch(payload)
                        syncManager.handleIncomingReviewBatch(batch, sourceNodeId)
                    }
                }
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val app = application as AnkiWearMobileApp
        val syncManager = app.syncManager

        val assets = buildList {
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearSyncProtocol.PATH_REVIEWS_UPLOAD_DATA
                ) {
                    val asset = DataMapItem.fromDataItem(event.dataItem)
                        .dataMap
                        .getAsset(WearSyncProtocol.KEY_PAYLOAD_ASSET)
                    if (asset != null) add(asset)
                }
            }
        }

        if (assets.isEmpty()) return

        serviceScope.launch {
            for (asset in assets) {
                runCatching {
                    val bytes = syncManager.readAssetBytes(asset) ?: return@runCatching
                    val batch = SyncPayloadCodec.decodeReviewBatch(bytes)
                    syncManager.handleIncomingReviewBatch(batch, sourceNodeId = null)
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
