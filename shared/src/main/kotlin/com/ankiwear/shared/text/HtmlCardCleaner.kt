package com.ankiwear.shared.text

import com.ankiwear.shared.protocol.WearSyncProtocol

/**
 * Результат очистки HTML-стороны карточки AnkiDroid для компактного отображения на круглом экране часов.
 */
data class CleanedCardContent(
    val front: String,
    val back: String,
    val hasAudio: Boolean,
    val hasImage: Boolean
)

/**
 * Лёгкий и быстрый очиститель HTML Anki.
 * Выполняется на ТЕЛЕФОНЕ перед отправкой пакета на часы, чтобы не тратить CPU и батарею Galaxy Watch
 * и полностью исключить тяжёлый WebView на часах.
 */
object HtmlCardCleaner {

    private val styleBlockRegex = Regex("(?is)<style[^>]*>.*?</style>")
    private val scriptBlockRegex = Regex("(?is)<script[^>]*>.*?</script>")
    private val commentRegex = Regex("(?s)<!--.*?-->")
    private val hrAnswerRegex = Regex("(?i)<hr\\s+[^>]*id\\s*=\\s*[\"']?answer[\"']?[^>]*>")
    private val soundTagRegex = Regex("\\[sound:[^\\]]+\\]")
    private val imgTagRegex = Regex("(?i)<img\\b[^>]*>")
    private val brTagRegex = Regex("(?i)<br\\s*/?>")
    private val blockCloseRegex = Regex("(?i)</(?:p|div|tr|h[1-6]|blockquote|section|article)>")
    private val liOpenRegex = Regex("(?i)<li\\b[^>]*>")
    private val liCloseRegex = Regex("(?i)</li>")
    private val clozeSpanRegex = Regex("(?is)<span[^>]*class\\s*=\\s*[\"'][^\"']*cloze[^\"']*[\"'][^>]*>(.*?)</span>")
    private val anyHtmlTagRegex = Regex("(?s)<[^>]+>")
    private val numericDecEntityRegex = Regex("&#(\\d+);")
    private val numericHexEntityRegex = Regex("&#[xX]([0-9a-fA-F]+);")
    private val multiSpacesRegex = Regex("[ \\t\\x0B\\f\\r]+")
    private val multiNewlinesRegex = Regex("\\n{3,}")

    /**
     * Очищает пару вопрос/ответ, автоматически вырезая дублирование вопроса перед `<hr id=answer>` в ответе.
     */
    fun cleanCard(
        rawQuestion: String,
        rawAnswer: String,
        maxChars: Int = WearSyncProtocol.MAX_CARD_TEXT_CHARS
    ): CleanedCardContent {
        val hasAudio = soundTagRegex.containsMatchIn(rawQuestion) ||
            soundTagRegex.containsMatchIn(rawAnswer)
        val hasImage = imgTagRegex.containsMatchIn(rawQuestion) ||
            imgTagRegex.containsMatchIn(rawAnswer)

        val cleanedFront = cleanSide(rawQuestion, maxChars)

        // В AnkiDroid полный HTML ответа часто содержит "<вопрос><hr id=answer><ответ>".
        // Извлекаем часть ПОСЛЕ <hr id=answer>, чтобы на маленьком экране часов не было дублей.
        val answerPortion = extractAfterAnswerHr(rawAnswer)
        var cleanedBack = cleanSide(answerPortion, maxChars)

        // Если после <hr id=answer> пусто (например, карточка Cloze, где ответ подставлен внутрь текста),
        // очищаем весь rawAnswer целиком.
        if (cleanedBack.isBlank()) {
            cleanedBack = cleanSide(rawAnswer, maxChars)
        }

        // Если ответ всё равно начинается с дословного текста вопроса — аккуратно убираем дубликат.
        if (cleanedFront.isNotBlank() &&
            cleanedBack.length > cleanedFront.length + 2 &&
            cleanedBack.startsWith(cleanedFront)
        ) {
            val trimmed = cleanedBack.removePrefix(cleanedFront).trimStart('\n', ' ', '—', '-')
            if (trimmed.isNotBlank()) {
                cleanedBack = trimmed
            }
        }

        return CleanedCardContent(
            front = cleanedFront.ifBlank { "(пустая сторона)" },
            back = cleanedBack.ifBlank { "(нет ответа)" },
            hasAudio = hasAudio,
            hasImage = hasImage
        )
    }

    internal fun extractAfterAnswerHr(rawAnswer: String): String {
        val match = hrAnswerRegex.find(rawAnswer) ?: return rawAnswer
        return rawAnswer.substring(match.range.last + 1)
    }

    fun cleanSide(rawHtml: String, maxChars: Int = WearSyncProtocol.MAX_CARD_TEXT_CHARS): String {
        if (rawHtml.isBlank()) return ""

        var text = rawHtml
        text = styleBlockRegex.replace(text, "")
        text = scriptBlockRegex.replace(text, "")
        text = commentRegex.replace(text, "")
        text = soundTagRegex.replace(text, "")
        text = imgTagRegex.replace(text, " [изображение] ")

        // Сохраняем выделение Cloze-пропусков специальными скобками для подсветки на часах
        text = clozeSpanRegex.replace(text) { m ->
            val inner = m.groupValues[1].trim()
            if (inner.startsWith("[") && inner.endsWith("]")) inner else "«$inner»"
        }

        text = brTagRegex.replace(text, "\n")
        text = liOpenRegex.replace(text, "\n• ")
        text = liCloseRegex.replace(text, "")
        text = blockCloseRegex.replace(text, "\n")
        text = anyHtmlTagRegex.replace(text, "")

        text = decodeHtmlEntities(text)

        // Нормализация пробелов построчно
        val normalizedLines = text
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .split('\n')
            .map { line -> multiSpacesRegex.replace(line, " ").trim() }
            .joinToString("\n")
            .let { multiNewlinesRegex.replace(it, "\n\n") }
            .trim()

        return if (normalizedLines.length > maxChars) {
            normalizedLines.take(maxChars - 1).trimEnd() + "…"
        } else {
            normalizedLines
        }
    }

    private fun decodeHtmlEntities(input: String): String {
        var out = input
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&mdash;", "—")
            .replace("&ndash;", "–")
            .replace("&hellip;", "…")
            .replace("&laquo;", "«")
            .replace("&raquo;", "»")
            .replace("&bull;", "•")

        out = numericDecEntityRegex.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && Character.isValidCodePoint(code)) {
                String(Character.toChars(code))
            } else {
                m.value
            }
        }
        out = numericHexEntityRegex.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull(16)
            if (code != null && Character.isValidCodePoint(code)) {
                String(Character.toChars(code))
            } else {
                m.value
            }
        }
        return out
    }
}
