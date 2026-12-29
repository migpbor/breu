package dev.migpbor.breu.data.library

import android.graphics.Bitmap
import dev.migpbor.breu.data.books.epub
import dev.migpbor.breu.data.books.image
import dev.migpbor.breu.data.folders.FakePhone
import dev.migpbor.breu.data.folders.STORAGE
import java.io.File

/** A book that never existed on a phone, with what KOReader would have saved about it. */
class MadeUpBook(
    val title: String,
    val author: String = "Machado de Assis",
    /** What the file beside the book says, or null when there is none. */
    val progress: String? = null,
    /** Null for a book without a cover. */
    val color: Int? = 0xFF1F5C99.toInt(),
    val folder: String = "Books",
    /** In the book itself, each in an element of its own. */
    val tags: List<String> = emptyList(),
    /** What the user wrote in KOReader, or null when it was nothing. */
    val editedTags: String? = null
) {
    val path = "$folder/$title.epub"
    val progressPath = "$folder/$title.sdr/metadata.epub.lua"
    val editedPath = "$folder/$title.sdr/custom_metadata.lua"
}

/** As KOReader writes it. */
fun progress(fraction: Double, status: String = "reading") =
    """return { ["percent_finished"] = $fraction, ["summary"] = { ["status"] = "$status" } }"""

/** As KOReader writes it. The tags are lines. */
fun edited(tags: String) = """return { ["custom_props"] = { ["keywords"] = "${tags.replace("\n", "\\\n")}" } }"""

fun FakePhone.add(book: MadeUpBook) {
    val cover = book.color?.let { image(it, 200, 300, Bitmap.CompressFormat.PNG) }
    val meta = if (cover == null) "" else """<meta name="cover" content="c"/>"""
    val item = if (cover == null) "" else """<item id="c" href="cover.png" media-type="image/png"/>"""
    val subjects = book.tags.joinToString("") { "<dc:subject>$it</dc:subject>" }
    val opf = """<package xmlns="http://www.idpf.org/2007/opf" version="2.0"><metadata
        xmlns:dc="http://purl.org/dc/elements/1.1/"><dc:title>${book.title}</dc:title><dc:creator>${book.author}
        </dc:creator>$subjects$meta</metadata><manifest>$item</manifest><spine/></package>"""
    val files = if (cover == null) emptyArray() else arrayOf("OEBPS/cover.png" to cover)
    write(book.path, epub(opf.encodeToByteArray(), *files))
    book.progress?.let { write(book.progressPath, it.encodeToByteArray()) }
    book.editedTags?.let { write(book.editedPath, edited(it).encodeToByteArray()) }
}

fun FakePhone.write(path: String, content: ByteArray) = File(root, path).run {
    parentFile?.mkdirs()
    // A later write never has the date of the one before.
    val date = maxOf(lastModified(), 1_700_000_000_000) + 1_000
    writeBytes(content)
    check(setLastModified(date))
}

/** The history of KOReader, the last opened first, and its settings. */
fun FakePhone.opened(vararg books: MadeUpBook, metadataFolder: String = "doc") {
    val entries = books.mapIndexed { index, book ->
        """[${index + 1}] = { ["time"] = ${2_000_000_000 - index}, ["file"] = "$STORAGE/${book.path}" },"""
    }
    write("koreader/history.lua", entries.joinToString("\n", "return {\n", "\n}\n").encodeToByteArray())
    val last = books.firstOrNull()?.let { """["lastfile"] = "$STORAGE/${it.path}",""" }.orEmpty()
    write(
        "koreader/settings.reader.lua",
        """return { $last ["document_metadata_folder"] = "$metadataFolder" }""".encodeToByteArray()
    )
}

/** Every file and folder in the phone, with its date and content. */
fun FakePhone.everything(): Map<String, String> = root.walk().associate {
    val content = if (it.isFile) it.readBytes().contentHashCode() else 0
    it.toRelativeString(root) to "${it.lastModified()} $content"
}
