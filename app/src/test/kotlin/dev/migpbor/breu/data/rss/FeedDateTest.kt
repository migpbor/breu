package dev.migpbor.breu.data.rss

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FeedDateTest {
    @Test
    fun theFormatsOfFeedsAreRead() = mapOf(
        "Tue, 03 Jun 2025 09:39:21 GMT" to "2025-06-03T09:39:21Z",
        "Tue, 03 Jun 2025 09:39:21 +0200" to "2025-06-03T07:39:21Z",
        "Tue, 3 Jun 2025 09:39 EST" to "2025-06-03T14:39:00Z",
        "Mon, 03 June 2025 09:39:21 PDT" to "2025-06-03T16:39:21Z",
        "ter, 03 Jun 2025 09:39:21 -0330" to "2025-06-03T13:09:21Z",
        "3 Jun 25 9:39:21 Z" to "2025-06-03T09:39:21Z",
        "03 Jun 1999" to "1999-06-03T00:00:00Z",
        "03 Jun 99 00:00:00 XYZ" to "1999-06-03T00:00:00Z",
        "Sat, 31 Dec 2016 23:59:60 GMT" to "2016-12-31T23:59:59Z",
        "\n 2025-06-03T09:39:21Z " to "2025-06-03T09:39:21Z",
        "2025-06-03T09:39:21.123456+05:30" to "2025-06-03T04:09:21Z",
        "2025-06-03t09:39:21-0300" to "2025-06-03T12:39:21Z",
        "2025-06-03 09:39" to "2025-06-03T09:39:00Z",
        "2025-06-03" to "2025-06-03T00:00:00Z"
    ).forEach { (text, date) -> assertEquals(text, Instant.parse(date), feedDate(text)) }

    @Test
    fun whatIsNoDateGivesNone() = listOf(
        "",
        "yesterday",
        "31 Feb 2025 10:00:00 GMT",
        "03 Xyz 2025 10:00:00 GMT",
        "2025-13-01T00:00:00Z",
        "2025-06-03T25:00:00Z",
        "2025-06-03T10:00:00+99:00",
        "1748943561"
    ).forEach { assertNull(it, feedDate(it)) }
}
