package com.mobinshr.huaweinews

import android.app.Activity
import android.content.Intent
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.concurrent.Executors

class NewsDetailActivity : Activity() {
    private lateinit var items: List<NewsItem>
    private lateinit var storage: NewsStorage
    private lateinit var translator: TranslationEngine
    private lateinit var appSettings: AppSettings
    private lateinit var content: LinearLayout
    private val imageExecutor = Executors.newSingleThreadExecutor()
    private var position: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = NewsStorage(this)
        translator = TranslationEngine(this)
        appSettings = AppSettings(this)
        items = NewsOrdering.sort(storage.load(), appSettings.newestFirst)

        if (appSettings.keepScreenOnWhileReading) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        val requestedId = intent.getStringExtra(EXTRA_NEWS_ID)
        val requestedPosition = requestedId?.let { id ->
            items.indexOfFirst { it.id == id }.takeIf { it >= 0 }
        }
        position = (requestedPosition ?: intent.getIntExtra(EXTRA_POSITION, 0))
            .coerceIn(0, (items.size - 1).coerceAtLeast(0))
        if (items.isEmpty()) {
            finish()
            return
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(getColor(R.color.background))
            isFillViewport = true
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(18), dp(20), dp(24))
        }
        scroll.addView(content)
        setContentView(scroll)
        render()
    }

    private fun render() {
        content.removeAllViews()
        val item = items[position]
        val needsTranslation = item.translatedText.isNullOrBlank()
        val translateAutomatically = needsTranslation && appSettings.automaticTranslation

        content.addView(Button(this).apply {
            text = "بازگشت"
            isAllCaps = false
            setOnClickListener { finish() }
        }, matchWidth())

        content.addView(TextView(this).apply {
            text = "اخبار هواوی"
            textSize = 13f
            setTextColor(getColor(R.color.blue_700))
            setPadding(0, dp(18), 0, dp(6))
        })

        content.addView(TextView(this).apply {
            text = item.text.take(180)
            textSize = (appSettings.articleFontSizeSp + 7).toFloat()
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
            setPadding(0, 0, 0, dp(12))
        })

        content.addView(TextView(this).apply {
            text = formatDate(item.publishedAt)
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, 0, 0, dp(18))
        })

        val unmeteredNetwork = isUnmeteredNetwork()
        val shouldLoadImage = SettingsPolicy.shouldLoadImages(
            showImages = appSettings.showNewsImages,
            wifiOnly = appSettings.imagesOnUnmeteredNetworkOnly,
            unmeteredNetwork = unmeteredNetwork
        )
        if (shouldLoadImage && !item.imageUrl.isNullOrBlank()) {
            val image = ImageView(this).apply {
                layoutParams = matchWidth().apply { height = dp(190) }
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "تصویر خبر"
            }
            content.addView(image)
            imageExecutor.execute {
                val bitmap = runCatching {
                    URL(item.imageUrl).openConnection().apply {
                        connectTimeout = 10_000
                        readTimeout = 15_000
                    }.getInputStream().use { BitmapFactory.decodeStream(it) }
                }.getOrNull()
                if (bitmap != null && !isFinishing) runOnUiThread { image.setImageBitmap(bitmap) }
            }
        } else if (
            appSettings.showNewsImages &&
            appSettings.imagesOnUnmeteredNetworkOnly &&
            !unmeteredNetwork &&
            !item.imageUrl.isNullOrBlank()
        ) {
            content.addView(TextView(this).apply {
                text = "برای کاهش مصرف اینترنت، تصویر این خبر فقط روی شبکهٔ بدون هزینه (معمولاً Wi-Fi) بارگیری می‌شود."
                textSize = 12f
                setTextColor(getColor(R.color.text_hint))
                setPadding(0, 0, 0, dp(12))
            })
        }

        content.addView(heading("ترجمهٔ فارسی"))
        content.addView(bodyText(
            item.translatedText ?: if (translateAutomatically) {
                "ترجمهٔ این خبر در حال آماده‌سازی است…"
            } else {
                "برای ترجمهٔ این خبر، دکمهٔ زیر را بزن."
            }
        ))
        content.addView(TextView(this).apply {
            text = "ترجمه ابتدا روی دستگاه انجام می‌شود؛ در صورت فعال بودن، متن برای ترجمهٔ آنلاین ارسال می‌شود."
            textSize = 11f
            setTextColor(getColor(R.color.text_hint))
            setPadding(0, dp(6), 0, dp(4))
        })

        val translateButton = Button(this).apply {
            text = when {
                translateAutomatically -> "در حال ترجمه..."
                needsTranslation -> "ترجمهٔ خبر"
                else -> "ترجمهٔ دوباره"
            }
            isAllCaps = false
            setOnClickListener { translateCurrent(this) }
            isEnabled = !translateAutomatically
        }
        content.addView(translateButton, matchWidth())
        if (translateAutomatically) translateCurrent(translateButton)

        if (appSettings.showOriginalText) {
            content.addView(heading("متن اصلی انگلیسی"))
            content.addView(bodyText(item.text))
        }

        content.addView(Button(this).apply {
            text = "مشاهدهٔ پست اصلی در تلگرام"
            isAllCaps = false
            setOnClickListener {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.postUrl))) }
                    .onFailure { Toast.makeText(this@NewsDetailActivity, "باز کردن لینک ممکن نشد.", Toast.LENGTH_SHORT).show() }
            }
        }, matchWidth())

        val olderDirection = if (appSettings.newestFirst) 1 else -1
        val olderPosition = position + olderDirection
        val newerPosition = position - olderDirection
        val navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(20), 0, 0)
        }
        navigation.addView(Button(this).apply {
            text = "قدیمی‌تر"
            isAllCaps = false
            isEnabled = olderPosition in items.indices
            setOnClickListener {
                position = olderPosition
                render()
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        navigation.addView(View(this), LinearLayout.LayoutParams(dp(12), 1))
        navigation.addView(Button(this).apply {
            text = "جدیدتر"
            isAllCaps = false
            isEnabled = newerPosition in items.indices
            setOnClickListener {
                position = newerPosition
                render()
            }
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        content.addView(navigation, matchWidth())
    }

    private fun isUnmeteredNetwork(): Boolean {
        val connectivityManager = getSystemService(ConnectivityManager::class.java) ?: return false
        val network = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(network) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun translateCurrent(button: Button) {
        val item = items[position]
        button.isEnabled = false
        button.text = "در حال ترجمه..."
        translator.translate(item.text) { translated, error ->
            if (translated != null) {
                storage.saveTranslation(item.id, translated)
                items = NewsOrdering.sort(storage.load(), appSettings.newestFirst)
                position = items.indexOfFirst { it.id == item.id }.coerceAtLeast(0)
                render()
            } else {
                button.isEnabled = true
                button.text = "تلاش دوباره برای ترجمه"
                Toast.makeText(this, error ?: "ترجمه انجام نشد.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun heading(text: String) = TextView(this).apply {
        this.text = text
        textSize = 16f
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(getColor(R.color.text_primary))
        setPadding(0, dp(20), 0, dp(8))
    }

    private fun bodyText(text: String) = TextView(this).apply {
        this.text = text
        textSize = appSettings.articleFontSizeSp.toFloat()
        setTextColor(getColor(R.color.text_primary))
        setLineSpacing(dp(5).toFloat(), 1f)
        setPadding(dp(16), dp(15), dp(16), dp(15))
        background = getDrawable(R.drawable.empty_panel)
    }

    private fun formatDate(value: String): String {
        if (value.isBlank()) return "زمان انتشار نامشخص"
        return runCatching {
            val input = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US)
            val date = input.parse(value) ?: return@runCatching value
            SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale("fa")).format(date)
        }.getOrDefault(value)
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(8) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        translator.close()
        imageExecutor.shutdown()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_POSITION = "news_position"
        const val EXTRA_NEWS_ID = "news_id"
    }
}
