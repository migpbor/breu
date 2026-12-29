// The limits and the way to find the cover come from InkNest, https://github.com/2techy/inknest
// Copyright (c) 2026 2Techy, MIT License. The full text is in assets/licenses/inknest-MIT.txt.
package dev.migpbor.breu.data.books

import android.net.Uri
import android.util.Log
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipFile
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory

private const val CONTAINER = "META-INF/container.xml"
private const val MAX_XML_BYTES = 2L * 1024 * 1024
private const val MAX_XML_DEPTH = 64
private const val MAX_COVER_BYTES = 8L * 1024 * 1024
private const val MAX_TEXT_LENGTH = 500

/** The list of files at the end of a ZIP, which is loaded whole. Enough for tens of thousands of files. */
private const val MAX_ZIP_LIST_BYTES = 8L * 1024 * 1024

internal class EpubContents(
    val title: String?,
    val author: String?,
    val tags: List<String>,
    /** The image file as it is in the book, which may not be an image at all. */
    val cover: ByteArray?
)

/** Reads a file that nobody checked. Null when it is not an EPUB, is damaged, passes a limit or points outside itself. */
internal fun readEpub(file: File): EpubContents? = try {
    if (hasHugeZipList(file)) null else ZipFile(file).use { it.readContents() }
} catch (e: IOException) {
    unreadable(e)
} catch (e: XmlPullParserException) {
    unreadable(e)
} catch (e: RuntimeException) {
    // The ZIP and XML readers of Android also fail this way on damaged data.
    unreadable(e)
}

private fun unreadable(e: Exception): EpubContents? {
    Log.w("Breu", "A book is not a valid EPUB", e)
    return null
}

private fun ZipFile.readContents(): EpubContents? {
    val packagePath = readFile(CONTAINER, MAX_XML_BYTES)
        ?.let(::packagePathIn)
        ?.let { pathInArchive(from = "", it) }
        ?: return null
    val document = readFile(packagePath, MAX_XML_BYTES)?.let(::readPackage) ?: return null
    val coverPath = document.coverLink?.let { pathInArchive(from = packagePath, Uri.decode(it)) ?: return null }
    return EpubContents(document.title, document.author, document.tags, coverPath?.let(::readCover))
}

/** A damaged or huge cover does not hide the title and the author. */
private fun ZipFile.readCover(path: String): ByteArray? = try {
    readFile(path, MAX_COVER_BYTES)
} catch (e: IOException) {
    Log.w("Breu", "The cover of a book is damaged", e)
    null
}

/** Null when there is no such file or it has more than [limit] bytes, whatever size the archive claims. */
private fun ZipFile.readFile(path: String, limit: Long): ByteArray? {
    val entry = getEntry(path) ?: return null
    if (entry.size > limit) return null
    val bytes = ByteArrayOutputStream()
    return if (getInputStream(entry).use { it.copyUpTo(limit, bytes) }) bytes.toByteArray() else null
}

/** Copies everything to [output]. Stops and returns false when there are more than [limit] bytes. */
internal fun InputStream.copyUpTo(limit: Long, output: OutputStream): Boolean {
    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
    var total = 0L
    while (true) {
        val count = read(buffer)
        if (count < 0) return true
        total += count
        if (total > limit) return false
        output.write(buffer, 0, count)
    }
}

/**
 * Whether the archive claims a list of files larger than the limit, which could use up the memory when it is opened.
 * Checks every record that could be the one at the end, because a file can hold more than one.
 */
private fun hasHugeZipList(file: File): Boolean {
    val tail = RandomAccessFile(file, "r").use {
        val bytes = ByteArray(minOf(it.length(), ZIP_END_BYTES + ZIP_COMMENT_BYTES).toInt())
        it.seek(it.length() - bytes.size)
        it.readFully(bytes)
        ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
    }
    return (0..tail.capacity() - ZIP_END_BYTES.toInt()).any {
        tail.getInt(it) == ZIP_END_MARK && tail.getInt(it + ZIP_LIST_SIZE_AT).toUInt().toLong() > MAX_ZIP_LIST_BYTES
    }
}

