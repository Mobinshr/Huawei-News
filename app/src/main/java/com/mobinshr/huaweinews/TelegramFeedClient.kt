package com.mobinshr.huaweinews

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object TelegramFeedClient {
    private const val FEED_URL = "https://t.me/s/HuaweiCentral"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"

    fun fetchLatest(): List<NewsItem> {
        val document = Jsoup.connect(FEED_URL)
            .userAgent(USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .timeout(25_000)
            .maxBodySize(2 * 1024 * 1024)
            .get()

        return document.select(".tgme_widget_message[data-post]")
            .mapNotNull(::parseMessage)
            .distinctBy { it.id }
            .take(30)
    }

    private fun parseMessage(element: Element): NewsItem? {
        val postKey = element.attr("data-post").trim()
        if (postKey.isBlank()) return null

        val textElement = element.selectFirst(".tgme_widget_message_text")
            ?: element.selectFirst(".tgme_widget_message_caption")
        val text = textElement?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        if (text.isBlank()) return null

        val dateElement = element.selectFirst(".tgme_widget_message_date")
        val time = element.selectFirst("time")?.attr("datetime").orEmpty()
        val postUrl = dateElement?.absUrl("href")
            ?.takeIf { it.startsWith("https://t.me/") }
            ?: "https://t.me/$postKey"

        val imageUrl = extractImageUrl(element)
        return NewsItem(
            id = postKey,
            text = text,
            postUrl = postUrl,
            publishedAt = time,
            imageUrl = imageUrl
        )
    }

    private fun extractImageUrl(element: Element): String? {
        val media = element.selectFirst(".tgme_widget_message_photo_wrap")
            ?: element.selectFirst(".tgme_widget_message_video_thumb")
            ?: return null
        val style = media.attr("style")
        val url = Regex("""url\(['"]?(.*?)['"]?\)""")
            .find(style)?.groupValues?.getOrNull(1)
        return url?.takeIf { it.startsWith("https://") }
    }
}
