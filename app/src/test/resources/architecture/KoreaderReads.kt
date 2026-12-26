package dev.migpbor.breu.data.koreader

import android.content.ContentResolver
import android.net.Uri
import java.io.ByteArrayOutputStream

data class Book(val title: String, val deleted: Boolean)

/** It may not write, rename or delete. */
fun open(resolver: ContentResolver, book: Uri) = resolver.openFileDescriptor(book, "r")

fun read(resolver: ContentResolver, book: Uri): ByteArray? = resolver.openInputStream(book)?.use { input ->
    ByteArrayOutputStream().apply { write(input.read()) }.toByteArray()
}

fun rename(book: Book) = book.copy(title = "Other")
