package com.mobinshr.huaweinews

/**
 * Pure policies shared by settings UI and app behavior.
 * Keeping these rules outside Android classes makes them straightforward to test.
 */
object SettingsPolicy {
    val SYNC_INTERVALS = listOf(3, 6, 12, 24)
    val SAVED_NEWS_LIMITS = listOf(50, 100, 200)
    val NEWS_LIST_LIMITS = listOf(10, 20, 30, 50)
    val ARTICLE_FONT_SIZES = listOf(14, 16, 18, 20)

    fun visibleNews(items: List<NewsItem>, newestFirst: Boolean, limit: Int): List<NewsItem> {
        return NewsOrdering.sort(items, newestFirst).take(limit.coerceIn(1, 50))
    }

    fun shouldLoadImages(showImages: Boolean, wifiOnly: Boolean, unmeteredNetwork: Boolean): Boolean {
        return showImages && (!wifiOnly || unmeteredNetwork)
    }
}
