package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class NewsDisplayTextTest {
    @Test
    fun neverShowsEnglishSourceWhenTranslationIsMissing() {
        val item = NewsItem(
            id = "1",
            text = "New Huawei device announced",
            postUrl = "https://t.me/HuaweiCentral/1",
            publishedAt = "",
            translatedText = null
        )

        assertEquals(NewsDisplayText.EMPTY_PREVIEW, NewsDisplayText.preview(item, 180))
    }

    @Test
    fun prefersPersianTranslationForFeedPreview() {
        val item = NewsItem(
            id = "2",
            text = "New Huawei device announced",
            postUrl = "https://t.me/HuaweiCentral/2",
            publishedAt = "",
            translatedText = "گوشی جدید هواوی معرفی شد"
        )

        assertEquals("گوشی جدید هواوی معرفی شد", NewsDisplayText.preview(item, 180))
    }

    @Test
    fun truncatesOnlyTranslatedText() {
        val item = NewsItem(
            id = "3",
            text = "English source must not appear",
            postUrl = "https://t.me/HuaweiCentral/3",
            publishedAt = "",
            translatedText = "الف ب پ ت ث ج چ ح"
        )

        assertEquals("الف ب پ…", NewsDisplayText.preview(item, 7))
    }

    @Test
    fun removesEmbeddedHttpAndWwwLinksFromReadableText() {
        val cleaned = NewsDisplayText.cleanForReading(
            "مشخصات گوشی هواوی، برای اطلاعات بیشتر https://example.com/news/123 و www.example.org را ببین."
        )

        assertEquals("مشخصات گوشی هواوی، برای اطلاعات بیشتر و را ببین.", cleaned)
        assertFalse(cleaned.contains("http", ignoreCase = true))
    }

    @Test
    fun keepsSentencePunctuationAfterRemovingTrailingLink() {
        val cleaned = NewsDisplayText.cleanForReading(
            "جزئیات بیشتر در https://example.com/article."
        )

        assertEquals("جزئیات بیشتر در .", cleaned)
    }

    @Test
    fun feedPreviewDoesNotExposeLinksEmbeddedInTranslation() {
        val item = NewsItem(
            id = "4",
            text = "English source",
            postUrl = "https://t.me/HuaweiCentral/4",
            publishedAt = "",
            translatedText = "خبر تازهٔ هواوی https://example.com/article"
        )

        assertEquals("خبر تازهٔ هواوی", NewsDisplayText.preview(item, 180))
    }
}
