package com.mobinshr.huaweinews

import android.content.Context
import org.json.JSONArray
import java.util.LinkedHashMap

class NewsStorage(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("news-storage", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): List<NewsItem> {
        cachedItems?.let { return it }
        synchronized(CACHE_LOCK) {
            cachedItems?.let { return it }
            val raw = preferences.getString(KEY_ITEMS, "[]") ?: "[]"
            val parsed = try {
                val array = JSONArray(raw)
                (0 until array.length()).mapNotNull { index ->
                    runCatching { NewsItem.fromJson(array.getJSONObject(index)) }.getOrNull()
                }
            } catch (_: Exception) {
                emptyList()
            }.toList()
            cachedItems = parsed
            return parsed
        }
    }

    /**
     * Approximate UTF-8 size of locally persisted news JSON, including saved translations.
     * This excludes the APK, ML Kit model files, caches, and other app data.
     */
    @Synchronized
    fun storedDataSizeBytes(): Long {
        val raw = preferences.getString(KEY_ITEMS, "[]") ?: "[]"
        return raw.toByteArray(Charsets.UTF_8).size.toLong()
    }

    @Synchronized
    fun mergeLatest(latest: List<NewsItem>): List<NewsItem> {
        val previousItems = load()
        val previousById = previousItems.associateBy { it.id }
        val merged = LinkedHashMap<String, NewsItem>()
        latest.forEach { fresh ->
            if (fresh.id.isNotBlank()) {
                val previous = previousById[fresh.id]
                val freshTimestamp = NewsTimestampParser.parse(fresh.publishedAt)
                val preservedTimestamp = previous?.publishedAt
                    ?.takeIf { NewsTimestampParser.parse(it) != null }
                merged[fresh.id] = fresh.copy(
                    translatedText = previous?.translatedText?.takeIf { it.isNotBlank() }
                        ?: fresh.translatedText,
                    publishedAt = freshTimestamp?.toString() ?: preservedTimestamp.orEmpty()
                )
            }
        }
        previousItems.forEach { old ->
            if (!merged.containsKey(old.id)) merged[old.id] = old
        }
        val result = NewsRetention.retain(
            merged.values.toList(),
            AppSettings(appContext).maxSavedNews,
            UserLibrary(appContext).protectedNewsIds()
        )
        save(result)
        return result
    }

    private fun retainWithinLimit(items: List<NewsItem>): List<NewsItem> =
        NewsRetention.retain(
            items,
            AppSettings(appContext).maxSavedNews,
            UserLibrary(appContext).protectedNewsIds()
        )

    @Synchronized
    fun save(items: List<NewsItem>) {
        val savedItems = retainWithinLimit(items)
        val array = JSONArray()
        savedItems.forEach { array.put(it.toJson()) }
        synchronized(CACHE_LOCK) {
            preferences.edit().putString(KEY_ITEMS, array.toString()).apply()
            cachedItems = savedItems
        }
    }

    @Synchronized
    fun enforceLimit(): Int {
        val current = load()
        val limited = retainWithinLimit(current)
        if (limited.size != current.size) save(limited)
        return limited.size
    }

    @Synchronized
    fun saveTranslation(id: String, translatedText: String) {
        save(load().map { item ->
            if (item.id == id) item.copy(translatedText = translatedText) else item
        })
    }

    @Synchronized
    fun clearTranslations() {
        save(load().map { it.copy(translatedText = null) })
    }

    @Synchronized
    fun clear() {
        synchronized(CACHE_LOCK) {
            preferences.edit().remove(KEY_ITEMS).apply()
            cachedItems = emptyList()
        }
    }

    companion object {
        private const val KEY_ITEMS = "items"
        private val CACHE_LOCK = Any()

        @Volatile
        private var cachedItems: List<NewsItem>? = null
    }
}
