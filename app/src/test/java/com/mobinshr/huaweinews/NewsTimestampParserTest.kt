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
    fun invalidOrMissingTimestampIsNotInvented() {
        assertNull(NewsTimestampParser.parse(""))
        assertNull(NewsTimestampParser.parse("not-a-date"))
    }
}
