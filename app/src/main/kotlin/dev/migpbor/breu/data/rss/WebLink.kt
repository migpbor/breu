package dev.migpbor.breu.data.rss

import java.net.URI
import java.net.URISyntaxException

private const val MAX_LINK_LENGTH = 2_048
private val LINE_BREAKS = Regex("[\\t\\n\\r]")

/** What `URI` refuses and browsers accept, a `%` that starts no code included. */
private val NOT_ALLOWED = Regex("""[\x00-\x20"<>\\^`{|}\x7F-\x9F\p{Z}]|%(?![0-9A-Fa-f]{2})""")

/** The complete address of [link], which may be relative to [base]. Null when it is not one of the web. */
internal fun webLink(base: URI?, link: String?): String? {
    val clean = link?.trim()?.takeIf { it.isNotEmpty() && it.length <= MAX_LINK_LENGTH }
        ?.replace(LINE_BREAKS, "")
        ?.replace(NOT_ALLOWED) { found ->
            found.value.encodeToByteArray().joinToString("") { "%%%02X".format(it.toInt() and 0xFF) }
        }
        ?: return null
    return try {
        // `URI` drops the end of the path when the link has only a query.
        val address = if (clean.startsWith("?") && base != null) {
            URI(base.toString().substringBefore('#').substringBefore('?') + clean)
        } else {
            URI(clean).let { base?.resolve(it) ?: it }
        }
        val scheme = address.scheme?.lowercase()
        // Android does not open `HTTPS://`.
        address.toString()
            .takeIf { (scheme == "http" || scheme == "https") && !address.rawAuthority.isNullOrEmpty() }
            ?.let { scheme + it.substring(address.scheme.length) }
    } catch (_: URISyntaxException) {
        null
    }
}

/** Null when [address] is not one of the web, and then relative links have no meaning. */
internal fun baseFrom(address: String): URI? = webLink(null, address)?.let {
    val base = URI(it)
    // Without a path, `URI` would join a link to the name of the server.
    if (base.rawPath.isNullOrEmpty()) base.resolve("/") else base
}
