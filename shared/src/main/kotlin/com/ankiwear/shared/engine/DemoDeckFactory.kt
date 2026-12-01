package com.ankiwear.shared.engine

import com.ankiwear.shared.model.DeckSummary
import com.ankiwear.shared.model.SyncSnapshot
import com.ankiwear.shared.model.WearCard

/**
 * Демо-колода с иерархической структурой (главная колода -> темы внутри),
 * чтобы проверить древовидную навигацию и стиль Kirigami на Galaxy Watch до подключения телефона.
 */
object DemoDeckFactory {

    const val DEMO_ROOT_DECK_ID = -1000L
    const val DEMO_TOPIC_PEOPLE_ID = -1001L
    const val DEMO_TOPIC_TERMS_ID = -1002L

    // Обратная совместимость: демо-карточки имеют отрицательный deckId
    fun isDemoDeckId(deckId: Long): Boolean = deckId < 0L

    fun createDemoSnapshot(nowMs: Long): SyncSnapshot {
        val cards = listOf(
            WearCard(
                noteId = -101L,
                cardOrd = 0,
                deckId = DEMO_TOPIC_PEOPLE_ID,
                front = "Франциск Скорина",
                back = "Восточнославянский первопечатник и просветитель (1517 г., Прага — «Псалтырь»).",
                nextIntervals = listOf("<1м", "6м", "10м", "4д"),
                dueOrder = 0
            ),
            WearCard(
                noteId = -102L,
                cardOrd = 0,
                deckId = DEMO_TOPIC_PEOPLE_ID,
                front = "Лев Сапега",
                back = "Канцлер ВКЛ, один из главных авторов Статута ВКЛ 1588 года.",
                nextIntervals = listOf("<1м", "6м", "1д", "4д"),
                dueOrder = 1
            ),
            WearCard(
                noteId = -103L,
                cardOrd = 0,
                deckId = DEMO_TOPIC_TERMS_ID,
                front = "Волочная помера (1557) — это [...]",
                back = "«Аграрная реформа Сигизмунда II Августа в ВКЛ, обмер земель на волоки (≈21,36 га)».",
                nextIntervals = listOf("<1м", "10м", "2д", "5д"),
                dueOrder = 2
            ),
            WearCard(
                noteId = -104L,
                cardOrd = 0,
                deckId = DEMO_TOPIC_TERMS_ID,
                front = "Магдебургское право",
                back = "Система городского самоуправления, освобождавшая город от власти феодалов и воевод.",
                nextIntervals = listOf("<1м", "6м", "10м", "4д"),
                dueOrder = 3
            ),
            WearCard(
                noteId = -105L,
                cardOrd = 0,
                deckId = DEMO_TOPIC_TERMS_ID,
                front = "Поворот безеля Galaxy Watch 6 Classic позволяет [...]",
                back = "«плавно прокручивать дерево колод и длинные карточки одной рукой»",
                nextIntervals = listOf("<1м", "6м", "1д", "4д"),
                dueOrder = 4
            )
        )

        val decks = listOf(
            DeckSummary(
                id = DEMO_ROOT_DECK_ID,
                name = "Демо · История",
                newCount = 3,
                learnCount = 1,
                reviewCount = 1
            ),
            DeckSummary(
                id = DEMO_TOPIC_PEOPLE_ID,
                name = "Демо · История::Личности",
                newCount = 2,
                learnCount = 0,
                reviewCount = 0
            ),
            DeckSummary(
                id = DEMO_TOPIC_TERMS_ID,
                name = "Демо · История::Термины раздел 1",
                newCount = 1,
                learnCount = 1,
                reviewCount = 1
            )
        )

        return SyncSnapshot(
            generatedAtMs = nowMs,
            decks = decks,
            cards = cards,
            totalDueAllDecks = cards.size,
            sourceInfo = "Демо-режим"
        )
    }
}
