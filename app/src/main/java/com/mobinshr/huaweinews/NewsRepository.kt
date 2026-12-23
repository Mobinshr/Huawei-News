package com.mobinshr.huaweinews

import android.content.Context

class NewsRepository(context: Context) {
    private val storage = NewsStorage(context)

    fun cached(): List<NewsItem> = storage.load()

    /**
     * A failed or unrecognised Telegram response must not be reported as a successful refresh.
     * Exceptions are propagated so the UI and WorkManager can report/retry them.
     */
    fun refresh(): List<NewsItem> {
        val latest = TelegramFeedClient.fetchLatest()
        return storage.mergeLatest(latest)
    }
}
