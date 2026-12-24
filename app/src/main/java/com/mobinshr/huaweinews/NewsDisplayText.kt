package com.mobinshr.huaweinews

/** Text shown in feed, library and article reader; never falls back to the English source text. */
object NewsDisplayText {
    const val EMPTY_PREVIEW = "ترجمهٔ فارسی هنوز آماده نیست؛ برای شروع، خبر را باز کن."

    private val webLinkRegex = Regex("""(?i)(?:https?://|www\.)[^\s<>()،؛]+""")
    private val spacesBeforePunctuationRegex = Regex("""[ \t]+([،؛:,.!?؟])""")
    private val repeatedSpacesRegex = Regex("""[ \t]{2,}""")
    private val repeatedBlankLinesRegex = Regex("""\n{3,}""")

    /** Remove embedded web addresses from the readable copy without altering the stored news item. */
    fun cleanForReading(text: String): String = text
        .replace(webLinkRegex) { match ->
            match.value.takeLastWhile { it in ".,!?؟:;" }
        }
        .replace(spacesBeforePunctuationRegex) { match -> match.groupValues[1] }
        .replace(repeatedSpacesRegex, " ")
        .replace(repeatedBlankLinesRegex, "\n\n")
        .trim()

    fun preview(item: NewsItem, maxLength: Int): String {
        require(maxLength > 0) { "maxLength must be positive" }
        val translated = cleanForReading(item.translatedText.orEmpty())
        if (translated.isEmpty()) return EMPTY_PREVIEW
        return if (translated.length > maxLength) {
            translated.take(maxLength).trimEnd() + "…"
        } else {
            translated
        }
    }
}
