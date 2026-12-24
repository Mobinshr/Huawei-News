package com.mobinshr.huaweinews

/**
 * Applies the configured feed-cache limit without evicting items referenced by
 * bookmarks or reading history. The configured limit remains the number of
 * ordinary feed items; protected library items are retained in addition.
 */
internal object NewsRetention {
    fun retain(
        items: List<NewsItem>,
        maximumRegularItems: Int,
        protectedIds: Set<String>
    ): List<NewsItem> {
        require(maximumRegularItems >= 0) { "maximumRegularItems must not be negative" }
        if (items.isEmpty()) return emptyList()

        val protectedCount = items.count { it.id in protectedIds }
        val regularLimit = (maximumRegularItems - protectedCount).coerceAtLeast(0)
        var regularKept = 0

        return items.filter { item ->
            if (item.id in protectedIds) {
                true
            } else if (regularKept < regularLimit) {
                regularKept++
                true
            } else {
                false
            }
        }
    }
}
