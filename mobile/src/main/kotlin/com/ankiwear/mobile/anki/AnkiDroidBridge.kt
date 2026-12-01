package com.ankiwear.mobile.anki

import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import com.ankiwear.shared.model.DeckSummary
import com.ankiwear.shared.model.PendingReview
import com.ankiwear.shared.model.WearCard
import com.ankiwear.shared.protocol.WearSyncProtocol
import com.ankiwear.shared.text.HtmlCardCleaner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Прямой мост к базе AnkiDroid через официальный ContentProvider API.
 * Вся тяжёлая работа (запросы к SQLite AnkiDroid, очистка HTML/CSS/Cloze) выполняется здесь,
 * на процессоре телефона, чтобы часы Galaxy Watch оставались максимально быстрыми и экономичными.
 */
class AnkiDroidBridge(private val context: Context) {

    fun isAnkiDroidInstalled(): Boolean {
        val pm = context.packageManager
        val hasProvider = runCatching {
            pm.resolveContentProvider(FlashCardsContract.AUTHORITY, 0) != null
        }.getOrDefault(false)
        if (hasProvider) return true

        return runCatching {
            pm.getPackageInfo(FlashCardsContract.ANKIDROID_PACKAGE, 0)
            true
        }.getOrDefault(false)
    }

    fun hasPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            FlashCardsContract.PERMISSION_READ_WRITE
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Загружает список всех колод из AnkiDroid вместе со счётчиками (новые / изучаемые / повторения).
     */
    suspend fun fetchDecks(): List<DeckSummary> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()

        val result = mutableListOf<DeckSummary>()
        val projection = arrayOf(
            FlashCardsContract.Deck.DECK_ID,
            FlashCardsContract.Deck.DECK_NAME,
            FlashCardsContract.Deck.DECK_COUNTS,
            FlashCardsContract.Deck.DECK_DYN
        )

        val cursor = runCatching {
            context.contentResolver.query(
                FlashCardsContract.Deck.CONTENT_ALL_URI,
                projection,
                null,
                null,
                null
            )
        }.getOrElse {
            context.contentResolver.query(
                FlashCardsContract.Deck.CONTENT_ALL_URI,
                null,
                null,
                null,
                null
            )
        }

        cursor?.use { c ->
            val idIdx = c.getColumnIndex(FlashCardsContract.Deck.DECK_ID)
            val nameIdx = c.getColumnIndex(FlashCardsContract.Deck.DECK_NAME)
            val countsIdx = c.getColumnIndex(FlashCardsContract.Deck.DECK_COUNTS)
            val dynIdx = c.getColumnIndex(FlashCardsContract.Deck.DECK_DYN)

            while (c.moveToNext()) {
                val deckId = if (idIdx >= 0) c.getLong(idIdx) else continue
                val deckName = if (nameIdx >= 0) c.getString(nameIdx) ?: "Колода" else "Колода"
                val countsRaw = if (countsIdx >= 0) c.getString(countsIdx) else null
                val isFiltered = dynIdx >= 0 && c.getInt(dynIdx) == 1

                val (learnCount, reviewCount, newCount) = parseDeckCounts(countsRaw)
                result.add(
                    DeckSummary(
                        id = deckId,
                        name = deckName,
                        newCount = newCount,
                        learnCount = learnCount,
                        reviewCount = reviewCount,
                        isFiltered = isFiltered
                    )
                )
            }
        }

