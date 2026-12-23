package com.mobinshr.huaweinews

import java.time.Instant

object NewsOrdering {
    /**
     * Sorts valid Telegram timestamps and keeps items with missing/invalid dates at the end.
     */
    fun sort(items: List<NewsItem>, newestFirst: Boolean): List<NewsItem> {
        val parsed = items.map { item ->
            item to runCatching { Instant.parse(item.publishedAt).toEpochMilli() }.getOrNull()
        }
        val dated = parsed.filter { it.second != null }
        val sorted = if (newestFirst) {
            dated.sortedByDescending { it.second }
        } else {
            dated.sortedBy { it.second }
        }
        val undated = parsed.filter { it.second == null }
        return (sorted + undated).map { it.first }
    }
}
