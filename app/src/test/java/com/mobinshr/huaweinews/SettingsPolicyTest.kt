package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPolicyTest {
    private fun item(id: String, date: String) = NewsItem(
        id = id,
        text = "News $id",
        postUrl = "https://t.me/HuaweiCentral/$id",
        publishedAt = date
    )

    @Test
    fun visibleNewsUsesConfiguredLimitAndOrder() {
        val items = listOf(
            item("old", "2026-12-20T10:00:00Z"),
            item("new", "2026-12-22T10:00:00Z"),
            item("middle", "2026-12-21T10:00:00Z")
        )

        assertEquals(
            listOf("new", "middle"),
            SettingsPolicy.visibleNews(items, newestFirst = true, limit = 2).map { it.id }
        )
        assertEquals(
            listOf("old", "middle"),
            SettingsPolicy.visibleNews(items, newestFirst = false, limit = 2).map { it.id }
        )
    }

    @Test
    fun visibleNewsClampsInvalidLimitToAtLeastOne() {
        val items = listOf(
            item("first", "2026-12-20T10:00:00Z"),
            item("second", "2026-12-21T10:00:00Z")
        )

        assertEquals(1, SettingsPolicy.visibleNews(items, true, 0).size)
    }

    @Test
    fun imagePolicyHonorsVisibilityAndWifiPreference() {
        assertTrue(SettingsPolicy.shouldLoadImages(true, false, false))
        assertTrue(SettingsPolicy.shouldLoadImages(true, true, true))
        assertFalse(SettingsPolicy.shouldLoadImages(true, true, false))
        assertFalse(SettingsPolicy.shouldLoadImages(false, false, true))
    }

    @Test
    fun settingsOfferSupportedSyncAndDisplayChoices() {
        assertEquals(listOf(3, 6, 12, 24), SettingsPolicy.SYNC_INTERVALS)
        assertEquals(listOf(10, 20, 30, 50), SettingsPolicy.NEWS_LIST_LIMITS)
    }
}
