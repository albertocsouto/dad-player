package com.dadplayer.podcasts

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedTimesTest {
    private fun at(iso: String) = Instant.parse(iso).toEpochMilli()

    @Test fun parsesTheDatesOfFeeds() {
        val noon = at("2026-12-22T12:00:00Z")
        for (d in listOf(
            "Tue, 22 Dec 2026 12:00:00 GMT", "Tue, 22 Dec 2026 12:00:00 +0000", "22 Dec 2026 12:00:00 UT", "Tue, 22 Dec 26 12:00 GMT", "Tue 22 Dec 2026 12:00:00 GMT",
            "Tue, 22 Dec 2026 07:00:00 EST", "tue,  22 dec 2026 13:00:00 +01:00", "2026-12-22T12:00:00Z", "2026-12-22T13:00:00+01:00", "Tue, 22 Dec 2026 12:00:00",
        )) {
            assertEquals(d, noon, FeedTimes.date(d))
        }
        assertEquals(at("2026-09-02T00:00:00Z"), FeedTimes.date("Wed, 2 Sept 2026 0:00:00 GMT"))
        assertEquals(0L, FeedTimes.date("ayer"))
        assertEquals(0L, FeedTimes.date(""))
    }

    @Test fun durations() {
        assertEquals(3_723_000L, FeedTimes.duration("1:02:03"))
        assertEquals(3_723_000L, FeedTimes.duration("62:03"))
        assertEquals(3_723_000L, FeedTimes.duration(" 3723 "))
        assertEquals(0L, FeedTimes.duration("una hora"))
        assertEquals(0L, FeedTimes.duration(""))
    }
}
