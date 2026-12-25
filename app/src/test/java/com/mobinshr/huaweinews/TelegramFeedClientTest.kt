package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TelegramFeedClientTest {
    @Test
    fun parsesNewestFirstAndKeepsMediaOnlyPosts() {
        val html = """
            <div class="tgme_widget_message" data-post="HuaweiCentral/10">
              <div class="tgme_widget_message_text">Older headline</div>
              <a class="tgme_widget_message_date" href="https://t.me/HuaweiCentral/10">
                <time datetime="2026-12-20T08:00:00+00:00"></time>
              </a>
            </div>
            <div class="tgme_widget_message" data-post="HuaweiCentral/11">
              <a class="tgme_widget_message_photo_wrap"
                 style="background-image:url('https://cdn.example.com/photo.jpg')"></a>
              <a class="tgme_widget_message_date" href="https://t.me/HuaweiCentral/11">
                <time datetime="2026-12-21T09:00:00+00:00"></time>
              </a>
            </div>
            <div class="tgme_widget_message" data-post="HuaweiCentral/12">
              <div class="tgme_widget_message_caption">Newest headline</div>
              <a class="tgme_widget_message_date" href="https://t.me/HuaweiCentral/12">
                <time datetime="2026-12-22T10:00:00+00:00"></time>
              </a>
            </div>
        """.trimIndent()

        val news = TelegramFeedClient.parseFeedHtml(html)

        assertEquals(listOf("HuaweiCentral/12", "HuaweiCentral/11", "HuaweiCentral/10"), news.map { it.id })
        assertEquals("Newest headline", news.first().text)
        assertEquals("2026-12-22T10:00:00Z", news.first().publishedAt)
        assertEquals("Media-only post", news[1].text)
        assertNotNull(news[1].imageUrl)
    }

    @Test
    fun readsTimestampFromDateLinkWhenTimeElementIsMissing() {
        val html = """
            <div class="tgme_widget_message" data-post="HuaweiCentral/30">
              <div class="tgme_widget_message_text">Timestamp on date link</div>
              <a class="tgme_widget_message_date"
                 datetime="2026-12-23T12:34:56+00:00"
                 href="https://t.me/HuaweiCentral/30">12:34</a>
            </div>
            <div class="tgme_widget_message" data-post="HuaweiCentral/31">
              <div class="tgme_widget_message_text">Timestamp as unix value</div>
              <a class="tgme_widget_message_date"
                 data-timestamp="1798115696"
                 href="https://t.me/HuaweiCentral/31">12:34</a>
            </div>
            <div class="tgme_widget_message" data-post="HuaweiCentral/32">
              <div class="tgme_widget_message_video">
                <time class="message_video_duration">0:15</time>
              </div>
              <div class="tgme_widget_message_text">Video post with a separate duration time</div>
              <a class="tgme_widget_message_date" href="https://t.me/HuaweiCentral/32">
                <time datetime="2026-12-24T11:22:33+00:00">11:22</time>
              </a>
            </div>
        """.trimIndent()

        val news = TelegramFeedClient.parseFeedHtml(html).associateBy { it.id }

        assertEquals("2026-12-23T12:34:56Z", news.getValue("HuaweiCentral/30").publishedAt)
        val unixInstant = NewsTimestampParser.parse("1798115696")
        assertNotNull(unixInstant)
        assertEquals(unixInstant.toString(), news.getValue("HuaweiCentral/31").publishedAt)
        assertEquals("2026-12-24T11:22:33Z", news.getValue("HuaweiCentral/32").publishedAt)
    }

    @Test
    fun removesDuplicatePostIds() {
        val onePost = """
            <div class="tgme_widget_message" data-post="HuaweiCentral/20">
              <div class="tgme_widget_message_text">One headline</div>
              <time datetime="2026-12-22T10:00:00+00:00"></time>
            </div>
        """.trimIndent()

        val news = TelegramFeedClient.parseFeedHtml(onePost + onePost)

        assertEquals(1, news.size)
        assertEquals("HuaweiCentral/20", news.single().id)
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsUnexpectedTelegramMarkupInsteadOfReturningAnEmptySuccess() {
        TelegramFeedClient.parseFeedHtml("<html><body>temporarily unavailable</body></html>")
    }

    @Test
    fun supportsUnknownTimestampWithoutCrashing() {
        val html = """
            <div class="tgme_widget_message" data-post="HuaweiCentral/21">
              <div class="tgme_widget_message_text">A headline without a time</div>
            </div>
        """.trimIndent()
        val news = TelegramFeedClient.parseFeedHtml(html)
        assertEquals(1, news.size)
        assertTrue(news.single().publishedAt.isBlank())
    }
}
