package com.mobinshr.huaweinews

import org.json.JSONObject

data class NewsItem(
    val id: String,
    val text: String,
    val postUrl: String,
    val publishedAt: String,
    val imageUrl: String? = null,
    val translatedText: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("text", text)
        put("postUrl", postUrl)
        put("publishedAt", publishedAt)
        put("imageUrl", imageUrl ?: JSONObject.NULL)
        put("translatedText", translatedText ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(json: JSONObject): NewsItem = NewsItem(
            id = json.optString("id"),
            text = json.optString("text"),
            postUrl = json.optString("postUrl"),
            publishedAt = json.optString("publishedAt"),
            imageUrl = json.optString("imageUrl").takeUnless { it.isBlank() || it == "null" },
            translatedText = json.optString("translatedText").takeUnless { it.isBlank() || it == "null" }
        )
    }
}
