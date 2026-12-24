package com.mobinshr.huaweinews

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslatorOptions
import com.google.mlkit.nl.translate.TranslateRemoteModel
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Detects language on-device, then tries ML Kit translation. MyMemory is an explicit opt-in fallback.
 */
class TranslationEngine(context: Context) {
    private val appContext = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val languageIdentifier = lazy { LanguageIdentification.getClient() }
    private var persianTranslator: Translator? = null
    private var persianModelDownloaded: Boolean? = null

    /** Checks the already-downloaded Persian model without initiating a download. */
    fun isPersianModelDownloaded(callback: (Boolean) -> Unit) {
        executor.execute {
            val available = runCatching { isPersianTranslationModelDownloaded() }.getOrDefault(false)
            mainHandler.post { callback(available) }
        }
    }

    fun translate(
        text: String,
        allowOnlineFallback: Boolean = true,
        callback: (translated: String?, error: String?) -> Unit
    ) {
        executor.execute {
            try {
                val language = detectLanguage(text)
                if (language != TranslateLanguage.ENGLISH) {
                    val message = if (language == "und") {
                        "زبان این خبر با اطمینان تشخیص داده نشد؛ ترجمه انجام نشد."
                    } else {
                        "زبان این خبر «$language» است؛ در حال حاضر ترجمه فقط برای خبرهای انگلیسی فعال است."
                    }
                    throw IllegalArgumentException(message)
                }
                val localResult = runCatching {
                    if (isPersianTranslationModelDownloaded()) translateOnDevice(text) else null
                }.getOrNull()
                val translated = if (!localResult.isNullOrBlank()) {
                    localResult
                } else {
                    val settings = AppSettings(appContext)
                    if (!allowOnlineFallback || !settings.onlineTranslationFallback) {
                        throw IllegalStateException(
                            "ترجمهٔ آفلاین در دسترس نیست. مدل فارسی را از تنظیمات دانلود کن."
                        )
                    }
                    val unmetered = NetworkPolicy.isCurrentNetworkUnmetered(appContext)
                    if (!NetworkRules.canUseOnlineTranslation(
                            fallbackEnabled = true,
                            onlyOnUnmetered = settings.onlineTranslationUnmeteredOnly,
                            isUnmetered = unmetered
                        )
                    ) {
                        throw IllegalStateException(
                            "ترجمهٔ آنلاین در تنظیمات به اتصال غیرمصرفی محدود شده است؛ Wi-Fi یا شبکهٔ بدون هزینه را وصل کن."
                        )
                    }
                    translateOnlineFallback(text)
                }
                mainHandler.post { callback(translated, null) }
            } catch (error: Exception) {
                mainHandler.post {
                    callback(null, error.message ?: "ترجمه در دسترس نیست.")
                }
            }
        }
    }

    /**
     * Bundled ML Kit language identification works offline and does not rely on Google Play Services.
     */
    private fun detectLanguage(text: String): String {
        val detected = AtomicReference<String?>()
        val failure = AtomicReference<Exception?>()
        val completed = CountDownLatch(1)
        languageIdentifier.value.identifyLanguage(text).addOnCompleteListener { task ->
            if (task.isSuccessful) detected.set(task.result)
            else failure.set(task.exception)
            completed.countDown()
        }
        if (!completed.await(25, TimeUnit.SECONDS)) {
            throw IllegalStateException("تشخیص زبان خبر بیش از حد طول کشید.")
        }
        failure.get()?.let { throw it }
        return detected.get().orEmpty()
    }

    private fun isPersianTranslationModelDownloaded(): Boolean {
        if (persianModelDownloaded == true) return true
        val model = TranslateRemoteModel.Builder(TranslateLanguage.PERSIAN).build()
        val downloaded = AtomicReference(false)
        val failure = AtomicReference<Exception?>()
        val completed = CountDownLatch(1)

        RemoteModelManager.getInstance()
            .isModelDownloaded(model)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) downloaded.set(task.result == true)
                else failure.set(task.exception)
                completed.countDown()
            }

        if (!completed.await(20, TimeUnit.SECONDS)) return false
        failure.get()?.let { throw it }
        return downloaded.get().also { isDownloaded ->
            if (isDownloaded) persianModelDownloaded = true
        }
    }

    private fun translateOnDevice(text: String): String? {
        val translator = persianTranslator ?: Translation.getClient(
            TranslatorOptions.Builder()
                .setSourceLanguage(TranslateLanguage.ENGLISH)
                .setTargetLanguage(TranslateLanguage.PERSIAN)
                .build()
        ).also { persianTranslator = it }

        val result = AtomicReference<String?>()
        val failure = AtomicReference<Exception?>()
        val completed = CountDownLatch(1)

        translator.translate(text).addOnCompleteListener { translateTask ->
            if (translateTask.isSuccessful) {
                result.set(translateTask.result)
            } else {
                failure.set(translateTask.exception)
            }
            completed.countDown()
        }

        if (!completed.await(90, TimeUnit.SECONDS)) {
            throw IllegalStateException("دریافت مدل ترجمه بیش از حد طول کشید.")
        }
        failure.get()?.let { throw it }
        return result.get()
    }

    private fun translateOnlineFallback(text: String): String {
        val chunks = splitIntoChunks(text, 420)
        if (chunks.isEmpty()) throw IllegalArgumentException("متنی برای ترجمه وجود ندارد.")
        return chunks.joinToString(" ") { chunk ->
            val encoded = URLEncoder.encode(chunk, "UTF-8")
            val url = URL("https://api.mymemory.translated.net/get?q=$encoded&langpair=en%7Cfa")
            val connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 20_000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "Huawei-News-Android")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    throw IllegalStateException("سرویس ترجمه آنلاین پاسخ مناسبی نداد.")
                }
                val response = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                val json = JSONObject(response)
                if (json.optInt("responseStatus", 200) != 200) {
                    throw IllegalStateException("سهمیه یا دسترسی سرویس ترجمه محدود شده است.")
                }
                val raw = json.getJSONObject("responseData").getString("translatedText")
                Jsoup.parse(raw).text().trim()
            } finally {
                connection.disconnect()
            }
        }.trim()
    }

    private fun splitIntoChunks(text: String, maxLength: Int): List<String> {
        val words = text.trim().split(Regex("\\s+"))
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (word in words) {
            if (current.isNotEmpty() && current.length + word.length + 1 > maxLength) {
                chunks += current.toString()
                current.setLength(0)
            }
            if (current.isNotEmpty()) current.append(' ')
            current.append(word)
        }
        if (current.isNotEmpty()) chunks += current.toString()
        return chunks
    }

    fun close() {
        // Queue cleanup behind active translations so ML Kit clients are not closed mid-task.
        executor.execute {
            runCatching { persianTranslator?.close() }
            persianTranslator = null
            if (languageIdentifier.isInitialized()) {
                runCatching { languageIdentifier.value.close() }
            }
        }
        executor.shutdown()
    }
}
