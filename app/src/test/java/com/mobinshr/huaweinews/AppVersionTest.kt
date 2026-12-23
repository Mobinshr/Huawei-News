package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Test

class AppVersionTest {
    @Test
    fun comparesNumericComponentsNotStrings() {
        assertEquals(1, AppVersion.compare("1.10.0", "1.9.9"))
        assertEquals(-1, AppVersion.compare("2.0.0", "2.1.0"))
        assertEquals(0, AppVersion.compare("v1.2.3", "1.2.3"))
    }
}
