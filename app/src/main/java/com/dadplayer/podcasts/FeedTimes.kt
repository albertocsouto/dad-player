package com.dadplayer.podcasts

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField
import java.util.Locale

/** Parses the dates and durations of feeds, which often ignore the standards. */
object FeedTimes {
    private const val UNKNOWN = 0L

    private val OFFSETS = mapOf(
        "GMT" to "+0000", "UT" to "+0000", "UTC" to "+0000", "Z" to "+0000", "EST" to "-0500", "EDT" to "-0400", "CST" to "-0600",
        "CDT" to "-0500",
        "MST" to "-0700", "MDT" to "-0600", "PST" to "-0800", "PDT" to "-0700", "CET" to "+0100", "CEST" to "+0200", "BST" to "+0100",
    )
    private val OFFSET_WITH_COLON = Regex("^([+-]\\d\\d):(\\d\\d)$")

    private val RFC_822 = DateTimeFormatterBuilder().parseCaseInsensitive().parseLenient()
        .appendPattern("d MMM ").appendValueReduced(ChronoField.YEAR, 2, 4, 1980).appendPattern(" H:mm[:ss]")
        .optionalStart().appendPattern(" Z").optionalEnd()
        .parseDefaulting(ChronoField.SECOND_OF_MINUTE, 0).toFormatter(Locale.US)

    /** Epoch milliseconds, or 0 if [text] can't be parsed. */
    fun date(text: String): Long {
        val written = text.trim().replace(Regex("\\s+"), " ")
        return listOf(::isoDateTime, ::isoDay, ::rfc822).firstNotNullOfOrNull { read -> runCatching { read(written) }.getOrNull() }
            ?: UNKNOWN
    }

    private fun isoDateTime(text: String) = OffsetDateTime.parse(text, DateTimeFormatter.ISO_OFFSET_DATE_TIME).toInstant().toEpochMilli()

    private fun isoDay(text: String) =
        LocalDate.parse(text.take("2026-12-22".length)).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    /** "Tue, 22 Dec 2026 12:00:00 GMT". The day of the week and the zone are optional. */
    private fun rfc822(text: String): Long {
        val words = text.substringAfter(',').trim().replace("Sept ", "Sep ").split(' ').dropWhile { !it.first().isDigit() }
        val date = RFC_822.parse((words.dropLast(1) + offset(words.last())).joinToString(" "))
        val offset = if (date.isSupported(ChronoField.OFFSET_SECONDS)) ZoneOffset.from(date) else ZoneOffset.UTC
        return LocalDateTime.from(date).toInstant(offset).toEpochMilli()
    }

    private fun offset(zone: String) = OFFSETS[zone.uppercase(Locale.ROOT)] ?: zone.replace(OFFSET_WITH_COLON, "$1$2")

    /** Milliseconds in "1:02:03", "62:03" or "3723", or 0 if [text] can't be parsed. */
    fun duration(text: String): Long {
        val parts = text.trim().split(':').map { it.trim().toDoubleOrNull() ?: return UNKNOWN }
        if (parts.size > 3) return UNKNOWN
        val seconds = parts.fold(0.0) { total, part -> total * 60 + part }
        return (seconds * 1000).toLong().coerceAtLeast(0)
    }
}
