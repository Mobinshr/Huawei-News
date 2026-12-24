package com.mobinshr.huaweinews

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

class AppSettings(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("huawei-news-settings", Context.MODE_PRIVATE)

    var refreshOnOpen: Boolean
        get() = preferences.getBoolean("refresh_on_open", true)
        set(value) = preferences.edit().putBoolean("refresh_on_open", value).apply()

    var automaticSync: Boolean
        get() = preferences.getBoolean("automatic_sync", true)
        set(value) = preferences.edit().putBoolean("automatic_sync", value).apply()

    var syncIntervalHours: Int
        get() = preferences.getInt("sync_interval_hours", 6).takeIf { it in SYNC_INTERVALS } ?: 6
        set(value) {
            preferences.edit()
                .putInt("sync_interval_hours", value.takeIf { it in SYNC_INTERVALS } ?: 6)
                .apply()
        }

    var syncOnUnmeteredNetwork: Boolean
        get() = preferences.getBoolean("sync_on_unmetered_network", false)
        set(value) = preferences.edit().putBoolean("sync_on_unmetered_network", value).apply()

    var maxSavedNews: Int
        get() = preferences.getInt("max_saved_news", 100).takeIf { it in SAVED_NEWS_LIMITS } ?: 100
        set(value) {
            preferences.edit()
                .putInt("max_saved_news", value.takeIf { it in SAVED_NEWS_LIMITS } ?: 100)
                .apply()
        }

    var homeNewsLimit: Int
        get() = preferences.getInt("home_news_limit", 20).takeIf { it in HOME_NEWS_LIMITS } ?: 20
        set(value) {
            preferences.edit()
                .putInt("home_news_limit", value.takeIf { it in HOME_NEWS_LIMITS } ?: 20)
                .apply()
        }

    var newestFirst: Boolean
        get() = preferences.getBoolean("newest_first", true)
        set(value) = preferences.edit().putBoolean("newest_first", value).apply()

    var automaticTranslation: Boolean
        get() = preferences.getBoolean("automatic_translation", true)
        set(value) = preferences.edit().putBoolean("automatic_translation", value).apply()

    var onlineTranslationFallback: Boolean
        get() = preferences.getBoolean("online_translation_fallback", false)
        set(value) = preferences.edit().putBoolean("online_translation_fallback", value).apply()

    var onlineTranslationUnmeteredOnly: Boolean
        get() = preferences.getBoolean("online_translation_unmetered_only", true)
        set(value) = preferences.edit().putBoolean("online_translation_unmetered_only", value).apply()

    var articleFontSizeSp: Int
        get() = preferences.getInt("article_font_size_sp", 16).takeIf { it in ARTICLE_FONT_SIZES } ?: 16
        set(value) {
            preferences.edit()
                .putInt("article_font_size_sp", value.takeIf { it in ARTICLE_FONT_SIZES } ?: 16)
                .apply()
        }

    var showOriginalText: Boolean
        get() = preferences.getBoolean("show_original_text", true)
        set(value) = preferences.edit().putBoolean("show_original_text", value).apply()

    var showNewsImages: Boolean
        get() = preferences.getBoolean("show_news_images", true)
        set(value) = preferences.edit().putBoolean("show_news_images", value).apply()

    var imagesOnUnmeteredOnly: Boolean
        get() = preferences.getBoolean("images_on_unmetered_only", false)
        set(value) = preferences.edit().putBoolean("images_on_unmetered_only", value).apply()

    var keepScreenOnWhileReading: Boolean
        get() = preferences.getBoolean("keep_screen_on_while_reading", false)
        set(value) = preferences.edit().putBoolean("keep_screen_on_while_reading", value).apply()

    var automaticUpdateCheck: Boolean
        get() = preferences.getBoolean("automatic_update_check", true)
        set(value) = preferences.edit().putBoolean("automatic_update_check", value).apply()

    var themeMode: Int
        get() = preferences.getInt("theme_mode", THEME_SYSTEM).takeIf { it in THEME_MODES } ?: THEME_SYSTEM
        set(value) {
            preferences.edit().putInt("theme_mode", value.takeIf { it in THEME_MODES } ?: THEME_SYSTEM).apply()
        }

    /** Accent palette used across cards, buttons, chips and system bars. */
    var accentPalette: Int
        get() = preferences.getInt("accent_palette", ACCENT_PINK)
            .takeIf { it in ACCENT_PALETTES } ?: ACCENT_PINK
        set(value) {
            preferences.edit()
                .putInt("accent_palette", value.takeIf { it in ACCENT_PALETTES } ?: ACCENT_PINK)
                .apply()
        }

    fun exportPreferences(): org.json.JSONObject = org.json.JSONObject().apply {
        preferences.all.forEach { (key, value) ->
            if (key in BACKUP_KEYS && (value is Boolean || value is Int || value is String)) {
                put(key, value)
            }
        }
    }

    fun restorePreferences(snapshot: org.json.JSONObject) {
        require(snapshot.length() <= BACKUP_KEYS.size) { "فایل پشتیبان تنظیمات معتبر نیست." }
        val editor = preferences.edit().clear()
        val keys = snapshot.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            require(key in BACKUP_KEYS) { "فایل پشتیبان شامل گزینهٔ ناشناخته است." }
            when (val value = snapshot.get(key)) {
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is String -> editor.putString(key, value.take(2048))
                else -> throw IllegalArgumentException("نوع دادهٔ تنظیمات پشتیبان معتبر نیست.")
            }
        }
        editor.apply()
    }

    fun resetToDefaults() {
        preferences.edit().clear().apply()
    }

    companion object {
        val SYNC_INTERVALS = listOf(3, 6, 12, 24)
        val HOME_NEWS_LIMITS = listOf(10, 20, 30)
        val SAVED_NEWS_LIMITS = listOf(50, 100, 200)
        val ARTICLE_FONT_SIZES = listOf(14, 16, 18, 20)
        const val THEME_SYSTEM = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
        val THEME_MODES = listOf(THEME_SYSTEM, THEME_LIGHT, THEME_DARK)

        const val ACCENT_PINK = 0
        const val ACCENT_BLUE = 1
        const val ACCENT_PURPLE = 2
        const val ACCENT_OLED = 3
        val ACCENT_PALETTES = listOf(ACCENT_PINK, ACCENT_BLUE, ACCENT_PURPLE, ACCENT_OLED)

        private val BACKUP_KEYS = setOf(
            "refresh_on_open", "automatic_sync", "sync_interval_hours",
            "sync_on_unmetered_network", "max_saved_news", "home_news_limit",
            "newest_first", "automatic_translation", "online_translation_fallback",
            "online_translation_unmetered_only", "article_font_size_sp",
            "show_original_text", "show_news_images", "images_on_unmetered_only",
            "keep_screen_on_while_reading", "automatic_update_check", "theme_mode",
            "accent_palette"
        )
    }
}

object NewsSyncScheduler {
    private const val UNIQUE_WORK_NAME = "huawei-news-periodic-sync"

    fun apply(context: Context) {
        val manager = WorkManager.getInstance(context.applicationContext)
        val settings = AppSettings(context)

        if (!settings.automaticSync) {
            manager.cancelUniqueWork(UNIQUE_WORK_NAME)
            return
        }

        val networkType = if (settings.syncOnUnmeteredNetwork) {
            NetworkType.UNMETERED
        } else {
            NetworkType.CONNECTED
        }
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(networkType)
            .build()
        val request = PeriodicWorkRequestBuilder<NewsSyncWorker>(
            settings.syncIntervalHours.toLong(),
            TimeUnit.HOURS
        ).setConstraints(constraints).build()

        manager.enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
