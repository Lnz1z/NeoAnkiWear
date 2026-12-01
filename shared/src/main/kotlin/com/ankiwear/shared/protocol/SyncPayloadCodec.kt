package com.ankiwear.shared.protocol

import com.ankiwear.shared.model.ReviewBatch
import com.ankiwear.shared.model.SyncAck
import com.ankiwear.shared.model.SyncRequest
import com.ankiwear.shared.model.SyncSnapshot
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Компактный кодек JSON + GZIP для минимизации времени активности Bluetooth-модуля часов.
 */
object SyncPayloadCodec {

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        explicitNulls = false
        isLenient = true
    }

    fun encodeSnapshot(snapshot: SyncSnapshot): ByteArray =
        gzip(json.encodeToString(snapshot).toByteArray(Charsets.UTF_8))

    fun decodeSnapshot(bytes: ByteArray): SyncSnapshot =
        json.decodeFromString(gunzip(bytes).toString(Charsets.UTF_8))

    fun encodeReviewBatch(batch: ReviewBatch): ByteArray =
        gzip(json.encodeToString(batch).toByteArray(Charsets.UTF_8))

    fun decodeReviewBatch(bytes: ByteArray): ReviewBatch =
        json.decodeFromString(gunzip(bytes).toString(Charsets.UTF_8))

    fun encodeSyncAck(ack: SyncAck): ByteArray =
        gzip(json.encodeToString(ack).toByteArray(Charsets.UTF_8))

    fun decodeSyncAck(bytes: ByteArray): SyncAck =
        json.decodeFromString(gunzip(bytes).toString(Charsets.UTF_8))

    fun encodeSyncRequest(request: SyncRequest): ByteArray =
        gzip(json.encodeToString(request).toByteArray(Charsets.UTF_8))

    fun decodeSyncRequest(bytes: ByteArray): SyncRequest =
        json.decodeFromString(gunzip(bytes).toString(Charsets.UTF_8))

    internal fun gzip(input: ByteArray): ByteArray {
        val output = ByteArrayOutputStream(input.size / 2 + 32)
        GZIPOutputStream(output).use { it.write(input) }
        return output.toByteArray()
    }

    internal fun gunzip(input: ByteArray): ByteArray {
        GZIPInputStream(ByteArrayInputStream(input)).use { gis ->
            return gis.readBytes()
        }
    }
}
