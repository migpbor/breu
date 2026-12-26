package dev.migpbor.breu.data.koreader

import java.io.File

fun rename(book: File) = book.renameTo(File("other.epub"))
