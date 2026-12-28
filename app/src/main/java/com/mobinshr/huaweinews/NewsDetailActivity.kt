package com.mobinshr.huaweinews

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.BufferedInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.Future
import androidx.appcompat.app.AppCompatActivity

class NewsDetailActivity : AppCompatActivity() {
    private var items: List<NewsItem> = emptyList()
    private lateinit var storage: NewsStorage
    private lateinit var userLibrary: UserLibrary
    private lateinit var translator: TranslationEngine
    private lateinit var appSettings: AppSettings
    private lateinit var content: LinearLayout
    private val imageExecutor = Executors.newSingleThreadExecutor()
    private var imageLoadTask: Future<*>? = null
    private var imageLoadGeneration = 0
    private var imageLoadUrl: String? = null
    private var activeImageView: ImageView? = null
    private var loadedImageUrl: String? = null
    private var loadedImage: Bitmap? = null
    private var position: Int = 0
    private var lastRecordedNewsId: String? = null
    private val translationsInProgress = mutableSetOf<String>()
    private val translationErrors = mutableMapOf<String, String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
        super.onCreate(savedInstanceState)
        NewsUi.configureSystemBars(this)
        storage = NewsStorage(this)
        userLibrary = UserLibrary(this)
        translator = TranslationEngine(this)
        appSettings = AppSettings(this)

