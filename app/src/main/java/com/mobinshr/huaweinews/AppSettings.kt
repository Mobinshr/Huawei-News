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

    var automaticTranslation: Boolean
        get() = preferences.getBoolean("automatic_translation", true)
        set(value) = preferences.edit().putBoolean("automatic_translation", value).apply()

    var onlineTranslationFallback: Boolean
        get() = preferences.getBoolean("online_translation_fallback", false)
        set(value) = preferences.edit().putBoolean("online_translation_fallback", value).apply()

    var automaticUpdateCheck: Boolean
        get() = preferences.getBoolean("automatic_update_check", true)
        set(value) = preferences.edit().putBoolean("automatic_update_check", value).apply()

    companion object {
        val SYNC_INTERVALS = listOf(6, 12, 24)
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

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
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
