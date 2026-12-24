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
import android.graphics.drawable.ColorDrawable
import android.widget.BaseAdapter
import android.widget.Button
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
    private lateinit var updateManager: UpdateManager
    private lateinit var newsContainer: ListView
    private lateinit var newsAdapter: NewsAdapter
    private lateinit var emptyPanel: View
    private var pendingUpdate: UpdateInfo? = null
    private var updateDialog: UpdateDialog? = null
    private var refreshInProgress = false
    private var hasResumedOnce = false

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.statusBarColor = getColor(R.color.navy_950)
        window.navigationBarColor = getColor(R.color.navy_950)

        repository = NewsRepository(this)
        updateManager = UpdateManager(this)
        newsContainer = findViewById(R.id.newsContainer)
        val headerView = layoutInflater.inflate(R.layout.header_main, newsContainer, false)
        emptyPanel = headerView.findViewById(R.id.emptyPanel)
        headerView.findViewById<ImageButton>(R.id.buttonSettings).apply {
            contentDescription = "دسترسی سریع"
            setOnClickListener { showHomeMenu(this) }
        }
        newsContainer.addHeaderView(headerView, null, false)
        newsAdapter = NewsAdapter()
        newsContainer.adapter = newsAdapter

        val appSettings = AppSettings(this)

        // Read the persisted news before background scheduling so the first screen appears sooner.
        io.execute {
            val cached = repository.cached()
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
            return
        }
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
                            "اتصال به منبع خبر برقرار نشد؛ خبرهای ذخیره‌شده نمایش داده می‌شوند."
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
    }

    /**
     * ListView reuses row views while scrolling. This avoids constructing every news card
     * on each refresh or return to the home screen.
     */
    private inner class NewsAdapter : BaseAdapter() {
        private var items: List<NewsItem> = emptyList()

        fun submitList(updated: List<NewsItem>) {
            if (items == updated) return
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
                setPadding(dp(17), dp(16), dp(17), dp(16))
                background = NewsUi.surfaceCard(this@MainActivity, 20)
                elevation = dp(1).toFloat()
                isClickable = true
                isFocusable = true
            }
            val eyebrow = TextView(this@MainActivity).apply {
                text = "اخبار هواوی"
                textSize = 11f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(getColor(R.color.blue_700))
                setPadding(dp(9), dp(5), dp(9), dp(5))
                background = NewsUi.tagBackground(this@MainActivity)
            }
            card.addView(eyebrow, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ))
            val title = TextView(this@MainActivity).apply {
                textSize = 16f
                maxLines = 4
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(getColor(R.color.text_primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
                setLineSpacing(dp(3).toFloat(), 1.04f)
                setPadding(0, dp(10), 0, dp(2))
            }
            card.addView(title)
            return NewsRowHolder(card, eyebrow, title).also { card.tag = it }
        }
    }

    private data class NewsRowHolder(
        val root: LinearLayout,
        val eyebrow: TextView,
        val title: TextView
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

        val popup = PopupWindow(
            panel,
            dp(232),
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

        popup.showAsDropDown(anchor, -dp(184), dp(6))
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
            background = NewsUi.surfaceCard(this@MainActivity, 14)
            setOnClickListener { action() }
        }
        val icon = TextView(this).apply {
            text = symbol
            textSize = 17f
            gravity = Gravity.CENTER
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.blue_700))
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

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        updateDialog?.dismiss()
        updateDialog = null
        io.shutdown()
        updateManager.close()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_INSTALL_PERMISSION = 2401
        private const val REQUEST_INSTALL_APK = 2402
        private const val MENU_SETTINGS = 3001
        private const val MENU_FAVORITES = 3002
        private const val MENU_HISTORY = 3003
        private const val MENU_REFRESH = 3004
        private const val MENU_CHECK_UPDATES = 3005
    }
}
