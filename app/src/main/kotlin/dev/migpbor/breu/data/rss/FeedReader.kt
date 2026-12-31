package dev.migpbor.breu.data.rss

import android.util.Log
import dev.migpbor.breu.data.DataResult
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.StringReader
import java.net.URI
import java.nio.charset.Charset
import java.time.Instant
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import org.xmlpull.v1.XmlPullParserFactory

internal const val MAX_FEED_BYTES = 2 * 1024 * 1024

/** Broken items count too. Feeds put the newest first. */
internal const val MAX_FEED_ITEMS = 200
internal const val MAX_TITLE_LENGTH = 300
internal const val MAX_SUMMARY_LENGTH = 500
private const val MAX_XML_DEPTH = 64

/** The XML reader takes ever longer for each attribute of one element, and a feed needs only a few. */
private const val MAX_ATTRIBUTES = 500

/** What is read of one text, HTML included. */
private const val MAX_TEXT_LENGTH = 64 * 1024

/** All of it is plain text, and the addresses are complete and start with `http://` or `https://`. */
data class FeedItem(
    val title: String,
    val link: String,
    /** Null when the feed gives no date, or one that cannot be read. */
    val date: Instant?,
    val summary: String?,
    val image: String?
)

/**
 * Reads an RSS 2.0 or Atom feed that nobody checked. [address] is where it came from, for the links that are relative.
 * Slow for a large feed, so never on the main thread.
 */
internal fun readFeed(feed: ByteArray, address: String): DataResult<List<FeedItem>> = try {
    feed.takeIf { it.size <= MAX_FEED_BYTES }
        ?.let(::decode)
        ?.takeUnless(::hasHugeElement)
        ?.let { FeedReader(xmlParser().apply { setInput(StringReader(it)) }, baseFrom(address)).read() }
        ?.let { DataResult.Ok(it) }
        ?: DataResult.Invalid
} catch (e: IOException) {
    unreadable(e)
} catch (e: XmlPullParserException) {
    unreadable(e)
} catch (e: RuntimeException) {
    // The XML reader of Android also fails this way on damaged data.
    unreadable(e)
}

private fun unreadable(e: Exception): DataResult<Nothing> {
    Log.w("Breu", "A feed is not valid", e)
    return DataResult.Invalid
}

/** Does not process DTDs, unlike `Xml.newPullParser`, so nothing outside the feed is loaded. */
private fun xmlParser(): XmlPullParser = XmlPullParserFactory.newInstance().newPullParser()

/** The XML reader finds the encoding from the first bytes and the XML declaration. */
private fun decode(feed: ByteArray): String {
    val declared = xmlParser().apply { setInput(ByteArrayInputStream(feed), null) }.inputEncoding ?: "UTF-8"
    // As in browsers: many feeds that say ISO-8859-1 have the quotes and dashes of Windows.
    val encoding = if (declared.equals("ISO-8859-1", ignoreCase = true)) "windows-1252" else declared
    // Some servers leave empty lines before the XML declaration, where XML does not allow them.
    return String(feed, Charset.forName(encoding)).removePrefix("\uFEFF").trimStart()
}

private fun hasHugeElement(xml: String): Boolean {
    var at = xml.indexOf('<')
    while (at >= 0) {
        at = when {
            xml.startsWith("<![CDATA[", at) -> xml.indexOf("]]>", at)
            xml.startsWith("<!--", at) -> xml.indexOf("-->", at)
            else -> elementEnd(xml, at) ?: return true
        }
        if (at >= 0) at = xml.indexOf('<', at)
    }
    return false
}

/** Where the element that starts at [start] is over. Null when it has too many attributes. */
private fun elementEnd(xml: String, start: Int): Int? {
    var attributes = 0
    var quote: Char? = null
    for (i in start until xml.length) {
        val char = xml[i]
        when {
            quote != null -> if (char == quote) quote = null
            char == '"' || char == '\'' -> quote = char
            char == '>' -> return i
            char == '=' && ++attributes > MAX_ATTRIBUTES -> return null
        }
    }
    return xml.length
}

private class FeedText(val base: URI?, val depth: Int) {
    val html = StringBuilder()

    fun append(text: String) {
        html.append(text, 0, minOf(text.length, MAX_TEXT_LENGTH - html.length))
    }
}

private class ItemParts {
    /** The first of each that is not empty, by the name of its element. */
    val texts = mutableMapOf<String, FeedText>()
    var link: String? = null
    val images = mutableListOf<String>()
    val thumbnails = mutableListOf<String>()

    /** Null when the item has no link, or no text at all. */
    fun toItem(): FeedItem? {
        val link = link
            ?: texts["link"]?.let { webLink(it.base, it.html.toString()) }
            // The id of an item is its address only when it is a complete one.
            ?: texts["guid"]?.let { webLink(null, it.html.toString()) }
            ?: return null
        val title = texts["title"]?.let { plainText(it.html, MAX_TITLE_LENGTH) }
        val bodies = BODIES.mapNotNull { texts[it] }
        val summary = bodies.firstNotNullOfOrNull { plainText(it.html, MAX_SUMMARY_LENGTH) }
        return FeedItem(
            title = title ?: summary ?: return null,
            link = link,
            date = DATES.firstNotNullOfOrNull { name -> texts[name]?.let { feedDate(it.html.toString()) } },
            summary = summary.takeIf { title != null },
            image = images.firstOrNull() ?: thumbnails.firstOrNull() ?: bodies.firstNotNullOfOrNull { body ->
                imagesIn(body.html).firstNotNullOfOrNull { webLink(body.base, it) }
            }
        )
    }
}

