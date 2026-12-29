package dev.migpbor.breu.data.books

import java.text.Normalizer

/** Far more than anyone gives a book. The rest is left out. */
internal const val MAX_TAGS = 30

/**
 * The tags in the [texts] of one book, each of which may have several with commas between them. In their order, and each
 * once, with its first spelling.
 */
internal fun tagsIn(texts: Iterable<String>): List<String> = texts.asSequence()
    .flatMap { it.splitToSequence(',') }
    .mapNotNull { it.toLine() }
    // An accent can be a part of its letter or a sign of its own, which look the same.
    .map { Normalizer.normalize(it, Normalizer.Form.NFC) }
    .distinctBy(::tagKey)
    .take(MAX_TAGS)
    .toList()

/** The same for two spellings of one tag. */
internal fun tagKey(tag: String): String = tag.lowercase()
