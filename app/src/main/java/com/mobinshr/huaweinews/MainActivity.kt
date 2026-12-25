package com.mobinshr.huaweinews

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.view.Gravity
import android.graphics.Color
import android.graphics.Rect
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.widget.BaseAdapter
import android.widget.ImageButton
import android.widget.PopupWindow
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.appcompat.app.AppCompatActivity
import java.io.File
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var repository: NewsRepository
    private lateinit var userLibrary: UserLibrary
    private lateinit var updateManager: UpdateManager
    private lateinit var newsContainer: ListView
    private lateinit var newsAdapter: NewsAdapter
    private lateinit var emptyPanel: View
    private var pendingUpdate: UpdateInfo? = null
    private var updateDialog: UpdateDialog? = null
    private var refreshInProgress = false
    private var hasResumedOnce = false
    private var displayedAccentPalette = AppSettings.ACCENT_PINK
    private var displayedThemeMode = AppSettings.THEME_SYSTEM
    private var previewTranslator: TranslationEngine? = null
    private var previewModelCheckInProgress = false
    private var previewModelUnavailable = false
    private var previewTranslationGeneration = 0
    private var previewTranslationsStarted = 0
    private val previewTranslationAttempts = mutableSetOf<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        NewsUi.configureSystemBars(this)

        repository = NewsRepository(this)
        userLibrary = UserLibrary(this)
        updateManager = UpdateManager(this)
        newsContainer = findViewById(R.id.newsContainer)
        newsContainer.setBackgroundColor(AppTheme.backgroundColor(this))
        NewsUi.applySystemBarInsets(newsContainer, includeHorizontal = true)
        val headerView = layoutInflater.inflate(R.layout.header_main, newsContainer, false)
        emptyPanel = headerView.findViewById(R.id.emptyPanel)
        emptyPanel.background = NewsUi.surfaceCard(this, 20)
        headerView.findViewById<TextView>(R.id.emptyIcon).apply {
            background = NewsUi.menuIconBackground(this@MainActivity)
            setTextColor(AppTheme.accentColor(this@MainActivity))
        }
        headerView.findViewById<ImageButton>(R.id.buttonSettings).apply {
            contentDescription = "دسترسی سریع"
            background = AppTheme.accentBadgeBackground(this@MainActivity)
            setOnClickListener { showHomeMenu(this) }
        }
        newsContainer.addHeaderView(headerView, null, false)
        newsAdapter = NewsAdapter()
        newsContainer.adapter = newsAdapter

        val appSettings = AppSettings(this)

        // Read the persisted news before background scheduling so the first screen appears sooner.
        io.execute {
            val cached = repository.cached()
            userLibrary.initializeReadState(cached.map { it.id })
            runOnUiThread {
                if (!isFinishing && !isDestroyed) renderNews(cached)
            }
        }
        io.execute { NewsSyncScheduler.apply(applicationContext) }
        if (appSettings.refreshOnOpen) refreshNews()
        if (appSettings.automaticUpdateCheck) checkForUpdates()
    }

    override fun onResume() {
        super.onResume()
        if (!hasResumedOnce) {
            hasResumedOnce = true
            val initialSettings = AppSettings(this)
            displayedAccentPalette = initialSettings.accentPalette
            displayedThemeMode = initialSettings.themeMode
            return
        }
        val currentSettings = AppSettings(this)
        if (displayedAccentPalette != currentSettings.accentPalette ||
            displayedThemeMode != currentSettings.themeMode
        ) {
            displayedAccentPalette = currentSettings.accentPalette
            displayedThemeMode = currentSettings.themeMode
            AppTheme.apply(this)
            recreate()
            return
        }
        // Recreate the checker after returning from settings so model deletions are observed.
        previewTranslationGeneration++
        previewTranslator?.close()
        previewTranslator = null
        previewModelCheckInProgress = false
        previewModelUnavailable = false
        previewTranslationsStarted = 0
        if (::repository.isInitialized) {
            io.execute {
                val cached = repository.cached()
                runOnUiThread {
                    if (!isFinishing && !isDestroyed) renderNews(cached)
                }
            }
        }
    }

    private fun refreshNews() {
        if (refreshInProgress) return
        refreshInProgress = true
        io.execute {
            try {
                val items = repository.refresh()
                runOnUiThread {
                    refreshInProgress = false
                    if (!isFinishing && !isDestroyed) renderNews(items)
                }
            } catch (_: Exception) {
                val cached = repository.cached()
                runOnUiThread {
                    refreshInProgress = false
                    if (!isFinishing && !isDestroyed) {
                        renderNews(cached)
                        val message = if (cached.isEmpty()) {
                            "دریافت خبر ناموفق بود. اتصال اینترنت را بررسی کن یا از تنظیمات دوباره تلاش کن."
                        } else {
                            "دریافت خبرها ممکن نشد؛ خبرهای ذخیره‌شده نمایش داده می‌شوند."
                        }
                        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                    }
                }
            }
        }
    }

    private fun renderNews(items: List<NewsItem>) {
        val settings = AppSettings(this)
        val visibleItems = NewsOrdering.sort(items, settings.newestFirst)
            .take(settings.homeNewsLimit)
        emptyPanel.visibility = if (visibleItems.isEmpty()) View.VISIBLE else View.GONE
        newsAdapter.submitList(visibleItems)
        prepareFeedTranslations(visibleItems)
    }

    /**
     * ListView reuses row views while scrolling. This avoids constructing every news card
     * on each refresh or return to the home screen.
     */
    private inner class NewsAdapter : BaseAdapter() {
        private var items: List<NewsItem> = emptyList()

        fun submitList(updated: List<NewsItem>) {
            // Read/unread state can change while the article data itself remains identical.
            items = updated.toList()
            notifyDataSetChanged()
        }

        override fun getCount(): Int = items.size

        override fun getItem(position: Int): NewsItem = items[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val holder = if (convertView == null) {
                createRowHolder()
            } else {
                (convertView.tag as? NewsRowHolder) ?: createRowHolder()
            }
            val item = getItem(position)
            holder.title.text = NewsDisplayText.preview(item, 220)
            holder.unreadDot.visibility = if (userLibrary.isRead(item.id)) View.GONE else View.VISIBLE
            val publishedAt = NewsDateFormatter.format(item.publishedAt)
            holder.publishedAt.text = publishedAt.orEmpty()
            holder.publishedAt.visibility = if (publishedAt == null) View.GONE else View.VISIBLE
            holder.root.setOnClickListener {
                startActivity(
                    Intent(this@MainActivity, NewsDetailActivity::class.java)
                        .putExtra(NewsDetailActivity.EXTRA_NEWS_ID, item.id)
                        .putExtra(NewsDetailActivity.EXTRA_POSITION, position)
                )
            }
            return holder.root
        }

        private fun createRowHolder(): NewsRowHolder {
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(18), dp(18), dp(18), dp(18))
                background = NewsUi.clickableCardBackground(this@MainActivity, 22)
                elevation = dp(1).toFloat()
                isClickable = true
                isFocusable = true
            }
            val headlineRow = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                gravity = Gravity.TOP
            }
            val unreadDot = View(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(Color.WHITE)
                    setStroke(dp(1), Color.GRAY)
                }
                contentDescription = "خبر خوانده‌نشده"
            }
            headlineRow.addView(unreadDot, LinearLayout.LayoutParams(dp(8), dp(8)).apply {
                topMargin = dp(7)
                marginEnd = dp(9)
            })
            val title = TextView(this@MainActivity).apply {
                NewsUi.styleNewsHeadline(this, 16f)
                setPadding(0, 0, 0, 0)
            }
            headlineRow.addView(title, LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f
            ))
            card.addView(headlineRow)
            val publishedAt = TextView(this@MainActivity).apply {
                NewsUi.styleSupportingText(this, 12f)
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                textDirection = View.TEXT_DIRECTION_RTL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(0, dp(6), 0, 0)
                contentDescription = "تاریخ و ساعت انتشار"
            }
            card.addView(publishedAt)
            return NewsRowHolder(card, title, publishedAt, unreadDot).also { card.tag = it }
        }
    }

    private data class NewsRowHolder(
        val root: LinearLayout,
        val title: TextView,
        val publishedAt: TextView,
        val unreadDot: View
    )

    private fun showHomeMenu(anchor: View) {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(12), dp(12), dp(12), dp(12))
            background = NewsUi.popupPanel(this@MainActivity)
        }

        panel.addView(TextView(this).apply {
            text = "دسترسی سریع"
            textSize = 15f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
            setPadding(dp(4), dp(2), dp(4), dp(2))
        })
        panel.addView(TextView(this).apply {
            text = "بخش موردنظرت را انتخاب کن"
            textSize = 11f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(dp(4), dp(3), dp(4), dp(9))
        })

        val visibleFrame = Rect()
        anchor.rootView.getWindowVisibleDisplayFrame(visibleFrame)
        val horizontalMargin = dp(8)
        val popupWidth = dp(232).coerceAtMost(
            (visibleFrame.width() - horizontalMargin * 2).coerceAtLeast(dp(180))
        )
        val popup = PopupWindow(
            panel,
            popupWidth,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            true
        ).apply {
            isOutsideTouchable = true
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            elevation = dp(14).toFloat()
        }

        addMenuAction(panel, "تنظیمات", "⚙") {
            popup.dismiss()
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        addMenuAction(panel, "نشان‌شده‌ها", "★") {
            popup.dismiss()
            openLibrary(LibraryActivity.MODE_FAVORITES)
        }
        addMenuAction(panel, "تاریخچهٔ مطالعه", "◷") {
            popup.dismiss()
            openLibrary(LibraryActivity.MODE_HISTORY)
        }
        addMenuAction(panel, "تازه‌سازی خبرها", "↻") {
            popup.dismiss()
            refreshNews()
        }
        addMenuAction(panel, "بررسی به‌روزرسانی", "⇧") {
            popup.dismiss()
            checkForUpdates(showInformation = true)
        }

        val anchorLocation = IntArray(2)
        anchor.getLocationOnScreen(anchorLocation)
        val preferredLeft = if (anchor.layoutDirection == View.LAYOUT_DIRECTION_RTL) {
            anchorLocation[0]
        } else {
            anchorLocation[0] + anchor.width - popupWidth
        }
        val minimumLeft = visibleFrame.left + horizontalMargin
        val maximumLeft = (visibleFrame.right - popupWidth - horizontalMargin).coerceAtLeast(minimumLeft)
        val safeLeft = preferredLeft.coerceIn(minimumLeft, maximumLeft)
        popup.showAsDropDown(anchor, safeLeft - anchorLocation[0], dp(6))
    }

    private fun addMenuAction(
        parent: LinearLayout,
        title: String,
        symbol: String,
        action: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            isClickable = true
            isFocusable = true
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = NewsUi.menuRowBackground(this@MainActivity)
            setOnClickListener { action() }
        }
        val icon = TextView(this).apply {
            text = symbol
            textSize = 17f
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(AppTheme.accentColor(this@MainActivity))
            background = NewsUi.menuIconBackground(this@MainActivity)
        }
        row.addView(icon, LinearLayout.LayoutParams(dp(38), dp(38)))
        row.addView(TextView(this).apply {
            text = title
            textSize = 13f
            setTextColor(getColor(R.color.text_primary))
            setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(dp(11), 0, dp(4), 0)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { topMargin = dp(4) })
    }

    private fun openLibrary(mode: String) {
        startActivity(
            Intent(this, LibraryActivity::class.java)
                .putExtra(LibraryActivity.EXTRA_MODE, mode)
        )
    }

    private fun checkForUpdates(showInformation: Boolean = false) {
        updateManager.checkForUpdate { update, error ->
            if (isFinishing || isDestroyed) return@checkForUpdate
            when {
                update != null -> showUpdateDialog(update)
                showInformation && error != null ->
                    Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                showInformation ->
                    Toast.makeText(this, "برنامه به‌روز است.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showUpdateDialog(update: UpdateInfo) {
        updateDialog?.dismiss()
        val dialog = UpdateDialog(this, update) {
            requestInstallPermissionOrDownload(update)
        }
        updateDialog = dialog
        dialog.setOnDismissListener {
            if (updateDialog === dialog) updateDialog = null
        }
        dialog.show()
    }

    private fun ensureUpdateDialog(update: UpdateInfo): UpdateDialog {
        val active = updateDialog
        if (active != null && active.isShowing) return active
        val dialog = UpdateDialog(this, update) {
            requestInstallPermissionOrDownload(update)
        }
        updateDialog = dialog
        dialog.setOnDismissListener {
            if (updateDialog === dialog) updateDialog = null
        }
        dialog.show()
        return dialog
    }

    private fun requestInstallPermissionOrDownload(update: UpdateInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingUpdate = update
            ensureUpdateDialog(update).showPermissionRequired()
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            startActivityForResult(intent, REQUEST_INSTALL_PERMISSION)
            return
        }
        downloadUpdate(update)
    }

    @Deprecated("Deprecated by Android; retained for API 29 compatibility.")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_INSTALL_PERMISSION) {
            val update = pendingUpdate
            pendingUpdate = null
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || packageManager.canRequestPackageInstalls()) {
                if (update != null) downloadUpdate(update)
            } else {
                val message = "اجازهٔ نصب از این برنامه داده نشد."
                updateDialog?.showFailure(message)
                Toast.makeText(this, message, Toast.LENGTH_LONG).show()
            }
        } else if (requestCode == REQUEST_INSTALL_APK) {
            File(cacheDir, "updates/" + UpdateManager.APK_ASSET_NAME).delete()
            val message = if (resultCode == Activity.RESULT_OK) {
                "به‌روزرسانی با موفقیت نصب شد."
            } else {
                "نصب انجام نشد؛ فایل موقت پاک شد."
            }
            Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        }
    }

    private fun downloadUpdate(update: UpdateInfo) {
        val dialog = ensureUpdateDialog(update)
        dialog.showDownloading()

        updateManager.downloadAndVerify(
            update,
            onProgress = { value ->
                if (!isFinishing && !isDestroyed) dialog.updateProgress(value)
            },
            callback = { apk, error ->
                if (isFinishing || isDestroyed) {
                    apk?.delete()
                    return@downloadAndVerify
                }
                if (apk == null) {
                    val message = error ?: "دانلود به‌روزرسانی ناموفق بود."
                    dialog.showFailure(message)
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                } else {
                    dialog.showDownloadComplete()
                    installApk(apk)
                }
            }
        )
    }

    private fun installApk(apk: File) {
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            val intent = Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_RETURN_RESULT, true)
            }
            startActivityForResult(intent, REQUEST_INSTALL_APK)
            updateDialog?.dismiss()
            updateDialog = null
        } catch (_: Exception) {
            apk.delete()
            updateDialog?.showFailure("باز کردن نصب‌کنندهٔ اندروید ممکن نشد؛ فایل موقت پاک شد.")
            Toast.makeText(this, "باز کردن نصب‌کنندهٔ اندروید ممکن نشد؛ فایل موقت پاک شد.", Toast.LENGTH_LONG).show()
        }
    }


    /**
     * Prepare a few visible Persian previews in the background when the user has
     * already downloaded the offline model. This never downloads a model or sends
     * article text to an online service by itself.
     */
    private fun prepareFeedTranslations(items: List<NewsItem>) {
        val settings = AppSettings(this)
        if (!settings.automaticTranslation || previewModelUnavailable || previewModelCheckInProgress) return

        val remainingBudget = (MAX_PREVIEW_TRANSLATIONS_PER_SESSION - previewTranslationsStarted)
            .coerceAtLeast(0)
        if (remainingBudget == 0) return
        val pending = items.filter {
            it.translatedText.isNullOrBlank() && it.id !in previewTranslationAttempts
        }.take(remainingBudget)
        if (pending.isEmpty()) return

        previewModelCheckInProgress = true
        val engine = previewTranslator ?: TranslationEngine(applicationContext).also {
            previewTranslator = it
        }
        val generation = previewTranslationGeneration
        engine.isPersianModelDownloaded { downloaded ->
            if (generation != previewTranslationGeneration) return@isPersianModelDownloaded
            previewModelCheckInProgress = false
            if (isFinishing || isDestroyed) return@isPersianModelDownloaded
            if (!downloaded) {
                previewModelUnavailable = true
                return@isPersianModelDownloaded
            }

            if (!AppSettings(this).automaticTranslation) return@isPersianModelDownloaded
            val batch = pending.take(
                (MAX_PREVIEW_TRANSLATIONS_PER_SESSION - previewTranslationsStarted).coerceAtLeast(0)
            )
            if (batch.isEmpty()) return@isPersianModelDownloaded
            previewTranslationsStarted += batch.size
            batch.forEach { item ->
                previewTranslationAttempts.add(item.id)
                engine.translate(item.text, allowOnlineFallback = false) { translated, _ ->
                    if (generation != previewTranslationGeneration) return@translate
                    if (isFinishing || isDestroyed) return@translate
                    if (!translated.isNullOrBlank()) {
                        NewsStorage(applicationContext).saveTranslation(item.id, translated)
                        renderNews(repository.cached())
                    } else {
                        previewTranslationAttempts.remove(item.id)
                    }
                }
            }
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        updateDialog?.dismiss()
        updateDialog = null
        io.shutdown()
        previewTranslationGeneration++
        previewTranslator?.close()
        previewTranslator = null
        updateManager.close()
        super.onDestroy()
    }

    companion object {
        private const val MAX_PREVIEW_TRANSLATIONS_PER_SESSION = 5
        private const val REQUEST_INSTALL_PERMISSION = 2401
        private const val REQUEST_INSTALL_APK = 2402
    }
}
