package com.mobinshr.huaweinews

import android.content.Context

class NewsRepository(context: Context) {
    private val storage = NewsStorage(context)

    fun cached(): List<NewsItem> = storage.load()

    fun refresh(): List<NewsItem> {
        val latest = TelegramFeedClient.fetchLatest()
        if (latest.isEmpty()) return storage.load()
        return storage.mergeLatest(latest)
    }
}
