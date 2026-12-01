package com.ankiwear.shared.engine

import com.ankiwear.shared.model.DeckSummary

/**
 * Узел иерархии колод Anki (разделитель `::`), например:
 * "История Беларуси" -> ["Личности", "Термины раздел 2", ...].
 */
data class DeckNode(
    val deck: DeckSummary,
    val children: List<DeckNode>,
    val depth: Int,
    val isVirtualGroup: Boolean = false
) {
    val hasChildren: Boolean
        get() = children.isNotEmpty()

    val leafTopicCount: Int
        get() = if (children.isEmpty()) 1 else children.sumOf { it.leafTopicCount }

    val directChildrenCount: Int
        get() = children.size
}

/**
 * Строит адекватное дерево колод из плоского списка AnkiDroid (`A`, `A::B`, `A::B::C`)
 * с естественной сортировкой номеров разделов ("Раздел 2" раньше "Раздел 10").
 */
object DeckTreeBuilder {

    fun buildRoots(decks: List<DeckSummary>): List<DeckNode> {
        if (decks.isEmpty()) return emptyList()

        val byFullName = LinkedHashMap<String, DeckSummary>(decks.size)
        for (deck in decks) {
            byFullName[deck.name] = deck
        }

        // Гарантируем наличие виртуального родителя, если AnkiDroid вернул только подколоды
        val allPaths = LinkedHashSet<String>()
        for (deck in decks) {
            val parts = deck.name.split("::")
            var acc = ""
            for (part in parts) {
                acc = if (acc.isEmpty()) part else "$acc::$part"
                allPaths.add(acc)
            }
        }

        val childrenMap = HashMap<String?, MutableList<String>>()
        for (path in allPaths) {
            val sep = path.lastIndexOf("::")
            val parent = if (sep > 0) path.substring(0, sep) else null
            childrenMap.getOrPut(parent) { mutableListOf() }.add(path)
        }

        var virtualIdSeed = -10_000L

        fun buildNode(fullPath: String, depth: Int): DeckNode {
            val childPaths = childrenMap[fullPath]
                .orEmpty()
                .sortedWith { a, b ->
                    naturalCompare(
                        a.substringAfterLast("::"),
                        b.substringAfterLast("::")
                    )
                }
            val childNodes = childPaths.map { buildNode(it, depth + 1) }

            val existing = byFullName[fullPath]
            return if (existing != null) {
                DeckNode(
                    deck = existing,
                    children = childNodes,
                    depth = depth,
                    isVirtualGroup = false
                )
            } else {
                // Виртуальный контейнер: суммируем счётчики дочерних узлов
                val sumNew = childNodes.sumOf { it.deck.newCount }
                val sumLearn = childNodes.sumOf { it.deck.learnCount }
                val sumReview = childNodes.sumOf { it.deck.reviewCount }
                DeckNode(
                    deck = DeckSummary(
                        id = virtualIdSeed--,
                        name = fullPath,
                        newCount = sumNew,
                        learnCount = sumLearn,
                        reviewCount = sumReview,
                        isFiltered = false
                    ),
                    children = childNodes,
                    depth = depth,
                    isVirtualGroup = true
                )
            }
        }

        val rootPaths = childrenMap[null]
            .orEmpty()
            .sortedWith { a, b -> naturalCompare(a, b) }

        return rootPaths.map { buildNode(it, depth = 0) }
    }

    fun findNodeByPath(roots: List<DeckNode>, fullPath: String): DeckNode? {
        for (node in roots) {
            if (node.deck.name == fullPath) return node
            if (fullPath.startsWith("${node.deck.name}::")) {
                val found = findNodeByPath(node.children, fullPath)
                if (found != null) return found
            }
        }
        return null
    }

    /**
     * Разворачивает дерево в правильном порядке обхода (предок -> его дети) для отображения
     * древовидного списка с отступами в компаньоне на телефоне.
     */
    fun flatten(roots: List<DeckNode>): List<DeckNode> {
        val result = ArrayList<DeckNode>()
        fun visit(node: DeckNode) {
            result.add(node)
            for (child in node.children) {
                visit(child)
            }
        }
        for (root in roots) visit(root)
        return result
    }

    /**
     * Естественное сравнение строк с числами:
     * "Раздел 2" < "Раздел 10", "Тема 1.2" < "Тема 1.11".
     */
    fun naturalCompare(a: String, b: String): Int {
        var i = 0
        var j = 0
        val lenA = a.length
        val lenB = b.length

        while (i < lenA && j < lenB) {
            val ca = a[i]
            val cb = b[j]
            if (ca.isDigit() && cb.isDigit()) {
                var endA = i
                while (endA < lenA && a[endA].isDigit()) endA++
                var endB = j
                while (endB < lenB && b[endB].isDigit()) endB++

                val numA = a.substring(i, endA).trimStart('0')
                val numB = b.substring(j, endB).trimStart('0')

                if (numA.length != numB.length) {
                    return numA.length.compareTo(numB.length)
                }
                val cmpNum = numA.compareTo(numB)
                if (cmpNum != 0) return cmpNum

                // Если числовые значения равны ("02" и "2"), короче идёт раньше
                val rawLenCmp = (endA - i).compareTo(endB - j)
                if (rawLenCmp != 0) return rawLenCmp

                i = endA
                j = endB
            } else {
                val cmpChar = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (cmpChar != 0) return cmpChar
                i++
                j++
            }
        }
        return (lenA - i).compareTo(lenB - j)
    }
}
