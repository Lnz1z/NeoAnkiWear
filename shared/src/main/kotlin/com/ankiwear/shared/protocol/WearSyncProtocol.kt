package com.ankiwear.shared.protocol

/**
 * Единые константы протокола синхронизации Wear OS Data Layer между часами (:wear) и телефоном (:mobile).
 */
object WearSyncProtocol {
    const val PROTOCOL_VERSION = 1

    // Capabilities (объявлены в res/values/wear.xml соответствующих модулей)
    const val CAPABILITY_PHONE = "ankiwear_phone"
    const val CAPABILITY_WATCH = "ankiwear_watch"

    // DataClient пути (передача сжатых снимков и крупных пакетов через Asset)
    const val PATH_SNAPSHOT_DATA = "/ankiwear/v1/snapshot"
    const val PATH_REVIEWS_UPLOAD_DATA = "/ankiwear/v1/reviews_upload"

    // MessageClient пути (быстрые команды и небольшие пакеты <= 60 КБ)
    const val PATH_MSG_SYNC_REQUEST = "/ankiwear/v1/sync_request"
    const val PATH_MSG_PULL_REVIEWS = "/ankiwear/v1/pull_reviews"
    const val PATH_MSG_SUBMIT_REVIEWS = "/ankiwear/v1/submit_reviews"
    const val PATH_MSG_SYNC_ACK = "/ankiwear/v1/sync_ack"

    // Ключи DataMap
    const val KEY_PAYLOAD_ASSET = "payload_gzip"
    const val KEY_TIMESTAMP = "timestamp_ms"
    const val KEY_CARD_COUNT = "card_count"

    // Ограничения для экономии памяти, трафика и батареи часов
    const val MAX_DIRECT_MESSAGE_BYTES = 60 * 1024
    const val DEFAULT_MAX_CARDS_PER_DECK = 50
    const val DEFAULT_MAX_TOTAL_CARDS = 800
    const val MAX_CARD_TEXT_CHARS = 1200

    // Безопасные границы времени ответа для статистики AnkiDroid (0.5 сек .. 60 сек)
    const val MIN_REVIEW_TIME_MS = 500L
    const val MAX_REVIEW_TIME_MS = 60_000L

    fun clampReviewTimeMs(rawMs: Long): Long =
        rawMs.coerceIn(MIN_REVIEW_TIME_MS, MAX_REVIEW_TIME_MS)
}