        if (appSettings.keepScreenOnWhileReading) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        val scroll = ScrollView(this).apply {
            setBackgroundColor(AppTheme.backgroundColor(this@NewsDetailActivity))
            isFillViewport = true
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(18), dp(20), dp(24))
        }
        content.addView(TextView(this).apply {
            text = "در حال بارگذاری خبر..."
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(36), 0, dp(36))
        })
        scroll.addView(content)
        setContentView(scroll)
        NewsUi.applySystemBarInsets(scroll, includeHorizontal = true)

        val requestedId = intent.getStringExtra(EXTRA_NEWS_ID)
        val requestedPosition = intent.getIntExtra(EXTRA_POSITION, 0)
        // Reading the JSON cache can involve hundreds of records; keep parsing off the UI thread.
        imageExecutor.execute {
            val loadedItems = NewsOrdering.sort(storage.load(), appSettings.newestFirst)
            val requestedIdPosition = requestedId?.let { id ->
                loadedItems.indexOfFirst { it.id == id }.takeIf { it >= 0 }
            }
            val selectedPosition = (requestedIdPosition ?: requestedPosition)
                .coerceIn(0, (loadedItems.size - 1).coerceAtLeast(0))
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (loadedItems.isEmpty()) {
                    finish()
                    return@runOnUiThread
                }
                items = loadedItems
                position = selectedPosition
                render()
            }
        }
    }

    private fun render() {
        content.removeAllViews()
        val item = items[position]
        if (lastRecordedNewsId != item.id) {
            userLibrary.recordRead(item.id)
            lastRecordedNewsId = item.id
        }

        // Compact RTL toolbar: favorite on the right, back arrow on the left.
        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        val favoriteButton = ImageButton(this).apply {
            scaleType = ImageView.ScaleType.CENTER
            setPadding(dp(11), dp(11), dp(11), dp(11))
            isClickable = true
            isFocusable = true
            setOnClickListener {
                styleFavoriteButton(this, userLibrary.toggleFavorite(item.id))
            }
        }
        styleFavoriteButton(favoriteButton, userLibrary.isFavorite(item.id))
        actions.addView(favoriteButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        actions.addView(View(this), LinearLayout.LayoutParams(0, dp(1), 1f))
        actions.addView(createBackIconButton(), LinearLayout.LayoutParams(dp(48), dp(48)))
        content.addView(actions, matchWidth())

        content.addView(TextView(this).apply {
            text = "خبر هواوی"
            NewsUi.styleTag(this)
            setPadding(dp(10), dp(6), dp(10), dp(6))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(14)
            bottomMargin = dp(4)
        })

        NewsDateFormatter.format(item.publishedAt)?.let { publishedAt ->
            content.addView(TextView(this).apply {
                text = publishedAt
                NewsUi.styleSupportingText(this, 12f)
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                textDirection = View.TEXT_DIRECTION_RTL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(dp(2), 0, 0, dp(10))
                contentDescription = "تاریخ و ساعت انتشار"
            }, matchWidth())
        }

        val imageNetworkIsUnmetered = if (appSettings.imagesOnUnmeteredOnly) {
            NetworkPolicy.isCurrentNetworkUnmetered(this)
        } else {
            false
        }
        val canLoadImages = NetworkRules.canLoadImages(
            imagesEnabled = appSettings.showNewsImages,
            onlyOnUnmetered = appSettings.imagesOnUnmeteredOnly,
            isUnmetered = imageNetworkIsUnmetered
        )
        val imageUrl = item.imageUrl?.takeIf { canLoadImages && it.isNotBlank() }
        if (imageUrl != null) {
            val image = ImageView(this).apply {
                layoutParams = matchWidth().apply { height = dp(190) }
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = "تصویر خبر"
                background = NewsUi.surfaceCard(this@NewsDetailActivity, 18)
                clipToOutline = true
                elevation = dp(1).toFloat()
            }
            content.addView(image)
            activeImageView = image

            if (loadedImageUrl == imageUrl && loadedImage != null) {
                image.setImageBitmap(loadedImage)
            } else if (imageLoadUrl != imageUrl) {
                imageLoadTask?.cancel(true)
                loadedImage?.recycle()
                loadedImage = null
                loadedImageUrl = null
                imageLoadGeneration += 1
                val generation = imageLoadGeneration
                imageLoadUrl = imageUrl
                imageLoadTask = imageExecutor.submit {
                    val bitmap = runCatching { decodeNewsImage(imageUrl) }.getOrNull()
                    runOnUiThread {
                        if (!isFinishing && !isDestroyed &&
                            generation == imageLoadGeneration && imageLoadUrl == imageUrl &&
                            bitmap != null
                        ) {
                            loadedImage = bitmap
                            loadedImageUrl = imageUrl
                            activeImageView?.setImageBitmap(bitmap)
                        } else {
                            bitmap?.recycle()
                            if (generation == imageLoadGeneration && bitmap == null) {
                                imageLoadUrl = null
                            }
                        }
                    }
                }
            }
        } else {
            imageLoadGeneration += 1
            imageLoadTask?.cancel(true)
            imageLoadTask = null
            imageLoadUrl = null
            activeImageView = null
            loadedImage?.recycle()
            loadedImage = null
            loadedImageUrl = null
        }

        val translated = NewsDisplayText.cleanForReading(item.translatedText.orEmpty())
        if (translated.isNotEmpty()) {
            content.addView(bodyText(translated), matchWidth())
        } else {
            val status = bodyText(translationErrors[item.id] ?: "در حال ترجمهٔ خبر...")
            status.gravity = Gravity.CENTER
            content.addView(status, matchWidth())

            if (translationErrors.containsKey(item.id)) {
                content.addView(Button(this).apply {
                    text = "تلاش دوباره"
                    NewsUi.styleButton(this, primary = true)
                    setOnClickListener {
                        translationErrors.remove(item.id)
                        render()
                    }
                }, matchWidth())
            } else if (translationsInProgress.add(item.id)) {
                translator.translate(item.text) { result, _ ->
                    if (isFinishing || isDestroyed) return@translate
                    translationsInProgress.remove(item.id)
                    if (!result.isNullOrBlank()) {
                        storage.saveTranslation(item.id, result)
                        items = items.map { current ->
                            if (current.id == item.id) current.copy(translatedText = result) else current
                        }
                        translationErrors.remove(item.id)
                    } else {
                        // Never expose source text or raw provider errors in the reader.
                        translationErrors[item.id] = "برای دیدن ترجمه، مدل فارسی را از تنظیمات دانلود کن یا ترجمهٔ آنلاین جایگزین را فعال کن."
                    }
                    if (items.getOrNull(position)?.id == item.id) render()
                }
            }
        }
    }

    private fun toolButtonBackground(fillColor: Int): RippleDrawable {
        val shape = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(16).toFloat()
            setColor(fillColor)
            setStroke(dp(1), AppTheme.outlineColor(this@NewsDetailActivity))
        }
        return RippleDrawable(
            ColorStateList.valueOf(Color.argb(34, 255, 255, 255)),
            shape,
            null
        )
    }

    private fun styleFavoriteButton(button: ImageButton, selected: Boolean) {
        val fill = when {
            selected && AppTheme.isOled(this) -> Color.rgb(42, 42, 42)
            selected -> AppTheme.accentColor(this)
            else -> AppTheme.surfaceColor(this)
        }
        button.setImageResource(
            if (selected) R.drawable.ic_star_filled else R.drawable.ic_star_outline
        )
        button.imageTintList = ColorStateList.valueOf(
            if (selected) Color.WHITE else AppTheme.accentColor(this)
        )
        button.background = toolButtonBackground(fill)
        button.contentDescription = if (selected) {
            "حذف از نشان‌شده‌ها"
        } else {
            "افزودن به نشان‌شده‌ها"
        }
        button.isSelected = selected
        button.elevation = dp(2).toFloat()
    }

    private fun createBackIconButton(): ImageButton = ImageButton(this).apply {
        setImageResource(R.drawable.ic_arrow_back)
        imageTintList = ColorStateList.valueOf(AppTheme.accentColor(this@NewsDetailActivity))
        scaleType = ImageView.ScaleType.CENTER
        setPadding(dp(11), dp(11), dp(11), dp(11))
        contentDescription = "بازگشت"
        background = toolButtonBackground(AppTheme.accentSoftColor(this@NewsDetailActivity))
        isClickable = true
        isFocusable = true
        elevation = dp(2).toFloat()
        setOnClickListener { finish() }
    }

    private fun bodyText(text: String) = TextView(this).apply {
        this.text = text
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        textDirection = View.TEXT_DIRECTION_RTL
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
        gravity = Gravity.TOP or Gravity.START
        textSize = appSettings.articleFontSizeSp.toFloat()
        setTextColor(getColor(R.color.text_primary))
        setLineSpacing(dp(5).toFloat(), 1f)
        setPadding(dp(20), dp(20), dp(20), dp(20))
        background = NewsUi.surfaceCard(this@NewsDetailActivity, 22)
        setTextIsSelectable(true)
    }

    /**
     * Telegram thumbnails can be much larger than the visible article image.
     * Bound the compressed response and decode only near the on-screen resolution.
     */
    private fun decodeNewsImage(imageUrl: String): Bitmap? {
        val connection = URL(imageUrl).openConnection()
        connection.connectTimeout = 10_000
        connection.readTimeout = 15_000
        try {
            val input = BufferedInputStream(connection.getInputStream(), 16 * 1024)
            input.use { stream ->
                // Image dimensions are stored near the beginning of common JPEG, PNG and WebP files.
                stream.mark(MAX_IMAGE_HEADER_BYTES)
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeStream(stream, null, bounds)
                stream.reset()
                if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

                val targetWidth = (resources.displayMetrics.widthPixels - dp(40)).coerceAtLeast(dp(160))
                val targetHeight = dp(190)
                var sampleSize = 1
                while (
                    bounds.outWidth / (sampleSize * 2) >= targetWidth &&
                    bounds.outHeight / (sampleSize * 2) >= targetHeight
                ) {
                    sampleSize *= 2
                }

                val options = BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                }
                return BitmapFactory.decodeStream(stream, null, options)
            }
        } finally {
            (connection as? HttpURLConnection)?.disconnect()
        }
    }

    private fun matchWidth() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT,
        LinearLayout.LayoutParams.WRAP_CONTENT
    ).apply { bottomMargin = dp(8) }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        imageLoadGeneration += 1
        imageLoadTask?.cancel(true)
        imageExecutor.shutdownNow()
        loadedImage?.recycle()
        loadedImage = null
        activeImageView = null
        translator.close()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_POSITION = "news_position"
        const val EXTRA_NEWS_ID = "news_id"
        private const val MENU_COPY_SELECTED = 7101
        private const val MENU_TRANSLATE_SELECTED = 7102
        private const val MAX_SELECTED_TRANSLATION_CHARS = 1800
        private const val MAX_IMAGE_HEADER_BYTES = 1024 * 1024
    }
}
