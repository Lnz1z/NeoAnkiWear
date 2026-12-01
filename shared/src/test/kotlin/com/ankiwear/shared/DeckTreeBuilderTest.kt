package com.ankiwear.shared

import com.ankiwear.shared.engine.DeckTreeBuilder
import com.ankiwear.shared.model.DeckSummary
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DeckTreeBuilderTest {

    @Test
    fun `builds hierarchy and sorts numbered topics naturally`() {
        val decks = listOf(
            DeckSummary(1L, "История Беларуси", newCount = 60),
            DeckSummary(2L, "История Беларуси::Термины раздел 10", newCount = 15),
            DeckSummary(3L, "История Беларуси::Термины раздел 2", newCount = 30),
            DeckSummary(4L, "История Беларуси::Личности", newCount = 15),
            DeckSummary(5L, "История Беларуси::Термины раздел 1", newCount = 0)
        )

        val roots = DeckTreeBuilder.buildRoots(decks)
        assertEquals(1, roots.size)

        val root = roots.first()
        assertEquals("История Беларуси", root.deck.name)
        assertTrue(root.hasChildren)
        assertEquals(4, root.directChildrenCount)

        val childNames = root.children.map { it.deck.shortName }
        assertEquals(
            listOf("Личности", "Термины раздел 1", "Термины раздел 2", "Термины раздел 10"),
            childNames
        )

        val found = DeckTreeBuilder.findNodeByPath(roots, "История Беларуси::Термины раздел 2")
        assertNotNull(found)
        assertEquals(30, found!!.deck.newCount)
    }

    @Test
    fun `creates virtual parent when only child subdecks exist`() {
        val decks = listOf(
            DeckSummary(10L, "Биология::Раздел 1", newCount = 12),
            DeckSummary(11L, "Биология::Раздел 2", newCount = 8, reviewCount = 4)
        )

        val roots = DeckTreeBuilder.buildRoots(decks)
        assertEquals(1, roots.size)
        assertTrue(roots.first().isVirtualGroup)
        assertEquals("Биология", roots.first().deck.name)
        assertEquals(20, roots.first().deck.newCount)
        assertEquals(4, roots.first().deck.reviewCount)

        val flat = DeckTreeBuilder.flatten(roots)
        assertEquals(3, flat.size)
        assertEquals(0, flat[0].depth)
        assertEquals(1, flat[1].depth)
        assertEquals(1, flat[2].depth)
    }
}
