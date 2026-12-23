package com.mobinshr.huaweinews

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.ClipData
import android.content.ClipboardManager
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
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
import androidx.appcompat.app.AppCompatActivity

class NewsDetailActivity : AppCompatActivity() {
    private lateinit var items: List<NewsItem>
    private lateinit var storage: NewsStorage
    private lateinit var translator: TranslationEngine
    private lateinit var appSettings: AppSettings
    private lateinit var content: LinearLayout
    private val imageExecutor = Executors.newSingleThreadExecutor()
    private var position: Int = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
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
        UserLibrary(this).recordRead(item.id)
        val needsTranslation = item.translatedText.isNullOrBlank()
        val translateAutomatically = needsTranslation && appSettings.automaticTranslation

        val actions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
        }
        actions.addView(Button(this).apply {
            text = "بازگشت"
            isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        actions.addView(Button(this).apply {
            text = if (UserLibrary(this@NewsDetailActivity).isFavorite(item.id)) "★ نشان‌شده" else "☆ نشان‌کردن"
            isAllCaps = false
            setOnClickListener {
                val added = UserLibrary(this@NewsDetailActivity).toggleFavorite(item.id)
                text = if (added) "★ نشان‌شده" else "☆ نشان‌کردن"
                Toast.makeText(
                    this@NewsDetailActivity,
                    if (added) "خبر به نشان‌شده‌ها اضافه شد." else "خبر از نشان‌شده‌ها حذف شد.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        actions.addView(Button(this).apply {
            text = "اشتراک‌گذاری"
            isAllCaps = false
            setOnClickListener { shareCurrentNews(item) }
        }, LinearLayout.LayoutParams(0, dp(46), 1f))
        content.addView(actions, matchWidth())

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
        if (canLoadImages && !item.imageUrl.isNullOrBlank()) {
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
            content.addView(bodyText(item.text, allowSelectionTranslation = true))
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

    private fun bodyText(text: String, allowSelectionTranslation: Boolean = false) = TextView(this).apply {
        this.text = text
        textSize = appSettings.articleFontSizeSp.toFloat()
        setTextColor(getColor(R.color.text_primary))
        setLineSpacing(dp(5).toFloat(), 1f)
        setPadding(dp(16), dp(15), dp(16), dp(15))
        background = getDrawable(R.drawable.empty_panel)
        if (allowSelectionTranslation) {
            setTextIsSelectable(true)
            setCustomSelectionActionModeCallback(object : ActionMode.Callback {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    menu.add(0, MENU_COPY_SELECTED, 0, "کپی متن")
                    menu.add(0, MENU_TRANSLATE_SELECTED, 1, "ترجمهٔ متن انتخاب‌شده")
                    return true
                }

                override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

                override fun onActionItemClicked(mode: ActionMode, menuItem: MenuItem): Boolean {
                    val start = selectionStart.coerceAtLeast(0)
                    val end = selectionEnd.coerceAtLeast(0)
                    val selected = text.toString().substring(
                        minOf(start, end).coerceAtMost(text.length),
                        maxOf(start, end).coerceAtMost(text.length)
                    ).trim()
                    mode.finish()
                    if (selected.isBlank()) return true
                    when (menuItem.itemId) {
                        MENU_COPY_SELECTED -> {
                            val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                            clipboard.setPrimaryClip(ClipData.newPlainText("Huawei News", selected))
                            Toast.makeText(this@NewsDetailActivity, "متن کپی شد.", Toast.LENGTH_SHORT).show()
                        }
                        MENU_TRANSLATE_SELECTED -> translateSelectedText(selected)
                    }
                    return true
                }

                override fun onDestroyActionMode(mode: ActionMode) = Unit
            })
        }
    }

    private fun shareCurrentNews(item: NewsItem) {
        val shareText = buildString {
            append(item.text)
            if (!item.translatedText.isNullOrBlank()) {
                append("\n\nترجمهٔ فارسی:\n")
                append(item.translatedText)
            }
            append("\n\n")
            append(item.postUrl)
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "خبر هواوی")
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        startActivity(Intent.createChooser(intent, "اشتراک‌گذاری خبر"))
    }

    private fun translateSelectedText(selected: String) {
        val text = selected.trim().take(MAX_SELECTED_TRANSLATION_CHARS)
        if (text.isBlank()) return
        val progress = android.app.ProgressDialog(this).apply {
            setMessage("در حال ترجمهٔ متن انتخاب‌شده...")
            setCancelable(false)
            show()
        }
        translator.translate(text) { translated, error ->
            progress.dismiss()
            if (isFinishing || isDestroyed) return@translate
            if (translated.isNullOrBlank()) {
                Toast.makeText(this, error ?: "ترجمهٔ متن انتخاب‌شده انجام نشد.", Toast.LENGTH_LONG).show()
            } else {
                AlertDialog.Builder(this)
                    .setTitle("ترجمهٔ متن انتخاب‌شده")
                    .setMessage(translated)
                    .setNegativeButton("بستن", null)
                    .setPositiveButton("کپی ترجمه") { _, _ ->
                        val clipboard = getSystemService(CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("ترجمهٔ Huawei News", translated))
                        Toast.makeText(this, "ترجمه کپی شد.", Toast.LENGTH_SHORT).show()
                    }
                    .show()
            }
        }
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
        private const val MENU_COPY_SELECTED = 7101
        private const val MENU_TRANSLATE_SELECTED = 7102
        private const val MAX_SELECTED_TRANSLATION_CHARS = 1800
    }
}
