package com.ankiwear.shared.model

import kotlinx.serialization.Serializable

/**
 * Компактная сводка колоды AnkiDroid для отображения на экране часов.
 */
@Serializable
data class DeckSummary(
    val id: Long,
    val name: String,
    val newCount: Int = 0,
    val learnCount: Int = 0,
    val reviewCount: Int = 0,
    val isFiltered: Boolean = false
) {
    val totalDue: Int
        get() = (newCount + learnCount + reviewCount).coerceAtLeast(0)

    /**
     * Короткое имя конечной подколоды для узкого круглого экрана Galaxy Watch.
     * Например: "English::C1::Phrasal Verbs" -> "Phrasal Verbs".
     */
    val shortName: String
        get() = name.substringAfterLast("::").ifBlank { name }

    /**
     * Родительский путь, если колода вложенная (например "English › C1").
     */
    val parentPath: String?
        get() {
            val idx = name.lastIndexOf("::")
            return if (idx > 0) name.substring(0, idx).replace("::", " › ") else null
        }
}
