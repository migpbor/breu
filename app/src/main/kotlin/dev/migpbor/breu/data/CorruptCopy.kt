package dev.migpbor.breu.data

import java.io.File
import java.io.IOException

/** Added to the file name for the first copy. Later copies also get a number. */
private const val CORRUPT_SUFFIX = ".corrupt"

/**
 * Saves [content], which was read from this file and is not valid, next to it. Never overwrites an earlier copy: the
 * next ones are numbered from 2. If the copy fails, its [IOException] must stop whatever would replace this file, so
 * the only copy is never lost.
 */
internal fun File.keepCorruptCopy(content: ByteArray) {
    val copies = generateSequence(1) { it + 1 }.map { File(path + CORRUPT_SUFFIX + if (it == 1) "" else ".$it") }
    // The same bytes are there already when this file was read before and not replaced.
    val copy = copies.first { !it.isFile || it.readBytes().contentEquals(content) }
    if (copy.isFile) return
    var complete = false
    try {
        copy.writeBytes(content)
        complete = true
    } finally {
        if (!complete && copy.isFile) copy.delete()
    }
}
