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
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }
}
