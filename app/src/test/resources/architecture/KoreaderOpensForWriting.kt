package dev.migpbor.breu.data.koreader

import android.content.ContentResolver
import android.net.Uri

fun open(resolver: ContentResolver, book: Uri) = resolver.openFileDescriptor(book, "rw")
