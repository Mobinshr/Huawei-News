package com.mobinshr.huaweinews

import android.content.Context

class NewsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val storage = NewsStorage(appContext)
    private val userLibrary = UserLibrary(appContext)

    fun cached(): List<NewsItem> = storage.load()

    /**
     * A failed or unrecognised Telegram response must not be reported as a successful refresh.
     * Exceptions are propagated so the UI and WorkManager can report/retry them.
     */
    fun refresh(): List<NewsItem> {
        // Establish the pre-existing cache as the initial read baseline before importing fresh posts.
        userLibrary.initializeReadState(storage.load().map { it.id })
        val latest = TelegramFeedClient.fetchLatest()
        return storage.mergeLatest(latest)
    }
}
