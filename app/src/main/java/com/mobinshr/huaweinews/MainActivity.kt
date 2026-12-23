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
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var repository: NewsRepository
    private lateinit var storage: NewsStorage
    private lateinit var updateManager: UpdateManager
    private lateinit var newsContainer: LinearLayout
    private lateinit var emptyPanel: View
    private lateinit var refreshButton: Button
    private var pendingUpdate: UpdateInfo? = null
    private var progressDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        window.statusBarColor = getColor(R.color.navy_950)
        window.navigationBarColor = getColor(R.color.navy_950)

        repository = NewsRepository(this)
        storage = NewsStorage(this)
        updateManager = UpdateManager(this)
        newsContainer = findViewById(R.id.newsContainer)
        emptyPanel = findViewById(R.id.emptyPanel)
        refreshButton = findViewById(R.id.buttonRefresh)

        findViewById<Button>(R.id.buttonOpenChannel).setOnClickListener { openChannel() }
        refreshButton.setOnClickListener { refreshNews(showResult = true) }
        findViewById<Button>(R.id.buttonCheckUpdates).setOnClickListener { checkForUpdates(showNoUpdate = true) }

        renderNews(repository.cached())
        schedulePeriodicSync()
        refreshNews(showResult = false)
        checkForUpdates(showNoUpdate = false)
    }

    private fun schedulePeriodicSync() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<NewsSyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "huawei-news-periodic-sync",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    private fun refreshNews(showResult: Boolean) {
        refreshButton.isEnabled = false
        refreshButton.text = "در حال دریافت..."
        io.execute {
            try {
                val items = repository.refresh()
                runOnUiThread {
                    renderNews(items)
                    refreshButton.isEnabled = true
                    refreshButton.text = getString(R.string.refresh)
                    if (showResult) Toast.makeText(this, "خبرها به‌روزرسانی شدند.", Toast.LENGTH_SHORT).show()
                }
            } catch (_: Exception) {
                runOnUiThread {
                    refreshButton.isEnabled = true
                    refreshButton.text = getString(R.string.refresh)
                    if (showResult || repository.cached().isEmpty()) {
                        Toast.makeText(this, "دریافت خبر ناموفق بود. اتصال اینترنت را بررسی کن.", Toast.LENGTH_LONG).show()
                    }
                    renderNews(repository.cached())
                }
            }
        }
    }

    private fun renderNews(items: List<NewsItem>) {
        newsContainer.removeAllViews()
        emptyPanel.visibility = if (items.isEmpty()) View.VISIBLE else View.GONE
        items.take(30).forEachIndexed { index, item ->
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

    private fun checkForUpdates(showNoUpdate: Boolean) {
        val button = findViewById<Button>(R.id.buttonCheckUpdates)
        button.isEnabled = false
        updateManager.checkForUpdate { update, error ->
            button.isEnabled = true
            when {
                update != null -> showUpdateDialog(update)
                showNoUpdate && error != null -> Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                showNoUpdate -> Toast.makeText(this, "برنامه به‌روز است.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun showUpdateDialog(update: UpdateInfo) {
        val notes = update.releaseNotes.takeIf { it.isNotBlank() } ?: "بهبود عملکرد و رفع اشکال‌ها"
        AlertDialog.Builder(this)
            .setTitle("نسخهٔ جدید ${update.version} آماده است")
            .setMessage("$notes\n\nبرای نصب، تأیید نهایی را در پنجرهٔ نصب اندروید انجام بده.")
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
        }
    }

    private fun downloadUpdate(update: UpdateInfo) {
        val progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            isIndeterminate = true
        }
        progressDialog = AlertDialog.Builder(this)
            .setTitle("دریافت نسخهٔ ${update.version}")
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
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "باز کردن نصب‌کنندهٔ اندروید ممکن نشد.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openChannel() {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(NewsSource.CHANNEL_URL)))
        }.onFailure {
            Toast.makeText(this, R.string.no_browser_found, Toast.LENGTH_SHORT).show()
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
    }
}
