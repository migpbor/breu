package dev.migpbor.breu.modules.clock

import android.content.Context
import android.net.Uri

fun load(context: Context, uri: Uri) = context.contentResolver.openInputStream(uri)
