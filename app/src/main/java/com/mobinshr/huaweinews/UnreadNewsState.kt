package com.mobinshr.huaweinews

/** Pure policy for the small set of article IDs that have already been read. */
object UnreadNewsState {
    const val MAX_TRACKED_IDS = 1_000

    /**
     * On the first run, cached articles are the user's pre-existing feed and should not
     * all appear new after an app update. Later syncs must not add unseen IDs to this baseline.
     */
    fun seedReadIds(
        currentReadIds: Collection<String>,
        cachedNewsIds: Collection<String>,
        initialized: Boolean
    ): List<String> {
        val source = if (initialized) currentReadIds else currentReadIds + cachedNewsIds
        return normalize(source)
    }

    /** Mark one post as read while keeping the most recently read IDs. */
    fun markRead(currentReadIds: Collection<String>, newsId: String): List<String> {
        if (newsId.isBlank()) return normalize(currentReadIds)
        return normalize(currentReadIds.filterNot { it == newsId } + newsId)
    }

    fun isUnread(newsId: String, readIds: Collection<String>): Boolean =
        newsId.isNotBlank() && newsId !in readIds

    private fun normalize(ids: Collection<String>): List<String> =
        ids.asSequence()
            .filter { it.isNotBlank() && it.length <= 256 }
            .distinct()
            .toList()
            .takeLast(MAX_TRACKED_IDS)
}
