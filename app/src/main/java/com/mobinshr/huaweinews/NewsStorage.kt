package com.mobinshr.huaweinews

import android.content.Context
import org.json.JSONArray
import java.util.LinkedHashMap

class NewsStorage(context: Context) {
    private val preferences = context.applicationContext.getSharedPreferences("news-storage", Context.MODE_PRIVATE)

    @Synchronized
    fun load(): List<NewsItem> {
        val raw = preferences.getString(KEY_ITEMS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                runCatching { NewsItem.fromJson(array.getJSONObject(index)) }.getOrNull()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun mergeLatest(latest: List<NewsItem>): List<NewsItem> {
        val previousById = load().associateBy { it.id }
        val merged = LinkedHashMap<String, NewsItem>()
        latest.forEach { fresh ->
            if (fresh.id.isNotBlank()) {
                val previous = previousById[fresh.id]
                merged[fresh.id] = if (!previous?.translatedText.isNullOrBlank()) {
                    fresh.copy(translatedText = previous?.translatedText)
                } else {
                    fresh
                }
            }
        }
        load().forEach { old ->
            if (!merged.containsKey(old.id)) merged[old.id] = old
        }
        val result = merged.values.take(MAX_ITEMS)
        save(result)
        return result
    }

    @Synchronized
    fun save(items: List<NewsItem>) {
        val array = JSONArray()
        items.take(MAX_ITEMS).forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    @Synchronized
    fun saveTranslation(id: String, translatedText: String) {
        save(load().map { item ->
            if (item.id == id) item.copy(translatedText = translatedText) else item
        })
    }

    @Synchronized
    fun clear() {
        preferences.edit().remove(KEY_ITEMS).apply()
    }

    companion object {
        private const val KEY_ITEMS = "items"
        private const val MAX_ITEMS = 100
    }
}
