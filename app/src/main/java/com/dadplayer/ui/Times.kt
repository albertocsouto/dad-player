package com.dadplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.dadplayer.R
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** "3:07" or "1:02:03". */
fun time(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0)
    return if (seconds >= 3600) {
        "%d:%02d:%02d".format(seconds / 3600, seconds / 60 % 60, seconds % 60)
    } else {
        "%d:%02d".format(seconds / 60, seconds % 60)
    }
}

data class Length(val hours: Int, val minutes: Int)

/** Rounds to the nearest minute, with a minimum of one. */
fun lengthOf(ms: Long): Length {
    val minutes = ((ms + 30_000) / 60_000).coerceAtLeast(1).toInt()
    return Length(minutes / 60, minutes % 60)
}

@Composable
fun lengthText(ms: Long): String {
    val (hours, minutes) = lengthOf(ms)
    return when {
        hours == 0 -> stringResource(R.string.minutes, minutes)
        minutes == 0 -> stringResource(R.string.hours, hours)
        else -> stringResource(R.string.hours_minutes, hours, minutes)
    }
}

sealed interface Day {
    data object Unknown : Day
    data object Today : Day
    data object Yesterday : Day
    data class DaysAgo(val days: Int) : Day
    data class On(val date: LocalDate, val isThisYear: Boolean) : Day
}

/** Future dates count as today, because the clocks of some servers run ahead. */
fun dayOf(ms: Long, today: LocalDate = LocalDate.now(), zone: ZoneId = ZoneId.systemDefault()): Day {
    if (ms <= 0) return Day.Unknown
    val date = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()
    return when (val days = ChronoUnit.DAYS.between(date, today)) {
        in Long.MIN_VALUE..0 -> Day.Today
        1L -> Day.Yesterday
        in 2..6 -> Day.DaysAgo(days.toInt())
        else -> Day.On(date, isThisYear = date.year == today.year)
    }
}

@Composable
fun dayText(ms: Long): String = when (val day = dayOf(ms)) {
    Day.Unknown -> ""
    Day.Today -> stringResource(R.string.today)
    Day.Yesterday -> stringResource(R.string.yesterday)
    is Day.DaysAgo -> pluralStringResource(R.plurals.days_ago, day.days, day.days)
    is Day.On -> day.date.format(DateTimeFormatter.ofPattern(if (day.isThisYear) "d MMM" else "d MMM yyyy", appLocale()))
}

@Composable
fun appLocale(): Locale = LocalConfiguration.current.locales[0]
