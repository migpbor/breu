package dev.migpbor.breu.data.rss

import androidx.test.ext.junit.runners.AndroidJUnit4
import dev.migpbor.breu.data.DataResult
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FeedReaderTest {
    private fun resource(name: String): ByteArray =
        checkNotNull(javaClass.getResourceAsStream("/rss/$name")).use { it.readBytes() }

    private fun read(feed: ByteArray, address: String = "https://gazeta.example/rss/feed.xml") = readFeed(feed, address)

    private fun itemsOf(result: DataResult<List<FeedItem>>): List<FeedItem> = (result as DataResult.Ok).value

    private fun itemsIn(name: String) = itemsOf(read(resource(name)))

    private fun rss(items: String) = "<rss version=\"2.0\"><channel>$items</channel></rss>"

    private fun itemsOfRss(items: String) = itemsOf(read(rss(items).encodeToByteArray()))

    private fun assertInvalid(name: String, feed: ByteArray) = assertEquals(name, DataResult.Invalid, read(feed))

    /** The broken items between them are left out. */
    @Test
    fun rssIsRead() {
        assertEquals(
            listOf(
                FeedItem(
                    title = "Padaria & café abrem às seis — até no domingo",
                    link = "https://gazeta.example/padaria?de=feed&n=1",
                    date = Instant.parse("2025-06-03T12:39:21Z"),
                    summary = "O pão sai quente, com manteiga e mel. Há… fila.",
                    image = "https://gazeta.example/padaria.jpg"
                ),
                FeedItem(
                    title = "Ponte nova",
                    link = "https://gazeta.example/noticias/ponte%20nova",
                    date = Instant.parse("2025-06-02T08:00:00Z"),
                    summary = "Sem imagem.",
                    image = null
                ),
                FeedItem("Um recado sem título", "https://gazeta.example/recado", null, null, null)
            ),
            itemsIn("rss.xml")
        )
    }

    private val atomItems = listOf(
        FeedItem(
            title = "A chuva voltou",
            link = "https://blog.example/notas/chuva",
            date = Instant.parse("2025-06-04T00:15:30Z"),
            summary = "Choveu a tarde inteira.",
            image = "https://blog.example/notas/chuva.jpg"
        ),
        FeedItem(
            title = "Um passeio",
            link = "https://blog.example/ano/2025/passeio",
            date = Instant.parse("2025-06-01T12:00:00Z"),
            summary = "Subi o morro. Desci.",
            image = "https://blog.example/ano/2025/morro.png?a=1&b=2"
        )
    )

    @Test
    fun atomIsRead() = assertEquals(atomItems, itemsIn("atom.xml"))

    @Test
    fun atomCanGiveItsNamesAPrefix() {
        val feed = resource("atom.xml").decodeToString()
            .replace(Regex("<(/?)(feed|entry|title|id|updated|published|link|summary|content|source)\\b"), "<$1atom:$2")
            .replace("xmlns=\"http://www.w3.org/2005/Atom\"", "xmlns:atom=\"http://www.w3.org/2005/Atom\"")
        assertTrue("<atom:entry" in feed)
        assertEquals(atomItems, itemsOf(read(feed.encodeToByteArray())))
    }

    @Test
    fun otherEncodingsAreRead() {
        assertEquals("“Ação” e reação – três", itemsIn("iso_8859_1.xml").single().title)
        assertEquals("Ação, 日本 e 📚", itemsIn("utf_16.xml").single().title)
        assertEquals("Выдуманная новость", itemsIn("koi8_r.xml").single().title)
        val withMark = "\uFEFF\n" + resource("no_images.xml").decodeToString()
        assertEquals("Primeiro aviso", itemsOf(read(withMark.encodeToByteArray())).first().title)
    }

    @Test
    fun imagesAreFoundInEachCommonWay() = assertEquals(
        mapOf(
            "media:content with a type" to "https://fotos.example/type",
            "media:content with only an address" to "https://fotos.example/plain.JPG?w=600",
            "media:group" to "https://fotos.example/group.jpg",
            "media:thumbnail" to "https://cdn.example/thumbnail.jpg",
            "enclosure" to "https://fotos.example/enclosure.png",
            "In the description" to "https://fotos.example/rss/description.webp?a=1&b=2",
            "In the article" to "https://fotos.example/rss/article.jpg",
            "Not of the web" to null
        ),
        itemsOf(read(resource("images.xml"), "https://fotos.example/rss/feed.xml")).associate { it.title to it.image }
    )

    @Test
    fun aFeedWithoutImagesOrItemsIsOk() {
        assertEquals(listOf(null, null), itemsIn("no_images.xml").map { it.image })
        assertEquals(emptyList<FeedItem>(), itemsOfRss(""))
    }

    @Test
    fun onlyPlainTextAndWebLinksLeaveTheReader() {
        val items = itemsIn("hostile_text.xml")
        assertEquals(
            listOf(
                Triple("https://mau.example/1", "Safe title", "Safe text"),
                Triple("https://mau.example/2", "Safe title", "Safe text"),
                Triple("https://mau.example/3", "Safe title", "Safe text"),
                Triple("https://mau.example/4", "Safe", "1 < 2"),
                Triple("https://mau.example/5", "Images", null)
            ),
            items.map { Triple(it.link, it.title, it.summary) }
        )
        assertEquals(List(5) { null }, items.map { it.image })
    }

    /** Pieces of HTML in every order, so that what one reading leaves cannot make a tag with what is beside it. */
    @Test
    fun noMixOfPiecesMakesHtml() {
        val pieces =
            listOf("<", "&lt;", "&amp;lt;", "<b>", "script>", "</script", "<!--", "-->", "\"", "=", "&#60;", "a")
        val html = Regex("<[A-Za-z/!?]")
        for (first in pieces) {
            for (second in pieces) {
                for (third in pieces) {
                    for (fourth in pieces) {
                        val text = plainText("$first$second$third$fourth", 100).orEmpty()
                        assertFalse("$first$second$third$fourth gives $text", html.containsMatchIn(text))
                    }
                }
            }
        }
    }

    @Test
    fun brokenFeedsAreInvalid() {
        assertInvalid("Broken", resource("broken.xml"))
        val whole = resource("rss.xml")
        assertInvalid("Cut", whole.copyOf(whole.size / 2))
        assertInvalid("Empty", ByteArray(0))
        assertInvalid("Not XML", "Not found".encodeToByteArray())
        assertInvalid("A page", "<html><body><p>Hi</p></body></html>".encodeToByteArray())
        assertInvalid("Any bytes", ByteArray(5_000) { (it * 31).toByte() })
        assertInvalid("Unknown encoding", "<?xml version=\"1.0\" encoding=\"none\"?>${rss("")}".encodeToByteArray())
        assertInvalid("Unknown entity", rss("<item><title>&nothing;</title></item>").encodeToByteArray())
    }

    @Test
    fun entitiesAreNeverLoadedOrExpanded() {
        assertInvalid("External", resource("external_entity.xml"))
        assertInvalid("Bomb", resource("entity_bomb.xml"))
        val unused = "<!DOCTYPE rss SYSTEM \"https://mau.example/a.dtd\" [<!ENTITY a \"b\">]>${rss("")}"
        assertInvalid("With a DTD", unused.encodeToByteArray())
    }

    /** RSS 0.91 named a DTD. It is not loaded, and the feed needs nothing from it. */
    @Test
    fun aDtdWithoutEntitiesIsIgnored() {
        val item = "<item><title>Caf&eacute;</title><link>https://gazeta.example/1</link></item>"
        val feed = "<!DOCTYPE rss PUBLIC \"-//Made up//DTD\" \"https://mau.example/rss.dtd\">${rss(item)}"
        assertEquals("Café", itemsOf(read(feed.encodeToByteArray())).single().title)
    }

    /** Some of these took from seconds to minutes when a step went over the same text again and again. */
    @Test
    fun hugeAndMaliciousFeedsEndQuickly() {
        read(resource("rss.xml"))

        fun quickly(name: String, feed: String): DataResult<List<FeedItem>> {
            val bytes = feed.encodeToByteArray()
            val start = System.nanoTime()
            // Robolectric does not apply the time limit of JUnit.
            return read(bytes).also {
                val seconds = (System.nanoTime() - start) / 1_000_000_000.0
                assertTrue("$name took $seconds s", seconds < 3)
            }
        }

        fun assertRefused(name: String, feed: String) = assertEquals(name, DataResult.Invalid, quickly(name, feed))
        assertRefused("Huge", rss(" ".repeat(MAX_FEED_BYTES)))
        assertRefused("Deep", "<rss>${"<a>".repeat(600_000)}")
        assertRefused("Many attributes", "<rss${(0 until 150_000).joinToString("") { " a$it='>'" }}></rss>")

        fun item(title: String) = "<item><link>https://mau.example/1</link><title>a$title</title></item>"
        listOf("<a \"", "<a b=\"", "<!--", "<script>", "<", "&", "&lt;", "</script ", "=").forEach {
            val feed = rss(item("<![CDATA[${it.repeat(1_900_000 / it.length)}]]>"))
            assertEquals(it, 1, itemsOf(quickly(it, feed)).size)
        }
        assertEquals("Entities", 1, itemsOf(quickly("Entities", rss(item("&nbsp;".repeat(300_000))))).size)
        val many = quickly("Many items", rss(item("&amp;lt;b").repeat(25_000)))
        assertEquals("Many items", MAX_FEED_ITEMS, itemsOf(many).size)
        val long = quickly("Many long items", rss(item("&amp;lt;".repeat(1_100)).repeat(MAX_FEED_ITEMS)))
        assertEquals("Many long items", MAX_FEED_ITEMS, itemsOf(long).size)
    }

    @Test
    fun longTextsAreCutBetweenCharacters() {
        val books = "📚".repeat(1_000)
        val item = itemsOfRss(
            "<item><title>a$books</title><link>/1</link><description>$books</description></item>"
        ).single()
        assertEquals("a" + "📚".repeat((MAX_TITLE_LENGTH - 1) / 2), item.title)
        assertEquals("📚".repeat(MAX_SUMMARY_LENGTH / 2), item.summary)
    }
}
