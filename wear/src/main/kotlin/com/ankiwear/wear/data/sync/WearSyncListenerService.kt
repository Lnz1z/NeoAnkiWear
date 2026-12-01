package com.ankiwear.wear.data.sync

import com.ankiwear.shared.protocol.SyncPayloadCodec
import com.ankiwear.shared.protocol.WearSyncProtocol
import com.ankiwear.wear.AnkiWearApp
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
 * Событийная служба приёма снимков AnkiDroid, ACK и запросов pull_reviews от телефона.
 * Просыпается системой только при реальном приходе данных и сразу завершает работу.
 */
class WearSyncListenerService : WearableListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val app = application as AnkiWearApp
        val syncClient = app.syncClient

        val assetsToProcess = buildList {
            for (event in dataEvents) {
                if (event.type == DataEvent.TYPE_CHANGED &&
                    event.dataItem.uri.path == WearSyncProtocol.PATH_SNAPSHOT_DATA
                ) {
                    val asset = DataMapItem.fromDataItem(event.dataItem)
                        .dataMap
                        .getAsset(WearSyncProtocol.KEY_PAYLOAD_ASSET)
                    if (asset != null) add(asset)
                }
            }
        }

        if (assetsToProcess.isEmpty()) return

        serviceScope.launch {
            for (asset in assetsToProcess) {
                runCatching {
                    val bytes = syncClient.readAssetBytes(asset) ?: return@runCatching
                    val snapshot = SyncPayloadCodec.decodeSnapshot(bytes)
                    syncClient.applyIncomingSnapshot(snapshot)
                }
            }
        }
    }

    override fun onMessageReceived(messageEvent: MessageEvent) {
        val app = application as AnkiWearApp
        when (messageEvent.path) {
            WearSyncProtocol.PATH_MSG_SYNC_ACK -> {
                val data = messageEvent.data
                serviceScope.launch {
                    runCatching {
                        val ack = SyncPayloadCodec.decodeSyncAck(data)
                        app.syncClient.applyIncomingAck(ack)
                    }
                }
            }

            WearSyncProtocol.PATH_MSG_PULL_REVIEWS -> {
                val phoneNodeId = messageEvent.sourceNodeId
                serviceScope.launch {
                    app.syncClient.respondToPhonePullRequest(phoneNodeId)
                }
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
