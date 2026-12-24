package com.mobinshr.huaweinews

/**
 * Applies the regular feed-cache limit while retaining every article referenced
 * by bookmarks or reading history in addition to the configured regular items.
 */
internal object NewsRetention {
    fun retain(
        items: List<NewsItem>,
        maximumRegularItems: Int,
        protectedIds: Set<String>
    ): List<NewsItem> {
        require(maximumRegularItems >= 0) { "maximumRegularItems must not be negative" }
        if (items.isEmpty()) return emptyList()

        var regularKept = 0
        return items.filter { item ->
            if (item.id in protectedIds) {
                true
            } else if (regularKept < maximumRegularItems) {
                regularKept++
                true
            } else {
                false
            }
        }
    }
}
