package com.mobinshr.huaweinews

/** Text shown in feed and library rows; never falls back to the English source text. */
object NewsDisplayText {
    const val EMPTY_PREVIEW = "ترجمهٔ فارسی هنوز آماده نیست؛ برای شروع، خبر را باز کن."

    fun preview(item: NewsItem, maxLength: Int): String {
        require(maxLength > 0) { "maxLength must be positive" }
        val translated = item.translatedText?.trim().orEmpty()
        if (translated.isEmpty()) return EMPTY_PREVIEW
        return if (translated.length > maxLength) {
            translated.take(maxLength).trimEnd() + "…"
        } else {
            translated
        }
    }
}
