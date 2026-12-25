package com.mobinshr.huaweinews

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ReadingEntry(
    val newsId: String,
    val viewedAt: Long
)

/** Keeps bookmarks and a bounded reading history separately from the news cache. */
class UserLibrary(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("huawei-news-library", Context.MODE_PRIVATE)

    @Synchronized
    fun favoriteIds(): List<String> = readStringArray(KEY_FAVORITES)

    @Synchronized
    fun isRead(newsId: String): Boolean =
        newsId.isBlank() || !UnreadNewsState.isUnread(newsId, readNewsIds())

    /**
     * Seed existing cached posts as already seen only once. This prevents a normal app update
     * from marking the entire old feed as new, while genuinely new incoming posts stay unread.
     */
    @Synchronized
    fun initializeReadState(cachedNewsIds: Collection<String>) {
        if (preferences.getBoolean(KEY_READ_INITIALIZED, false)) return
        val knownFromHistory = history().map { it.newsId }
        val seeded = UnreadNewsState.seedReadIds(
            currentReadIds = readNewsIds(),
            cachedNewsIds = cachedNewsIds + knownFromHistory,
            initialized = false
        )
        writeReadIds(seeded)
    }

    /** IDs whose full articles must stay in the local cache for the personal library. */
    @Synchronized
    fun protectedNewsIds(): Set<String> =
        (favoriteIds() + history().map { it.newsId }).toSet()

    @Synchronized
    fun isFavorite(newsId: String): Boolean = favoriteIds().contains(newsId)

    /** Returns the new favorite state. */
    @Synchronized
    fun toggleFavorite(newsId: String): Boolean {
        if (newsId.isBlank()) return false
        val ids = favoriteIds().toMutableList()
        val nowFavorite = if (ids.remove(newsId)) {
            false
        } else {
            ids.add(0, newsId)
            true
        }
        writeStringArray(KEY_FAVORITES, ids.distinct().take(MAX_FAVORITES))
        return nowFavorite
    }

    @Synchronized
    fun history(): List<ReadingEntry> {
        val raw = preferences.getString(KEY_HISTORY, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                runCatching {
                    val item = array.getJSONObject(index)
                    val id = item.optString("id").take(256)
                    val viewedAt = item.optLong("viewedAt", 0L)
                    if (id.isBlank() || viewedAt <= 0L) null else ReadingEntry(id, viewedAt)
                }.getOrNull()
            }.distinctBy { it.newsId }.take(MAX_HISTORY)
        }.getOrDefault(emptyList())
    }

    @Synchronized
    fun recordRead(newsId: String, viewedAt: Long = System.currentTimeMillis()) {
        if (newsId.isBlank()) return
        val entries = (listOf(ReadingEntry(newsId.take(256), viewedAt)) +
            history().filterNot { it.newsId == newsId }).take(MAX_HISTORY)
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(JSONObject().put("id", entry.newsId).put("viewedAt", entry.viewedAt))
        }
        preferences.edit().putString(KEY_HISTORY, array.toString()).apply()
        writeReadIds(UnreadNewsState.markRead(readNewsIds(), newsId))
    }

    @Synchronized
    fun clearHistory() {
        preferences.edit().remove(KEY_HISTORY).apply()
    }

    @Synchronized
    fun clearFavorites() {
        preferences.edit().remove(KEY_FAVORITES).apply()
    }

    @Synchronized
    fun restore(favorites: List<String>, history: List<ReadingEntry>) {
        writeStringArray(KEY_FAVORITES, favorites.map { it.take(256) }.filter { it.isNotBlank() }
            .distinct().take(MAX_FAVORITES))
        val array = JSONArray()
        history.filter { it.newsId.isNotBlank() && it.viewedAt > 0L }
            .distinctBy { it.newsId }
            .take(MAX_HISTORY)
            .forEach { array.put(JSONObject().put("id", it.newsId.take(256)).put("viewedAt", it.viewedAt)) }
        preferences.edit().putString(KEY_HISTORY, array.toString()).apply()
        val restoredReadIds = UnreadNewsState.seedReadIds(
            currentReadIds = readNewsIds(),
            cachedNewsIds = history.map { it.newsId },
            initialized = true
        )
        writeReadIds(restoredReadIds)
    }

    @Synchronized
    fun exportFavorites(): JSONArray = JSONArray(favoriteIds())

    @Synchronized
    fun exportHistory(): JSONArray = JSONArray().apply {
        history().forEach { entry ->
            put(JSONObject().put("id", entry.newsId).put("viewedAt", entry.viewedAt))
        }
    }

    private fun readNewsIds(): List<String> = readStringArray(KEY_READ_IDS)

    private fun writeReadIds(ids: List<String>) {
        writeStringArray(KEY_READ_IDS, ids)
        preferences.edit().putBoolean(KEY_READ_INITIALIZED, true).apply()
    }

    private fun readStringArray(key: String): List<String> {
        val raw = preferences.getString(key, "[]") ?: "[]"
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optString(index).takeIf { it.isNotBlank() && it.length <= 256 }
            }.distinct()
        }.getOrDefault(emptyList())
    }

    private fun writeStringArray(key: String, values: List<String>) {
        val array = JSONArray()
        values.forEach { array.put(it) }
        preferences.edit().putString(key, array.toString()).apply()
    }

    companion object {
        private const val KEY_FAVORITES = "favorite_ids"
        private const val KEY_HISTORY = "reading_history"
        private const val KEY_READ_IDS = "read_news_ids"
        private const val KEY_READ_INITIALIZED = "read_state_initialized"
        const val MAX_FAVORITES = 500
        const val MAX_HISTORY = 100
    }
}
