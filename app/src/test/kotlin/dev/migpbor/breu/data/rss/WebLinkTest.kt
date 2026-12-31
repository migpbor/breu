package dev.migpbor.breu.data.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WebLinkTest {
    private fun fromFeed(link: String) = webLink(baseFrom("https://site.example/a/feed.xml?x=1#top"), link)

    @Test
    fun relativeLinksStartFromTheFeed() = mapOf(
        "b" to "https://site.example/a/b",
        "../b" to "https://site.example/b",
        "/b?c=d#e" to "https://site.example/b?c=d#e",
        "?c" to "https://site.example/a/feed.xml?c",
        "//other.example/b" to "https://other.example/b",
        "http://other.example" to "http://other.example",
        "HTTPS://other.example/B" to "https://other.example/B"
    ).forEach { (link, address) -> assertEquals(link, address, fromFeed(link)) }

    @Test
    fun aFeedAtTheRootOfItsServerIsABaseToo() =
        assertEquals("https://site.example/b", webLink(baseFrom("https://site.example"), "b"))

    @Test
    fun charactersThatBrowsersAcceptAreEncoded() = mapOf(
        " https://site.example/a b|c\n" to "https://site.example/a%20b%7Cc",
        "https://site.example/100%/%C3%A7" to "https://site.example/100%25/%C3%A7",
        "https://site.example/ação" to "https://site.example/ação",
        "https://my_site.example/a" to "https://my_site.example/a"
    ).forEach { (link, address) -> assertEquals(link, address, webLink(null, link)) }

    @Test
    fun whatIsNotOfTheWebIsNoLink() = listOf(
        "",
        " ",
        "javascript:alert(1)",
        "JAVA\nSCRIPT:alert(1)",
        "data:text/html,a",
        "file:///sdcard/a",
        "content://a/b",
        "intent://a#Intent;end",
        "mailto:a@site.example",
        "https:a",
        "https://",
        "https://site.example/${"a".repeat(3_000)}"
    ).forEach { assertNull(it, fromFeed(it)) }

    @Test
    fun aRelativeLinkWithoutABaseIsNoLink() {
        assertNull(webLink(null, "/a"))
        assertNull(baseFrom("file:///sdcard/feed.xml"))
    }
}
