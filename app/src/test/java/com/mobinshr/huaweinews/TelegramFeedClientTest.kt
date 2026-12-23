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
        assertEquals("Media-only post", news[1].text)
        assertNotNull(news[1].imageUrl)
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
