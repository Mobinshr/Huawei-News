package com.mobinshr.huaweinews

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class BackupRestoreSummary(
    val newsCount: Int,
    val favoriteCount: Int,
    val historyCount: Int
)

object BackupRestoreManager {
    private const val FORMAT_ID = "com.mobinshr.huaweinews.backup"
    private const val SCHEMA_VERSION = 1

    fun createBackup(context: Context): JSONObject {
        val storage = NewsStorage(context)
        val library = UserLibrary(context)
        return JSONObject().apply {
            put("format", FORMAT_ID)
            put("schemaVersion", SCHEMA_VERSION)
            put("createdAt", System.currentTimeMillis())
            put("settings", AppSettings(context).exportPreferences())
            put("news", JSONArray().apply {
                storage.load().forEach { put(it.toJson()) }
            })
            put("favorites", library.exportFavorites())
            put("history", library.exportHistory())
        }
    }

    /**
     * Validates the complete backup before replacing local data. Only this app's
     * known preference keys and bounded JSON collections are accepted.
     */
    fun restore(context: Context, backup: JSONObject): BackupRestoreSummary {
        require(backup.optString("format") == FORMAT_ID) {
            "این فایل، پشتیبان معتبر Huawei News نیست."
        }
        require(backup.optInt("schemaVersion", -1) == SCHEMA_VERSION) {
            "نسخهٔ فایل پشتیبان با این برنامه سازگار نیست."
        }

        val settingsJson = backup.optJSONObject("settings")
            ?: throw IllegalArgumentException("بخش تنظیمات در فایل پشتیبان وجود ندارد.")
        val newsJson = backup.optJSONArray("news")
            ?: throw IllegalArgumentException("فهرست خبرها در فایل پشتیبان وجود ندارد.")
        val favoritesJson = backup.optJSONArray("favorites") ?: JSONArray()
        val historyJson = backup.optJSONArray("history") ?: JSONArray()

        val maximumNewsRecords = UserLibrary.MAX_FAVORITES + UserLibrary.MAX_HISTORY +
            (AppSettings.SAVED_NEWS_LIMITS.maxOrNull() ?: 200)
        require(newsJson.length() <= maximumNewsRecords) {
            "تعداد خبرهای فایل پشتیبان بیش از حد مجاز است."
        }
        require(favoritesJson.length() <= UserLibrary.MAX_FAVORITES) {
            "تعداد نشان‌شده‌ها در فایل پشتیبان بیش از حد مجاز است."
        }
        require(historyJson.length() <= UserLibrary.MAX_HISTORY) {
            "تاریخچهٔ فایل پشتیبان بیش از حد مجاز است."
        }

        val news = (0 until newsJson.length()).mapNotNull { index ->
            val json = newsJson.optJSONObject(index) ?: return@mapNotNull null
            runCatching { NewsItem.fromJson(json) }.getOrNull()
                ?.takeIf { it.id.isNotBlank() && it.text.isNotBlank() }
        }.distinctBy { it.id }

        val favoriteIds = (0 until favoritesJson.length()).mapNotNull { index ->
            favoritesJson.optString(index).takeIf { it.isNotBlank() && it.length <= 256 }
        }.distinct()

        val history = (0 until historyJson.length()).mapNotNull { index ->
            val entry = historyJson.optJSONObject(index) ?: return@mapNotNull null
            val id = entry.optString("id").take(256)
            val viewedAt = entry.optLong("viewedAt", 0L)
            if (id.isBlank() || viewedAt <= 0L) null else ReadingEntry(id, viewedAt)
        }.distinctBy { it.newsId }

        // All structures are parsed and bounded before any local data is replaced.
        AppSettings(context).restorePreferences(settingsJson)
        UserLibrary(context).restore(favoriteIds, history)
        // Restore library references first so the cache retention policy protects them.
        NewsStorage(context).save(news)

        return BackupRestoreSummary(
            newsCount = news.size,
            favoriteCount = favoriteIds.size,
            historyCount = history.size
        )
    }
}
