package com.mobinshr.huaweinews

import org.junit.Assert.assertEquals
import org.junit.Test

class UpdateNotesFormatterTest {
    @Test
    fun formatsMarkdownHeadingsBulletsAndLinksForNativeText() {
        val source = """
            ## نسخهٔ جدید

            - بهبود ظاهر
            - [مشاهدهٔ تغییرات](https://example.com)
            **پایداری بیشتر**
        """.trimIndent()

        assertEquals(
            "نسخهٔ جدید\n• بهبود ظاهر\n• مشاهدهٔ تغییرات\nپایداری بیشتر",
            UpdateNotesFormatter.format(source)
        )
    }

    @Test
    fun returnsEmptyForBlankNotes() {
        assertEquals("", UpdateNotesFormatter.format("  \n  "))
    }
}
