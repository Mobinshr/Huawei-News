package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Test

class NewsOrderingTest {
    @Test
    fun sortsNewestFirst() {
        val result = NewsOrdering.sort(
            listOf(
                item("older", "2026-01-01T10:00:00Z"),
                item("newer", "2026-01-03T10:00:00Z"),
                item("middle", "2026-01-02T10:00:00Z")
            ),
            newestFirst = true
        )

        assertEquals(listOf("newer", "middle", "older"), result.map { it.id })
    }

    @Test
    fun sortsOldestFirst() {
        val result = NewsOrdering.sort(
            listOf(
                item("newer", "2026-01-03T10:00:00Z"),
                item("older", "2026-01-01T10:00:00Z")
            ),
            newestFirst = false
        )

        assertEquals(listOf("older", "newer"), result.map { it.id })
    }

    @Test
    fun keepsUnknownDatesAtTheEnd() {
        val result = NewsOrdering.sort(
            listOf(
                item("unknown", ""),
                item("dated", "2026-01-01T10:00:00Z")
            ),
            newestFirst = true
        )

        assertEquals(listOf("dated", "unknown"), result.map { it.id })
    }

    private fun item(id: String, publishedAt: String) = NewsItem(
        id = id,
        text = "headline",
        postUrl = "https://t.me/HuaweiCentral/$id",
        publishedAt = publishedAt
    )
}
