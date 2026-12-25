package com.dadplayer.ui

import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Test

class TimesTest {
    @Test fun clockTimes() {
        assertEquals("0:00", time(-5))
        assertEquals("3:07", time(187_000))
        assertEquals("1:02:03", time(3_723_000))
    }

    @Test fun lengthsToTheNearestMinute() {
        assertEquals(Length(0, 1), lengthOf(5_000))
        assertEquals(Length(0, 45), lengthOf(45 * 60_000L + 20_000))
        assertEquals(Length(1, 0), lengthOf(3_590_000))
        assertEquals(Length(1, 5), lengthOf(3_900_000))
    }

    @Test fun relativeAndAbsoluteDays() {
        val today = LocalDate.of(2026, 12, 23)
        fun day(date: LocalDate) = dayOf(date.atTime(9, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), today, ZoneOffset.UTC)
        assertEquals(Day.Unknown, dayOf(0, today, ZoneOffset.UTC))
        assertEquals(Day.Today, day(today))
        assertEquals(Day.Today, day(today.plusDays(1)))
        assertEquals(Day.Yesterday, day(today.minusDays(1)))
        assertEquals(Day.DaysAgo(6), day(today.minusDays(6)))
        assertEquals(Day.On(LocalDate.of(2026, 12, 16), isThisYear = true), day(today.minusDays(7)))
        assertEquals(Day.On(LocalDate.of(2025, 12, 23), isThisYear = false), day(today.minusYears(1)))
    }
}
