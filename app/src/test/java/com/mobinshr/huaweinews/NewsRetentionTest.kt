package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Test

class NewsRetentionTest {
    @Test
    fun keepsProtectedArticlesAndFillsRemainingRegularSlots() {
        val items = (1..8).map { item(it.toString()) }
        val retained = NewsRetention.retain(
            items = items,
            maximumRegularItems = 4,
            protectedIds = setOf("2", "7")
        )

        assertEquals(listOf("1", "2", "3", "4", "5", "7"), retained.map { it.id })
    }

    @Test
    fun keepsAllProtectedItemsEvenWhenTheyExceedRegularLimit() {
        val items = (1..8).map { item(it.toString()) }
        val retained = NewsRetention.retain(
            items = items,
            maximumRegularItems = 2,
            protectedIds = setOf("1", "2", "3", "4")
        )

        assertEquals(listOf("1", "2", "3", "4", "5", "6"), retained.map { it.id })
    }

    @Test
    fun appliesNormalLimitWhenThereAreNoProtectedItems() {
        val items = (1..5).map { item(it.toString()) }
        val retained = NewsRetention.retain(items, 3, emptySet())

        assertEquals(listOf("1", "2", "3"), retained.map { it.id })
    }

    private fun item(id: String) = NewsItem(
        id = id,
        text = "headline $id",
        postUrl = "https://t.me/HuaweiCentral/$id",
        publishedAt = ""
    )
}
