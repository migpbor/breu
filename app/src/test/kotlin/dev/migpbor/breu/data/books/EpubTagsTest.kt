package dev.migpbor.breu.data.books

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class EpubTagsTest {
    @get:Rule
    val temporary = TemporaryFolder()

    private fun tagsOf(opf: ByteArray): List<String> {
        val file = File(temporary.root, "book.epub").apply { writeBytes(epub(opf)) }
        return checkNotNull(readEpub(file)).tags
    }

    private fun forEachVersion(check: (version: Int) -> Unit) = listOf(2, 3).forEach(check)

    @Test
    fun aBookCanHaveOneTagOrNone() = forEachVersion {
        assertEquals(listOf("Clássicos"), tagsOf(epubResource("epub${it}_one_tag.opf")))
        assertEquals(emptyList<String>(), tagsOf(epubResource("epub$it.opf")))
    }

    /** With several in one element, spaces, empty ones, and the same one in another case or with a separate accent. */
    @Test
    fun severalTagsKeepTheirOrderAndTheirFirstSpelling() = forEachVersion {
        assertEquals(
            listOf("Clássicos", "Romance indianista", "Ficção & história", "Século XIX"),
            tagsOf(epubResource("epub${it}_tags.opf"))
        )
    }

    @Test
    fun whatPassesTheLimitsIsLeftOut() = forEachVersion { version ->
        val one = "<dc:subject>Clássicos</dc:subject>"
        val text = epubResource("epub${version}_one_tag.opf").decodeToString()
        fun with(subjects: String) = tagsOf(text.replace(one, subjects).encodeToByteArray())
        val names = List(MAX_TAGS + 5) { "Tag $it" }
        val kept = names.take(MAX_TAGS)
        assertEquals("In elements", kept, with(names.joinToString("") { "<dc:subject>$it</dc:subject>" }))
        assertEquals("With commas", kept, with("<dc:subject>${names.joinToString()}</dc:subject>"))
        assertEquals(
            "Repeated ones do not count",
            kept,
            with("<dc:subject>${"Tag 0,".repeat(90)}${names.joinToString()}</dc:subject>")
        )
        assertEquals("A long one is cut", 500, with("<dc:subject>${"a".repeat(9_000)}</dc:subject>").single().length)
    }
}
