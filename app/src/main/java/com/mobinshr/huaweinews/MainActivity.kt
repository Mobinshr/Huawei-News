package com.mobinshr.huaweinews

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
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
    private lateinit var newsContainer: LinearLayout
    private lateinit var emptyPanel: View
    private var pendingUpdate: UpdateInfo? = null
    private var progressDialog: AlertDialog? = null
    private var refreshInProgress = false

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.statusBarColor = getColor(R.color.navy_950)
        window.navigationBarColor = getColor(R.color.navy_950)

        repository = NewsRepository(this)
        updateManager = UpdateManager(this)
        newsContainer = findViewById(R.id.newsContainer)
        emptyPanel = findViewById(R.id.emptyPanel)

        findViewById<Button>(R.id.buttonSettings).setOnClickListener {
            startActivity(Intent(this, SettingsActivity::class.java))
        }
        findViewById<Button>(R.id.buttonFavorites).setOnClickListener {
            startActivity(Intent(this, LibraryActivity::class.java)
                .putExtra(LibraryActivity.EXTRA_MODE, LibraryActivity.MODE_FAVORITES))
        }
        findViewById<Button>(R.id.buttonHistory).setOnClickListener {
            startActivity(Intent(this, LibraryActivity::class.java)
                .putExtra(LibraryActivity.EXTRA_MODE, LibraryActivity.MODE_HISTORY))
        }

        renderNews(repository.cached())
        NewsSyncScheduler.apply(this)

        val appSettings = AppSettings(this)
        if (appSettings.refreshOnOpen) refreshNews()
        if (appSettings.automaticUpdateCheck) checkForUpdates()
    }

    override fun onResume() {
        super.onResume()
        if (::repository.isInitialized) {
            renderNews(repository.cached())
            NewsSyncScheduler.apply(this)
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
                    renderNews(items)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    refreshInProgress = false
                    renderNews(repository.cached())
                    val message = if (repository.cached().isEmpty()) {
                        "دریافت خبر ناموفق بود. اتصال اینترنت را بررسی کن یا از تنظیمات دوباره تلاش کن."
                    } else {
                        "اتصال به منبع خبر برقرار نشد؛ خبرهای ذخیره‌شده نمایش داده می‌شوند."
                    }
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun renderNews(items: List<NewsItem>) {
        newsContainer.removeAllViews()
        emptyPanel.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        val settings = AppSettings(this)
        val orderedItems = NewsOrdering.sort(items, settings.newestFirst)
        orderedItems.take(settings.homeNewsLimit).forEachIndexed { index, item ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(16), dp(14), dp(16), dp(14))
                background = getDrawable(R.drawable.empty_panel)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    startActivity(
                        Intent(this@MainActivity, NewsDetailActivity::class.java)
                            .putExtra(NewsDetailActivity.EXTRA_NEWS_ID, item.id)
                            .putExtra(NewsDetailActivity.EXTRA_POSITION, index)
                    )
                }
            }
            card.addView(TextView(this).apply {
                text = item.text.take(125) + if (item.text.length > 125) "…" else ""
                textSize = 15f
                setTextColor(getColor(R.color.text_primary))
                setTypeface(null, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(this).apply {
                text = item.translatedText?.take(145) ?: "برای خواندن متن کامل و ترجمه، باز کن"
                textSize = 13f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(7), 0, dp(7))
            })
            card.addView(TextView(this).apply {
                text = item.publishedAt.ifBlank { "@HuaweiCentral" }
                textSize = 11f
                setTextColor(getColor(R.color.blue_700))
            })
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            newsContainer.addView(card, params)
        }
    }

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
