package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Test

class NewsSourceTest {
    @Test
    fun channelLinksPointToHuaweiCentral() {
        assertEquals("HuaweiCentral", NewsSource.CHANNEL_USERNAME)
        assertEquals("https://t.me/HuaweiCentral", NewsSource.CHANNEL_URL)
        assertEquals("https://t.me/s/HuaweiCentral", NewsSource.PUBLIC_PREVIEW_URL)
    }
}
