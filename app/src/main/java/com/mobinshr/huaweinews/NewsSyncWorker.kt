package com.mobinshr.huaweinews

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

class NewsSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : Worker(appContext, workerParams) {
    override fun doWork(): Result = try {
        NewsRepository(applicationContext).refresh()
        Result.success()
    } catch (_: Exception) {
        // Periodic work remains scheduled; retry this failed attempt with WorkManager backoff.
        Result.retry()
    }
}
