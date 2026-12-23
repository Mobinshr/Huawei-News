package com.mobinshr.huaweinews

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.util.concurrent.Executors

class SettingsActivity : Activity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var appSettings: AppSettings
    private lateinit var updateManager: UpdateManager
    private lateinit var intervalContainer: LinearLayout
    private var pendingUpdate: UpdateInfo? = null
    private var progressDialog: AlertDialog? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = getColor(R.color.navy_950)
        window.navigationBarColor = getColor(R.color.navy_950)

        appSettings = AppSettings(this)
        updateManager = UpdateManager(this)
        buildSettingsPage()
    }

    private fun buildSettingsPage() {
        val scroll = android.widget.ScrollView(this).apply {
            setBackgroundColor(getColor(R.color.background))
            isFillViewport = true
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(28))
        }
        scroll.addView(page)
        setContentView(scroll)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        toolbar.addView(TextView(this).apply {
            text = "تنظیمات"
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        toolbar.addView(makeButton("بازگشت") { finish() }, LinearLayout.LayoutParams(dp(104), dp(46)))
        page.addView(toolbar)

        val newsSection = section(page, "دریافت خبرها", "نحوهٔ تازه‌سازی و دریافت خودکار خبرها را مدیریت کن.")
        addSwitchRow(
            newsSection,
            "تازه‌سازی هنگام باز شدن برنامه",
            "با ورود به صفحهٔ خبرها، خبرهای تازه دریافت شوند.",
            appSettings.refreshOnOpen
        ) { appSettings.refreshOnOpen = it }

        addSwitchRow(
            newsSection,
            "همگام‌سازی خودکار پس‌زمینه",
            "حتی وقتی برنامه باز نیست، خبرها تازه شوند؛ محدودیت باتری EMUI ممکن است زمان اجرا را عقب بیندازد.",
            appSettings.automaticSync
        ) {
            appSettings.automaticSync = it
            NewsSyncScheduler.apply(this)
            intervalContainer.visibility = if (it) View.VISIBLE else View.GONE
        }

        intervalContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(8), 0, dp(4))
        }
        intervalContainer.addView(TextView(this).apply {
            text = "فاصلهٔ همگام‌سازی"
            textSize = 13f
            setTextColor(getColor(R.color.text_secondary))
        })
        val intervals = AppSettings.SYNC_INTERVALS
        val spinner = Spinner(this)
        val adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_item,
            intervals.map { "تقریباً هر " + it + " ساعت" }
        ).also { it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item) }
        spinner.adapter = adapter
        spinner.setSelection(intervals.indexOf(appSettings.syncIntervalHours).coerceAtLeast(0))
        var firstSelection = true
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (firstSelection) {
                    firstSelection = false
                    return
                }
                appSettings.syncIntervalHours = intervals[position]
                NewsSyncScheduler.apply(this@SettingsActivity)
            }
        }
        intervalContainer.addView(spinner, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(50)
        ))
        newsSection.addView(intervalContainer)
        intervalContainer.visibility = if (appSettings.automaticSync) View.VISIBLE else View.GONE

        addActionButton(newsSection, "تازه‌سازی خبرها اکنون") { refreshNews(it) }

        val translationSection = section(page, "ترجمه", "ترجمهٔ خبرها را مطابق نیازت تنظیم کن.")
        addSwitchRow(
            translationSection,
            "ترجمهٔ خودکار هنگام باز کردن خبر",
            "اگر خاموش باشد، ترجمه فقط با زدن دکمهٔ ترجمه انجام می‌شود.",
            appSettings.automaticTranslation
        ) { appSettings.automaticTranslation = it }

        addSwitchRow(
            translationSection,
            "استفاده از ترجمهٔ آنلاین جایگزین",
            "فقط با روشن‌کردن این گزینه، متن خبر به سرویس MyMemory فرستاده می‌شود؛ این گزینه به‌طور پیش‌فرض خاموش است.",
            appSettings.onlineTranslationFallback
        ) { appSettings.onlineTranslationFallback = it }

        val updateSection = section(
            page,
            "به‌روزرسانی برنامه",
            "نسخهٔ نصب‌شده: " + BuildConfig.VERSION_NAME
        )
        addSwitchRow(
            updateSection,
            "بررسی خودکار نسخهٔ جدید",
            "هنگام باز شدن برنامه، انتشارهای پایدار GitHub بررسی شوند.",
            appSettings.automaticUpdateCheck
        ) { appSettings.automaticUpdateCheck = it }
        addActionButton(updateSection, "بررسی به‌روزرسانی اکنون") { checkForUpdates(it) }

        val sourceSection = section(page, "منبع خبر", "کانال عمومی Huawei Central")
        sourceSection.addView(TextView(this).apply {
            text = "@HuaweiCentral"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.blue_700))
            setPadding(0, dp(2), 0, dp(8))
        })
        addActionButton(sourceSection, "باز کردن کانال اصلی") { openChannel() }

        val storageSection = section(
            page,
            "حافظهٔ برنامه",
            NewsStorage(this).load().size.toString() + " خبر به‌صورت محلی نگهداری می‌شود."
        )
        addActionButton(storageSection, "پاک کردن خبرهای ذخیره‌شده") { confirmClearNews() }

        val aboutSection = section(
            page,
            "دربارهٔ برنامه",
            "اخبار هواوی · نسخهٔ " + BuildConfig.VERSION_NAME
        )
        aboutSection.addView(TextView(this).apply {
            text = "این برنامه مستقل و غیررسمی و برای استفادهٔ شخصی ساخته شده است و وابستگی یا تأیید رسمی از طرف هواوی ندارد. خبرها از پیش‌نمایش عمومی تلگرام دریافت می‌شوند. تشخیص زبان روی دستگاه انجام می‌شود. ترجمهٔ آنلاین به‌طور پیش‌فرض خاموش است و فقط با فعال‌کردن دستی، متن خبر به MyMemory ارسال می‌شود."
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setLineSpacing(dp(3).toFloat(), 1f)
        })
    }

    private fun section(parent: LinearLayout, title: String, subtitle: String): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(getColor(R.color.surface))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), getColor(R.color.outline))
            }
        }
        card.addView(TextView(this).apply {
            text = title
            textSize = 17f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
        })
        card.addView(TextView(this).apply {
            text = subtitle
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(5), 0, dp(8))
        })
        parent.addView(card, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(14)
        })
        return card
    }

    private fun addSwitchRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        checked: Boolean,
        onChanged: (Boolean) -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        val textColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        textColumn.addView(TextView(this).apply {
            text = title
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
        })
        textColumn.addView(TextView(this).apply {
            text = subtitle
            textSize = 11f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(3), 0, 0)
        })
        row.addView(Switch(this).apply {
            isChecked = checked
            buttonTintList = ColorStateList.valueOf(getColor(R.color.blue_700))
            setOnCheckedChangeListener { _, value -> onChanged(value) }
        }, LinearLayout.LayoutParams(dp(58), dp(48)))
        row.addView(textColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        parent.addView(row)
        parent.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.outline))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
    }

    private fun addActionButton(parent: LinearLayout, title: String, action: (Button) -> Unit) {
        val button = makeButton(title) { }
        button.setOnClickListener { action(button) }
        parent.addView(button, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { topMargin = dp(8) })
    }

    private fun makeButton(title: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = title
            isAllCaps = false
            textSize = 13f
            setTextColor(getColor(R.color.white))
            backgroundTintList = ColorStateList.valueOf(getColor(R.color.blue_700))
            setOnClickListener { action() }
        }
    }

    private fun refreshNews(button: Button) {
        button.isEnabled = false
        button.text = "در حال دریافت..."
        io.execute {
            try {
                val items = NewsRepository(this).refresh()
                runOnUiThread {
                    button.isEnabled = true
                    button.text = "تازه‌سازی خبرها اکنون"
                    Toast.makeText(
                        this,
                        "بررسی خبرها انجام شد؛ " + items.size + " خبر در فهرست موجود است.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    button.isEnabled = true
                    button.text = "تازه‌سازی خبرها اکنون"
                    Toast.makeText(
                        this,
                        error.message ?: "دریافت خبر ناموفق بود. اتصال اینترنت را بررسی کن.",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun checkForUpdates(button: Button) {
        button.isEnabled = false
        button.text = "در حال بررسی..."
        updateManager.checkForUpdate { update, error ->
            button.isEnabled = true
            button.text = "بررسی به‌روزرسانی اکنون"
            when {
                update != null -> showUpdateDialog(update)
                error != null -> Toast.makeText(this, error, Toast.LENGTH_LONG).show()
                else -> Toast.makeText(this, "برنامه به‌روز است.", Toast.LENGTH_SHORT).show()
            }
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
            startActivityForResult(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")),
                REQUEST_INSTALL_PERMISSION
            )
        } else {
            downloadUpdate(update)
        }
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
            File(cacheDir, "updates/${UpdateManager.APK_ASSET_NAME}").delete()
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
            startActivityForResult(Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_RETURN_RESULT, true)
            }, REQUEST_INSTALL_APK)
        } catch (_: Exception) {
            apk.delete()
            Toast.makeText(this, "باز کردن نصب‌کنندهٔ اندروید ممکن نشد؛ فایل موقت پاک شد.", Toast.LENGTH_LONG).show()
        }
    }

    private fun openChannel() {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(NewsSource.CHANNEL_URL)))
        }.onFailure {
            Toast.makeText(this, R.string.no_browser_found, Toast.LENGTH_SHORT).show()
        }
    }

    private fun confirmClearNews() {
        AlertDialog.Builder(this)
            .setTitle("پاک کردن خبرها")
            .setMessage("همهٔ خبرهای ذخیره‌شده و ترجمه‌های محلی پاک شوند؟")
            .setNegativeButton("انصراف", null)
            .setPositiveButton("پاک کن") { _, _ ->
                NewsStorage(this).clear()
                Toast.makeText(this, "خبرهای ذخیره‌شده پاک شدند.", Toast.LENGTH_SHORT).show()
                recreate()
            }
            .show()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        io.shutdown()
        updateManager.close()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_INSTALL_PERMISSION = 2402
        private const val REQUEST_INSTALL_APK = 2403
    }
}
