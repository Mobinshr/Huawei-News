package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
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

        assertEquals("الف ب پ ت…", NewsDisplayText.preview(item, 7))
    }
}
