package com.ankiwear.mobile.anki

import android.net.Uri

/**
 * Официальный контракт ContentProvider приложения AnkiDroid (`com.ichi2.anki.flashcards`).
 * Позволяет безопасно читать колоды, очередь повторений, отрендеренные карточки
 * и записывать оценки (Again/Hard/Good/Easy + timeTaken) прямо в планировщик AnkiDroid (SM-2 / FSRS).
 */
object FlashCardsContract {
    const val ANKIDROID_PACKAGE = "com.ichi2.anki"
    const val AUTHORITY = "com.ichi2.anki.flashcards"
    const val PERMISSION_READ_WRITE = "com.ichi2.anki.permission.READ_WRITE_DATABASE"

    val AUTHORITY_URI: Uri = Uri.parse("content://$AUTHORITY")

    object Deck {
        val CONTENT_ALL_URI: Uri = Uri.withAppendedPath(AUTHORITY_URI, "decks")

        const val DECK_ID = "deck_id"
        const val DECK_NAME = "deck_name"
        const val DECK_DESC = "deck_desc"
        const val DECK_COUNTS = "deck_count" // JSON array: [learnCount, reviewCount, newCount]
        const val DECK_DYN = "deck_dyn"      // 1 = filtered/dynamic deck
    }

    object ReviewInfo {
        val CONTENT_URI: Uri = Uri.withAppendedPath(AUTHORITY_URI, "schedule")

        const val NOTE_ID = "note_id"
        const val CARD_ORD = "ord"
        const val BUTTON_COUNT = "button_count"
        const val NEXT_REVIEW_TIMES = "next_review_times" // JSON array of formatted strings
        const val MEDIA_FILES = "media_files"
        const val EASE = "answer_ease"                    // 1=Again, 2=Hard, 3=Good, 4=Easy
        const val TIME_TAKEN = "time_taken"               // milliseconds
    }

    object Card {
        const val DECK_ID = "deck_id"
        const val CARD_NAME = "card_name"
        const val QUESTION = "question"
        const val ANSWER = "answer"
        const val QUESTION_SIMPLE = "question_simple"
        const val ANSWER_SIMPLE = "answer_simple"

        fun cardUri(noteId: Long, cardOrd: Int): Uri =
            AUTHORITY_URI.buildUpon()
                .appendPath("notes")
                .appendPath(noteId.toString())
                .appendPath("cards")
                .appendPath(cardOrd.toString())
                .build()
    }
}
