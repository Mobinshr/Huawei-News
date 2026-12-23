package com.mobinshr.huaweinews

import android.content.Context
import org.json.JSONArray
import java.util.LinkedHashMap

class NewsStorage(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("news-storage", Context.MODE_PRIVATE)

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
                merged[fresh.id] = if (!previous?.translatedText.isNullOrBlank()) {
                    fresh.copy(translatedText = previous?.translatedText)
                } else {
                    fresh
                }
            }
        }
        previousItems.forEach { old ->
            if (!merged.containsKey(old.id)) merged[old.id] = old
        }
        val result = merged.values.take(AppSettings(appContext).maxSavedNews)
        save(result)
        return result
    }

    @Synchronized
    fun save(items: List<NewsItem>) {
        val array = JSONArray()
        items.take(AppSettings(appContext).maxSavedNews).forEach { array.put(it.toJson()) }
        preferences.edit().putString(KEY_ITEMS, array.toString()).apply()
    }

    @Synchronized
    fun enforceLimit(): Int {
        val current = load()
        val limited = current.take(AppSettings(appContext).maxSavedNews)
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
        preferences.edit().remove(KEY_ITEMS).apply()
    }

    companion object {
        private const val KEY_ITEMS = "items"
    }
}
