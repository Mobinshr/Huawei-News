package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class NewsTimestampParserTest {
    @Test
    fun parsesTelegramIsoTimestampWithoutLosingSeconds() {
        assertEquals(
            Instant.parse("2026-12-24T05:41:37Z"),
            NewsTimestampParser.parse("2026-12-24T05:41:37Z")
        )
    }

    @Test
    fun parsesTimestampWithExplicitOffset() {
        assertEquals(
            Instant.parse("2026-12-24T05:41:37Z"),
            NewsTimestampParser.parse("2026-12-24T08:41:37+03:00")
        )
    }

    @Test
    fun parsesUnixTimestampInSecondsAndMilliseconds() {
        val expected = Instant.parse("2026-12-24T05:41:37Z")
        assertEquals(expected, NewsTimestampParser.parse(expected.epochSecond.toString()))
        assertEquals(expected, NewsTimestampParser.parse(expected.toEpochMilli().toString()))
    }

    @Test
    fun parsesRfc1123AndDateOnlyFallbacks() {
        assertEquals(
            Instant.parse("2026-12-24T05:41:37Z"),
            NewsTimestampParser.parse("Thu, 24 Dec 2026 05:41:37 GMT")
        )
        assertEquals(
            Instant.parse("2026-12-24T00:00:00Z"),
            NewsTimestampParser.parse("2026-12-24")
        )
    }

    @Test
    fun convertsGregorianDateToJalali() {
        assertEquals(JalaliDate(1405, 10, 3), JalaliCalendar.fromGregorian(2026, 12, 24))
        assertEquals(JalaliDate(1405, 1, 1), JalaliCalendar.fromGregorian(2026, 3, 21))
        assertEquals(JalaliDate(1403, 12, 30), JalaliCalendar.fromGregorian(2025, 3, 20))
    }

    @Test
    fun invalidOrMissingTimestampIsNotInvented() {
        assertNull(NewsTimestampParser.parse(""))
        assertNull(NewsTimestampParser.parse("not-a-date"))
    }
}
