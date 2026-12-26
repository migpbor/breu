package dev.migpbor.breu.data.books

import java.net.URI

/** Comments may say throw, java.net.URL or AlarmManager. */
const val ANY_IMAGE = "image/*"

// It must not throw!!
fun load(name: String): String? = runCatching { URI(name).path }.getOrNull()
