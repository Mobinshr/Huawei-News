package com.mobinshr.huaweinews

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.time.Instant

/**
 * Reads the public Telegram preview. Parsing is separated from networking for deterministic tests.
 */
object TelegramFeedClient {
    private const val FEED_URL = "https://t.me/s/HuaweiCentral"
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 10) AppleWebKit/537.36 Chrome/120.0 Mobile Safari/537.36"
    private const val MAX_MESSAGES = 30

    fun fetchLatest(): List<NewsItem> {
        val document = Jsoup.connect(FEED_URL)
            .userAgent(USER_AGENT)
            .header("Accept-Language", "en-US,en;q=0.9")
            .timeout(25_000)
            .maxBodySize(2 * 1024 * 1024)
            .get()
        return parseFeedHtml(document.outerHtml())
    }

    internal fun parseFeedHtml(html: String): List<NewsItem> {
        val document = Jsoup.parse(html)
        val messageElements = document.select(".tgme_widget_message[data-post]")
        if (messageElements.isEmpty()) {
            throw IllegalStateException(
                "ساختار پیش‌نمایش تلگرام تغییر کرده یا خبرها در دسترس نیستند؛ فهرست قبلی حفظ شد."
            )
        }

        val parsed = messageElements.mapNotNull(::parseMessage).distinctBy { it.id }
        if (parsed.isEmpty()) {
            throw IllegalStateException(
                "از صفحهٔ تلگرام خبری قابل‌خواندن پیدا نشد؛ فهرست قبلی حفظ شد."
            )
        }

        return parsed.sortedByDescending { parseTimestamp(it.publishedAt) }.take(MAX_MESSAGES)
    }

    private fun parseMessage(element: Element): NewsItem? {
        val postKey = element.attr("data-post").trim()
        if (postKey.isBlank()) return null

        val textElement = element.selectFirst(".tgme_widget_message_text")
            ?: element.selectFirst(".tgme_widget_message_caption")
        val text = textElement?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val imageUrl = extractImageUrl(element)
        val hasOtherMedia = element.selectFirst(
            ".tgme_widget_message_video, .tgme_widget_message_document_wrap"
        ) != null

        // Keep media-only posts instead of silently dropping them.
        if (text.isBlank() && imageUrl == null && !hasOtherMedia) return null
        val displayText = text.ifBlank { "Media-only post" }

        val dateElement = element.selectFirst(".tgme_widget_message_date")
        val postUrl = dateElement?.absUrl("href")
            ?.takeIf { it.startsWith("https://t.me/") }
            ?: "https://t.me/$postKey"

        return NewsItem(
            id = postKey,
            text = displayText,
            postUrl = postUrl,
            publishedAt = extractPublishedAt(element, dateElement),
            imageUrl = imageUrl
        )
    }

    /**
     * Telegram has used more than one place for the message timestamp.
     * Read the semantic time element first, then fall back to attributes on its date link.
     * Return a canonical UTC instant so every screen and sort path uses the same value.
     */
    private fun extractPublishedAt(element: Element, dateElement: Element?): String {
        val timeElement = element.selectFirst(".tgme_widget_message_date time[datetime]")
            ?: element.selectFirst("time[datetime]")
            ?: dateElement?.selectFirst("time")
            ?: element.selectFirst("time")
        val anyDatetime = element.selectFirst("[datetime]")

        val candidates = listOf(
            timeElement?.attr("datetime"),
            dateElement?.attr("datetime"),
            anyDatetime?.attr("datetime"),
            timeElement?.attr("data-timestamp"),
            dateElement?.attr("data-timestamp"),
            timeElement?.attr("data-time"),
            dateElement?.attr("data-time"),
            element.attr("data-timestamp"),
            timeElement?.attr("title"),
            dateElement?.attr("title")
        )

        return candidates.firstNotNullOfOrNull { candidate ->
            candidate?.takeIf { it.isNotBlank() }
                ?.let { NewsTimestampParser.parse(it)?.toString() }
        }.orEmpty()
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

    private fun parseTimestamp(value: String): Long =
        runCatching { Instant.parse(value).toEpochMilli() }.getOrDefault(Long.MIN_VALUE)
}
