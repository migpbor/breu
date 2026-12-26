package dev.migpbor.breu.data.koreader

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract

fun delete(resolver: ContentResolver, book: Uri) = DocumentsContract.deleteDocument(resolver, book)