/** The short text comes first, and the whole article is only for when there is no other. */
private val BODIES = listOf("description", "summary", "content:encoded", "content")
private val DATES = listOf("pubDate", "published", "dc:date", "updated")
private val TEXTS = BODIES + DATES + listOf("title", "link", "guid")

private class FeedReader(private val parser: XmlPullParser, address: URI?) {
    /** The address that relative links start from, for each open element: `xml:base` can change it. */
    private val bases = mutableListOf(address)
    private val items = mutableListOf<FeedItem>()

    /** Reading one takes a while, and a feed can have thousands. */
    private val entities = mutableMapOf<String, String>()

    /** Before the names of the feed itself, when it gives them one, as in `atom:entry`. */
    private var prefix = ""
    private var itemName = ""
    private var itemDepth = 0
    private var item: ItemParts? = null
    private var text: FeedText? = null

    /** Null when it is not a feed, ends too soon or passes a limit. */
    fun read(): List<FeedItem>? {
        var seen = 0
        while (true) {
            when (parser.nextToken()) {
                // Android's reader does not complain when the file ends too soon.
                XmlPullParser.END_DOCUMENT -> return null

                // No feed needs entities of its own.
                XmlPullParser.DOCDECL -> if ("<!ENTITY" in parser.text.orEmpty()) return null

                XmlPullParser.START_TAG -> if (!start()) return null

                XmlPullParser.TEXT, XmlPullParser.CDSECT -> text?.append(parser.text)

                XmlPullParser.ENTITY_REF -> (text ?: FeedText(null, 0)).append(entity() ?: return null)

                XmlPullParser.END_TAG -> {
                    if (parser.depth == itemDepth && item != null) {
                        item?.toItem()?.let { items += it }
                        item = null
                        seen++
                    }
                    if (parser.depth == 1 || seen == MAX_FEED_ITEMS) return items
                    end()
                }
            }
        }
    }

    /**
     * XML knows five names, but feeds also use the ones of HTML, such as `&nbsp;`. Null when it is not one of them.
     * With a DTD, Android's reader gives an unknown name as an empty text.
     */
    private fun entity(): String? = parser.text?.ifEmpty { null } ?: "&${parser.name};".let { name ->
        entities.getOrPut(name) { decodeEntities(name) }.takeIf { it != name }
    }

    private fun start(): Boolean {
        val depth = parser.depth
        if (depth > MAX_XML_DEPTH) return false
        if (depth == 1 && !startFeed()) return false
        val base = attribute("xml:base")?.let { webLink(bases.last(), it) }?.let(::baseFrom) ?: bases.last()
        bases += base
        val name = parser.name.removePrefix(prefix)
        val item = item
        val text = text
        when {
            // XHTML inside the text. It joins the HTML, which other feeds write as text.
            text != null -> text.append(openTag())

            item == null -> if (depth == itemDepth && name == itemName) this.item = ItemParts()

            depth == itemDepth + 1 && name in TEXTS && isText(name) -> this.text = FeedText(base, depth)

            else -> item.readAttributes(name, base)
        }
        return true
    }

    private fun startFeed(): Boolean {
        val name = parser.name.substringAfter(':')
        prefix = parser.name.removeSuffix(name)
        when (name) {
            "rss" -> {
                itemName = "item"
                itemDepth = 3
            }

            "feed" -> {
                itemName = "entry"
                itemDepth = 2
            }

            else -> return false
        }
        return true
    }

    private fun isText(name: String): Boolean = when (name) {
        // The link of Atom is an attribute.
        "link" -> attribute("href") == null

        "guid" -> attribute("isPermaLink") != "false"

        // Atom can have a whole file here, such as an image, as text.
        "content" -> attribute("type").let { it == null || '/' !in it || it.startsWith("text/") }

        else -> true
    }

    private fun ItemParts.readAttributes(name: String, base: URI?) {
        when (name) {
            "link" -> when (attribute("rel") ?: "alternate") {
                "alternate" -> link = link ?: webLink(base, attribute("href"))
                "enclosure" -> if (isImage("href")) addTo(images, base, "href")
            }

            "enclosure", "media:content" -> if (isImage("url")) addTo(images, base, "url")

            "media:thumbnail" -> addTo(thumbnails, base, "url")
        }
    }

    private fun addTo(addresses: MutableList<String>, base: URI?, name: String) {
        if (addresses.isEmpty()) webLink(base, attribute(name))?.let { addresses += it }
    }

    private fun isImage(addressName: String): Boolean {
        val type = attribute("type")
        val medium = attribute("medium")
        return when {
            type != null -> type.startsWith("image/", ignoreCase = true)
            medium != null -> medium == "image"
            else -> IMAGE_FILE.containsMatchIn(attribute(addressName).orEmpty())
        }
    }

    private fun openTag(): String {
        val source = attribute("src")?.takeIf { '"' !in it }?.let { " src=\"${it.replace("&", "&amp;")}\"" }.orEmpty()
        val size = listOf("width", "height").joinToString("") { name ->
            attribute(name)?.toIntOrNull()?.let { " $name=\"$it\"" }.orEmpty()
        }
        return "<${parser.name.substringAfter(':')}$source$size>"
    }

    private fun end() {
        bases.removeAt(bases.lastIndex)
        val text = text ?: return
        if (parser.depth > text.depth) {
            text.append("</${parser.name.substringAfter(':')}>")
        } else {
            if (text.html.isNotBlank()) item?.texts?.putIfAbsent(parser.name.removePrefix(prefix), text)
            this.text = null
        }
    }

    private fun attribute(name: String): String? = parser.getAttributeValue(null, name)
}

private val IMAGE_FILE = Regex("""\.(jpe?g|png|webp|gif|avif)([?#]|$)""", RegexOption.IGNORE_CASE)
