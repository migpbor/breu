package dev.migpbor.breu.data.rss

import android.text.Html

private const val MAX_IMAGES = 10

/** What is inside them is never text for the reader. */
private val HIDDEN = setOf("script", "style", "iframe", "template")

/** They can be in the middle of a word. Any other tag separates words. */
private val INLINE =
    setOf("a", "abbr", "b", "code", "em", "font", "i", "mark", "s", "small", "span", "strong", "sub", "sup", "u", "wbr")
private val SPACES = Regex("""[\s\p{Z}\p{Cc}]+""")

/** It looks at each run of `<` only once: a hostile text can have thousands together. */
private val TAG_STARTS = Regex("(?<!<)<++(?=[A-Za-z/!?])")
private val SOURCE = attributeOf("src")
private val SIZES = listOf(attributeOf("width"), attributeOf("height"))

private fun attributeOf(name: String) =
    Regex("""[\s"'/]$name\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""", RegexOption.IGNORE_CASE)

private fun Regex.valueIn(tag: String): String? = find(tag)?.groupValues?.drop(1)?.firstOrNull { it.isNotEmpty() }

/**
 * One line without HTML, of at most [limit] characters. Null when nothing is left.
 *
 * Many feeds write their HTML as text twice, so what looks like a tag after a reading goes too. A `<` that could start a
 * tag never stays.
 */
internal fun plainText(html: CharSequence, limit: Int): String? {
    val once = decodeEntities(withoutTags(html.toString()))
    val text = withoutTags(decodeEntities(withoutTags(once))).replace(TAG_STARTS, "").replace(SPACES, " ").trim()
    val end = if (text.length > limit && text[limit - 1].isHighSurrogate()) limit - 1 else limit
    return text.take(end).trimEnd().takeIf { it.isNotEmpty() }
}

/** The addresses of the first images, as they are in the text. The ones of one pixel only count visits. */
internal fun imagesIn(html: CharSequence): List<String> {
    val images = mutableListOf<String>()
    withoutTags(html.toString()) { name, tag ->
        if (name == "img" && images.size < MAX_IMAGES && SIZES.none { it.valueIn(tag) in listOf("0", "1") }) {
            SOURCE.valueIn(tag)?.let { images += decodeEntities(it) }
        }
    }
    return images
}

/** Android knows all the names of HTML. No tag gets there, so this is only text to it. */
internal fun decodeEntities(text: String): String =
    if ('&' in text) Html.fromHtml(text.replace("<", "&lt;"), Html.FROM_HTML_MODE_LEGACY).toString() else text

/** Goes through [html] once, whatever is in it. A tag or a comment that does not end takes the rest with it. */
private fun withoutTags(html: String, onTag: (name: String, tag: String) -> Unit = { _, _ -> }): String {
    val text = StringBuilder()
    var at = 0
    while (at < html.length) {
        val start = html.indexOf('<', at)
        if (start < 0) break
        text.append(html, at, start)
        val next = html.getOrNull(start + 1)
        if (next == null || !(next in 'a'..'z' || next in 'A'..'Z' || next in "/!?")) {
            text.append('<')
            at = start + 1
            continue
        }
        if (html.startsWith("<!--", start)) {
            at = html.indexOrEnd("-->", start + 2) + 3
            continue
        }
        at = tagEnd(html, start)
        val tag = html.substring(start, at)
        val name = tag.trimStart('<', '/').takeWhile { it.isLetterOrDigit() }.lowercase()
        if (name !in INLINE) text.append(' ')
        if (next != '/') {
            if (tag.endsWith('>')) onTag(name, tag)
            if (name in HIDDEN) at = html.indexOrEnd("</$name", at)
        }
    }
    return if (at < html.length) text.append(html, at, html.length).toString() else text.toString()
}

private fun String.indexOrEnd(part: String, from: Int): Int =
    indexOf(part, from, ignoreCase = true).let { if (it < 0) length else it }

/** Where the tag that starts at [start] is over. A `>` between the quotes of a value does not end it. */
private fun tagEnd(html: String, start: Int): Int {
    var quote: Char? = null
    var last = '<'
    for (i in start + 1 until html.length) {
        val char = html[i]
        when {
            quote != null -> if (char == quote) quote = null
            char == '>' -> return i + 1
            last == '=' && (char == '"' || char == '\'') -> quote = char
        }
        if (!char.isWhitespace()) last = char
    }
    return html.length
}
