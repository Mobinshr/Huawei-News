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

    var newsListLimit: Int
        get() = preferences.getInt("news_list_limit", 30).takeIf { it in NEWS_LIST_LIMITS } ?: 30
        set(value) {
            preferences.edit()
                .putInt("news_list_limit", value.takeIf { it in NEWS_LIST_LIMITS } ?: 30)
                .apply()
        }

    var newestFirst: Boolean
        get() = preferences.getBoolean("newest_first", true)
        set(value) = preferences.edit().putBoolean("newest_first", value).apply()

    var automaticTranslation: Boolean
        get() = preferences.getBoolean("automatic_translation", true)
        set(value) = preferences.edit().putBoolean("automatic_translation", value).apply()

    var translationModelWifiOnly: Boolean
        get() = preferences.getBoolean("translation_model_wifi_only", true)
        set(value) = preferences.edit().putBoolean("translation_model_wifi_only", value).apply()

    var onlineTranslationFallback: Boolean
        get() = preferences.getBoolean("online_translation_fallback", false)
        set(value) = preferences.edit().putBoolean("online_translation_fallback", value).apply()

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

    var imagesOnUnmeteredNetworkOnly: Boolean
        get() = preferences.getBoolean("images_wifi_only", false)
        set(value) = preferences.edit().putBoolean("images_wifi_only", value).apply()

    var keepScreenOnWhileReading: Boolean
        get() = preferences.getBoolean("keep_screen_on_while_reading", false)
        set(value) = preferences.edit().putBoolean("keep_screen_on_while_reading", value).apply()

    var automaticUpdateCheck: Boolean
        get() = preferences.getBoolean("automatic_update_check", true)
        set(value) = preferences.edit().putBoolean("automatic_update_check", value).apply()

    fun resetToDefaults() {
        preferences.edit().clear().apply()
    }

    companion object {
        val SYNC_INTERVALS = SettingsPolicy.SYNC_INTERVALS
        val SAVED_NEWS_LIMITS = SettingsPolicy.SAVED_NEWS_LIMITS
        val NEWS_LIST_LIMITS = SettingsPolicy.NEWS_LIST_LIMITS
        val ARTICLE_FONT_SIZES = SettingsPolicy.ARTICLE_FONT_SIZES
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