private const val ZIP_END_MARK = 0x06054b50
private const val ZIP_END_BYTES = 22L
private const val ZIP_COMMENT_BYTES = 65_535L
private const val ZIP_LIST_SIZE_AT = 12

private val SCHEME = Regex("[A-Za-z][A-Za-z0-9+.-]*:")

/** The path that [link], written in the file [from], has in the archive. Null when it leaves the archive. */
private fun pathInArchive(from: String, link: String): String? {
    if (link.startsWith("/") || '\\' in link || SCHEME.matchesAt(link, 0)) return null
    val folders = from.split('/').dropLast(1).toMutableList()
    link.split('/').forEach {
        when (it) {
            "", "." -> Unit
            ".." -> folders.removeLastOrNull() ?: return null
            else -> folders += it
        }
    }
    return folders.joinToString("/")
}

/**
 * Does not process DTDs, unlike `Xml.newPullParser`: nothing outside the file is loaded, and an entity that the file
 * defines is an error where it is used.
 */
private fun xmlParser(xml: ByteArray): XmlPullParser =
    XmlPullParserFactory.newInstance().newPullParser().apply { setInput(ByteArrayInputStream(xml), null) }

/** Without the prefix, which some books use without declaring it. */
private val XmlPullParser.localName: String
    get() = name.substringAfter(':')

private fun XmlPullParser.attribute(name: String): String? = getAttributeValue(null, name)

private fun packagePathIn(container: ByteArray): String? {
    val parser = xmlParser(container)
    while (true) {
        when (parser.next()) {
            XmlPullParser.END_DOCUMENT -> return null

            XmlPullParser.START_TAG -> {
                if (parser.depth > MAX_XML_DEPTH) return null
                if (parser.localName == "rootfile") return parser.attribute("full-path")
            }
        }
    }
}

private class PackageDocument(
    val title: String?,
    val author: String?,
    val tags: List<String>,
    /** Relative to the package document, and URL-encoded. */
    val coverLink: String?
)

private fun readPackage(xml: ByteArray): PackageDocument? {
    val parser = xmlParser(xml)
    var section = ""
    var text = StringBuilder()
    var title: String? = null
    var author: String? = null
    val subjects = mutableListOf<String>()
    var epub2CoverId: String? = null
    var epub3Cover: String? = null
    val links = mutableMapOf<String, String>()
    while (true) {
        when (parser.next()) {
            // Android's reader does not complain when the file ends too soon.
            XmlPullParser.END_DOCUMENT -> return null

            XmlPullParser.START_TAG -> {
                val name = parser.localName
                if (parser.depth > MAX_XML_DEPTH || (parser.depth == 1 && name != "package")) return null
                if (parser.depth == 2) section = name
                when {
                    section == "metadata" && name in TEXTS -> text = StringBuilder()

                    section == "metadata" && name == "meta" && parser.attribute("name") == "cover" ->
                        epub2CoverId = epub2CoverId ?: parser.attribute("content")

                    section == "manifest" && name == "item" -> {
                        val link = parser.attribute("href").orEmpty()
                        if (link.isNotBlank()) {
                            parser.attribute("id")?.let { links[it] = link }
                            val properties = parser.attribute("properties").orEmpty().split(' ')
                            if ("cover-image" in properties) epub3Cover = epub3Cover ?: link
                        }
                    }
                }
            }

            XmlPullParser.TEXT -> text.append(parser.text)

            XmlPullParser.END_TAG -> if (parser.depth == 1) {
                return PackageDocument(title, author, tagsIn(subjects), epub3Cover ?: links[epub2CoverId])
            } else if (section == "metadata") {
                when (parser.localName) {
                    "title" -> title = title ?: text.toLine()
                    "creator" -> author = author ?: text.toLine()
                    "subject" -> subjects += text.toString()
                }
            }
        }
    }
}

/** What is read of the metadata. */
private val TEXTS = setOf("title", "creator", "subject")

private val SPACES = Regex("\\s+")

/** Null when there is nothing in it. */
internal fun CharSequence.toLine(): String? =
    replace(SPACES, " ").trim().take(MAX_TEXT_LENGTH).takeIf { it.isNotEmpty() }
