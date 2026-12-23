package com.mobinshr.huaweinews

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.ProgressBar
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
    private var progressDialog: AlertDialog? = null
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
        headerView.findViewById<Button>(R.id.buttonSettings).apply {
            NewsUi.styleButton(this, primary = false)
            text = "⚙"
            textSize = 19f
            setPadding(0, 0, 0, 0)
            contentDescription = "تنظیمات"
            setOnClickListener { startActivity(Intent(this@MainActivity, SettingsActivity::class.java)) }
        }
        headerView.findViewById<Button>(R.id.buttonFavorites).apply {
            NewsUi.styleButton(this, primary = false)
            setOnClickListener {
                startActivity(Intent(this@MainActivity, LibraryActivity::class.java)
                    .putExtra(LibraryActivity.EXTRA_MODE, LibraryActivity.MODE_FAVORITES))
            }
        }
        headerView.findViewById<Button>(R.id.buttonHistory).apply {
            NewsUi.styleButton(this, primary = false)
            setOnClickListener {
                startActivity(Intent(this@MainActivity, LibraryActivity::class.java)
                    .putExtra(LibraryActivity.EXTRA_MODE, LibraryActivity.MODE_HISTORY))
            }
        }
        headerView.findViewById<Button>(R.id.buttonRefresh).apply {
            NewsUi.styleButton(this, primary = true)
            setOnClickListener { refreshNews() }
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
            holder.title.text = item.text.take(220) + if (item.text.length > 220) "…" else ""
            holder.subtitle.text = item.translatedText?.take(170)
                ?: "ترجمهٔ فارسی هنوز آماده نیست؛ برای خواندن خبر باز کن."
            holder.publishedAt.text = "انتشار · " + item.publishedAt.ifBlank { "زمان نامشخص" }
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
            val source = TextView(this@MainActivity).apply {
                text = "HUAWEI CENTRAL"
                textSize = 10f
                letterSpacing = 0.08f
                setTextColor(getColor(R.color.blue_700))
                setTypeface(null, android.graphics.Typeface.BOLD)
            }
            val title = TextView(this@MainActivity).apply {
                textSize = 16f
                maxLines = 3
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(getColor(R.color.text_primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
                setLineSpacing(dp(2).toFloat(), 1f)
                setPadding(0, dp(9), 0, dp(6))
            }
            val subtitle = TextView(this@MainActivity).apply {
                textSize = 13f
                maxLines = 2
                ellipsize = android.text.TextUtils.TruncateAt.END
                setTextColor(getColor(R.color.text_secondary))
                setLineSpacing(dp(2).toFloat(), 1f)
            }
            val publishedAt = TextView(this@MainActivity).apply {
                textSize = 11f
                setTextColor(getColor(R.color.blue_700))
                setPadding(0, dp(11), 0, 0)
            }
            card.addView(source)
            card.addView(title)
            card.addView(subtitle)
            card.addView(publishedAt)
            return NewsRowHolder(card, title, subtitle, publishedAt).also { card.tag = it }
        }
    }

    private data class NewsRowHolder(
        val root: LinearLayout,
        val title: TextView,
        val subtitle: TextView,
        val publishedAt: TextView
    )

    private fun checkForUpdates() {
        updateManager.checkForUpdate { update, _ ->
            if (update != null && !isFinishing) showUpdateDialog(update)
        }
    }

    private fun showUpdateDialog(update: UpdateInfo) {
        val notes = update.releaseNotes.takeIf { it.isNotBlank() } ?: "بهبود عملکرد و رفع اشکال‌ها"
        AlertDialog.Builder(this)
            .setTitle("نسخهٔ جدید " + update.version + " آماده است")
            .setMessage(notes + "\n\nبرای نصب، تأیید نهایی را در پنجرهٔ نصب اندروید انجام بده.")
            .setNegativeButton("بعداً", null)
            .setPositiveButton("دانلود و نصب") { _, _ -> requestInstallPermissionOrDownload(update) }
            .show()
    }

    private fun requestInstallPermissionOrDownload(update: UpdateInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            pendingUpdate = update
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
                Toast.makeText(this, "اجازهٔ نصب از این برنامه داده نشد.", Toast.LENGTH_LONG).show()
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
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
        }
        progressDialog = AlertDialog.Builder(this)
            .setTitle("دریافت نسخهٔ " + update.version)
            .setView(progress)
            .setCancelable(false)
            .create()
        progressDialog?.show()

        updateManager.downloadAndVerify(
            update,
            onProgress = { value ->
                progress.isIndeterminate = false
                progress.progress = value
            },
            callback = { apk, error ->
                progressDialog?.dismiss()
                progressDialog = null
                if (apk == null) {
                    Toast.makeText(this, error ?: "دانلود به‌روزرسانی ناموفق بود.", Toast.LENGTH_LONG).show()
                } else {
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
        } catch (_: Exception) {
            apk.delete()
            Toast.makeText(this, "باز کردن نصب‌کنندهٔ اندروید ممکن نشد؛ فایل موقت پاک شد.", Toast.LENGTH_LONG).show()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        io.shutdown()
        updateManager.close()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_INSTALL_PERMISSION = 2401
        private const val REQUEST_INSTALL_APK = 2402
    }
}
