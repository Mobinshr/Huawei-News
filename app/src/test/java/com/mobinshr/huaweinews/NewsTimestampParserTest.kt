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