        result.sortedWith(compareByDescending<DeckSummary> { it.totalDue }.thenBy { it.name })
    }

    /**
     * Загружает запланированные карточки (новые, изучаемые и на повторение) для выбранных колод.
     *
     * Важные исправления для вложенных колод (`Родитель::Тема`):
     * 1. Сначала обходим самые глубокие подколоды (листья), чтобы родительская колода не перехватывала
     *    карточки подколод и не оставляла темы пустыми.
     * 2. Для каждой карточки сохраняем её ИСТИННЫЙ `deck_id` из AnkiDroid (`Card.DECK_ID`).
     * 3. Бюджет [maxTotal] распределяется справедливо по всем непустым колодам, а не съедается первыми 2-3.
     */
    suspend fun fetchDueCards(
        decks: List<DeckSummary>,
        selectedDeckIds: Set<Long>,
        maxPerDeck: Int = WearSyncProtocol.DEFAULT_MAX_CARDS_PER_DECK,
        maxTotal: Int = WearSyncProtocol.DEFAULT_MAX_TOTAL_CARDS
    ): List<WearCard> = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext emptyList()

        val selectedSet = expandSelectedWithChildren(decks, selectedDeckIds)
        val nonEmptyDecks = decks
            .filter { selectedSet.isEmpty() || it.id in selectedSet }
            .filter { it.totalDue > 0 }

        if (nonEmptyDecks.isEmpty()) return@withContext emptyList()

        // Сортируем от самых глубоких подколод к родителям: "A::B::C" раньше "A::B" и "A"
        val orderedDecks = nonEmptyDecks.sortedWith(
            compareByDescending<DeckSummary> { it.name.split("::").size }
                .thenBy { it.name }
        )

        // Определяем листовые колоды (у которых нет дочерних с карточками), чтобы справедливо поделить лимит
        val parentNames = nonEmptyDecks.mapNotNull { d ->
            val idx = d.name.lastIndexOf("::")
            if (idx > 0) d.name.substring(0, idx) else null
        }.toSet()
        val leafCount = orderedDecks.count { it.name !in parentNames }.coerceAtLeast(1)

        // Гарантированная минимальная квота на каждую тему, чтобы ни одна тема не осталась пустой
        val fairSharePerDeck = (maxTotal / leafCount).coerceIn(25, maxPerDeck)

        val collected = mutableListOf<WearCard>()
        val seenKeys = HashSet<String>()
        var globalOrder = 0

        val scheduleProjection = arrayOf(
            FlashCardsContract.ReviewInfo.NOTE_ID,
            FlashCardsContract.ReviewInfo.CARD_ORD,
            FlashCardsContract.ReviewInfo.BUTTON_COUNT,
            FlashCardsContract.ReviewInfo.NEXT_REVIEW_TIMES
        )

        fun queryDeck(deck: DeckSummary, limit: Int) {
            if (limit <= 0 || collected.size >= maxTotal) return

            val scheduleCursor = runCatching {
                context.contentResolver.query(
                    FlashCardsContract.ReviewInfo.CONTENT_URI,
                    scheduleProjection,
                    "limit=?, deckID=?",
                    arrayOf(limit.toString(), deck.id.toString()),
                    null
                )
            }.getOrElse {
                context.contentResolver.query(
                    FlashCardsContract.ReviewInfo.CONTENT_URI,
                    null,
                    "limit=?, deckID=?",
                    arrayOf(limit.toString(), deck.id.toString()),
                    null
                )
            }

            scheduleCursor?.use { cursor ->
                val noteIdIdx = cursor.getColumnIndex(FlashCardsContract.ReviewInfo.NOTE_ID)
                val ordIdx = cursor.getColumnIndex(FlashCardsContract.ReviewInfo.CARD_ORD)
                val btnIdx = cursor.getColumnIndex(FlashCardsContract.ReviewInfo.BUTTON_COUNT)
                val timesIdx = cursor.getColumnIndex(FlashCardsContract.ReviewInfo.NEXT_REVIEW_TIMES)

                while (cursor.moveToNext() && collected.size < maxTotal) {
                    val noteId = if (noteIdIdx >= 0) cursor.getLong(noteIdIdx) else continue
                    val cardOrd = if (ordIdx >= 0) cursor.getInt(ordIdx) else 0
                    val cardKey = "$noteId:$cardOrd"
                    if (!seenKeys.add(cardKey)) continue

                    val buttonCount = if (btnIdx >= 0) cursor.getInt(btnIdx).coerceIn(2, 4) else 4
                    val intervals = parseStringArrayJson(
                        if (timesIdx >= 0) cursor.getString(timesIdx) else null
                    )

                    val rendered = fetchRenderedCard(noteId, cardOrd, fallbackDeckId = deck.id) ?: continue
                    val cleaned = HtmlCardCleaner.cleanCard(
                        rawQuestion = rendered.question,
                        rawAnswer = rendered.answer,
                        maxChars = WearSyncProtocol.MAX_CARD_TEXT_CHARS
                    )

                    collected.add(
                        WearCard(
                            noteId = noteId,
                            cardOrd = cardOrd,
                            deckId = rendered.deckId,
                            front = cleaned.front,
                            back = cleaned.back,
                            nextIntervals = intervals,
                            buttonCount = buttonCount,
                            hasAudio = cleaned.hasAudio,
                            hasImage = cleaned.hasImage,
                            dueOrder = globalOrder++
                        )
                    )
                }
            }
        }

        // Проход 1: справедливо загружаем карточки из каждой колоды по базовой квоте
        for (deck in orderedDecks) {
            if (collected.size >= maxTotal) break
            val limit = minOf(fairSharePerDeck, maxTotal - collected.size)
            queryDeck(deck, limit)
        }

        // Проход 2: если остался общий бюджет и у каких-то колод квота была < maxPerDeck, добираем
        if (collected.size < maxTotal && fairSharePerDeck < maxPerDeck) {
            for (deck in orderedDecks) {
                if (collected.size >= maxTotal) break
                val limit = minOf(maxPerDeck, maxTotal - collected.size)
                queryDeck(deck, limit)
            }
        }

        collected
    }

    /**
     * Если пользователь выбрал родительскую колоду, автоматически включаем и все её подколоды.
     */
    private fun expandSelectedWithChildren(
        decks: List<DeckSummary>,
        selectedDeckIds: Set<Long>
    ): Set<Long> {
        if (selectedDeckIds.isEmpty()) return emptySet()
        val selectedNames = decks.filter { it.id in selectedDeckIds }.map { it.name }
        val expanded = selectedDeckIds.toMutableSet()
        for (deck in decks) {
            if (selectedNames.any { parent -> deck.name.startsWith("$parent::") }) {
                expanded.add(deck.id)
            }
        }
        return expanded
    }

    data class ReviewSubmitResult(
        val applied: Boolean,
        val notInQueue: Boolean = false,
        val error: String? = null
    )

    /**
     * Подготавливает планировщик AnkiDroid к приёму ответов для конкретной колоды:
     * в некоторых версиях AnkiDroid CardContentProvider.update(SCHEDULE) ожидает,
     * что нужная колода уже выбрана через query(SCHEDULE, deckID=...).
     */
    suspend fun warmUpDeckSchedule(deckId: Long) = withContext(Dispatchers.IO) {
        if (!hasPermission()) return@withContext
        runCatching {
            context.contentResolver.query(
                FlashCardsContract.ReviewInfo.CONTENT_URI,
                arrayOf(FlashCardsContract.ReviewInfo.NOTE_ID),
                "limit=?, deckID=?",
                arrayOf("1", deckId.toString()),
                null
            )?.close()
        }
    }

    /**
     * Отправляет оценку карточки (Again/Hard/Good/Easy) и время ответа прямо в планировщик AnkiDroid.
     */
    suspend fun submitReview(review: PendingReview): ReviewSubmitResult = withContext(Dispatchers.IO) {
        if (!hasPermission()) {
            return@withContext ReviewSubmitResult(
                applied = false,
                error = "Нет разрешения на доступ к базе AnkiDroid"
            )
        }

        val values = ContentValues().apply {
            put(FlashCardsContract.ReviewInfo.NOTE_ID, review.noteId)
            put(FlashCardsContract.ReviewInfo.CARD_ORD, review.cardOrd)
            put(FlashCardsContract.ReviewInfo.EASE, review.ease.coerceIn(1, 4))
            put(
                FlashCardsContract.ReviewInfo.TIME_TAKEN,
                WearSyncProtocol.clampReviewTimeMs(review.timeTakenMs)
            )
        }

        return@withContext runCatching {
            val updated = context.contentResolver.update(
                FlashCardsContract.ReviewInfo.CONTENT_URI,
                values,
                null,
                null
            )
            if (updated > 0) {
                ReviewSubmitResult(applied = true)
            } else {
                // В AnkiDroid update() возвращает 0, если карточка уже отвечена/снята с очереди
                ReviewSubmitResult(applied = false, notInQueue = true)
            }
        }.getOrElse { ex ->
            ReviewSubmitResult(
                applied = false,
                error = ex.localizedMessage ?: ex.javaClass.simpleName
            )
        }
    }

    private data class RenderedCard(
        val deckId: Long,
        val question: String,
        val answer: String
    )

    private fun fetchRenderedCard(
        noteId: Long,
        cardOrd: Int,
        fallbackDeckId: Long
    ): RenderedCard? {
        val uri = FlashCardsContract.Card.cardUri(noteId, cardOrd)
        val projection = arrayOf(
            FlashCardsContract.Card.DECK_ID,
            FlashCardsContract.Card.QUESTION_SIMPLE,
            FlashCardsContract.Card.ANSWER_SIMPLE,
            FlashCardsContract.Card.QUESTION,
            FlashCardsContract.Card.ANSWER
        )

        return runCatching {
            val cardCursor = runCatching {
                context.contentResolver.query(uri, projection, null, null, null)
            }.getOrElse {
                context.contentResolver.query(uri, null, null, null, null)
            }
            cardCursor?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null
                val deckIdx = cursor.getColumnIndex(FlashCardsContract.Card.DECK_ID)
                val qSimpleIdx = cursor.getColumnIndex(FlashCardsContract.Card.QUESTION_SIMPLE)
                val aSimpleIdx = cursor.getColumnIndex(FlashCardsContract.Card.ANSWER_SIMPLE)
                val qFullIdx = cursor.getColumnIndex(FlashCardsContract.Card.QUESTION)
                val aFullIdx = cursor.getColumnIndex(FlashCardsContract.Card.ANSWER)

                val realDeckId = if (deckIdx >= 0 && !cursor.isNull(deckIdx)) {
                    cursor.getLong(deckIdx)
                } else {
                    fallbackDeckId
                }

                val qSimple = if (qSimpleIdx >= 0) cursor.getString(qSimpleIdx) else null
                val aSimple = if (aSimpleIdx >= 0) cursor.getString(aSimpleIdx) else null
                val qFull = if (qFullIdx >= 0) cursor.getString(qFullIdx) else null
                val aFull = if (aFullIdx >= 0) cursor.getString(aFullIdx) else null

                val question = qSimple?.takeIf { it.isNotBlank() } ?: qFull.orEmpty()
                val answer = aSimple?.takeIf { it.isNotBlank() } ?: aFull.orEmpty()
                RenderedCard(deckId = realDeckId, question = question, answer = answer)
            }
        }.getOrNull()
    }

    /**
     * В AnkiDroid `deck_count` имеет формат JSON `[learnCount, reviewCount, newCount]`.
     */
    private fun parseDeckCounts(raw: String?): Triple<Int, Int, Int> {
        if (raw.isNullOrBlank()) return Triple(0, 0, 0)
        return runCatching {
            val arr = JSONArray(raw)
            val learn = arr.optInt(0, 0).coerceAtLeast(0)
            val review = arr.optInt(1, 0).coerceAtLeast(0)
            val newCards = arr.optInt(2, 0).coerceAtLeast(0)
            Triple(learn, review, newCards)
        }.getOrDefault(Triple(0, 0, 0))
    }

    private fun parseStringArrayJson(raw: String?): List<String> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { idx -> arr.optString(idx, "") }
        }.getOrDefault(emptyList())
    }
}
