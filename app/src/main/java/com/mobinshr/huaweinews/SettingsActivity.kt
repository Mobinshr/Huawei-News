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

        page.addView(TextView(this).apply {
            text = "رفتار خبرخوان، مصرف اینترنت، ترجمه و نحوهٔ مطالعه را از اینجا کنترل کن."
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(4))
        })

        val newsSection = section(page, "دریافت و همگام‌سازی", "زمان و شرایط دریافت خبرهای تازه.")
        addSwitchRow(
            newsSection,
            "تازه‌سازی هنگام باز شدن برنامه",
            "با ورود به صفحهٔ اصلی، منبع خبر بررسی و فهرست به‌روز شود.",
            appSettings.refreshOnOpen
        ) { appSettings.refreshOnOpen = it }

        addSwitchRow(
            newsSection,
            "همگام‌سازی خودکار در پس‌زمینه",
            "وقتی برنامه بسته است نیز خبرها دریافت شوند؛ زمان اجرا ممکن است به مدیریت باتری گوشی وابسته باشد.",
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
            text = "فاصلهٔ همگام‌سازی پس‌زمینه"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_secondary))
        })
        addChoiceSpinner(
            intervalContainer,
            SettingsPolicy.SYNC_INTERVALS.map { "تقریباً هر $it ساعت" },
            SettingsPolicy.SYNC_INTERVALS.indexOf(appSettings.syncIntervalHours).coerceAtLeast(0)
        ) { position ->
            appSettings.syncIntervalHours = SettingsPolicy.SYNC_INTERVALS[position]
            NewsSyncScheduler.apply(this)
        }
        addSwitchRow(
            intervalContainer,
            "فقط شبکهٔ بدون هزینه (معمولاً Wi-Fi)",
            "این محدودیت فقط برای همگام‌سازی خودکار پس‌زمینه است؛ دریافت دستی همچنان با شبکهٔ فعلی انجام می‌شود.",
            appSettings.syncOnUnmeteredNetwork
        ) {
            appSettings.syncOnUnmeteredNetwork = it
            NewsSyncScheduler.apply(this)
        }
        newsSection.addView(intervalContainer)
        intervalContainer.visibility = if (appSettings.automaticSync) View.VISIBLE else View.GONE
        addActionButton(newsSection, "دریافت خبرها اکنون") { refreshNews(it) }

        val listSection = section(page, "فهرست و نگهداری خبرها", "تعداد خبرهای قابل‌مشاهده و میزان نگهداری روی گوشی.")
        addChoiceRow(
            listSection,
            "تعداد خبر در صفحهٔ اصلی",
            "فقط تعداد انتخاب‌شده در فهرست اصلی نمایش داده می‌شود؛ خبرهای بیشتر همچنان در حافظه می‌مانند.",
            SettingsPolicy.NEWS_LIST_LIMITS.map { "$it خبر" },
            SettingsPolicy.NEWS_LIST_LIMITS.indexOf(appSettings.newsListLimit).coerceAtLeast(0)
        ) { position ->
            appSettings.newsListLimit = SettingsPolicy.NEWS_LIST_LIMITS[position]
            Toast.makeText(this, "تعداد خبرهای صفحهٔ اصلی تغییر کرد.", Toast.LENGTH_SHORT).show()
        }

        addChoiceRow(
            listSection,
            "سقف خبرهای ذخیره‌شده",
            "با رسیدن به سقف، خبرهای قدیمی‌تر از حافظهٔ محلی حذف می‌شوند؛ این کار فضای ذخیره‌سازی را کنترل می‌کند.",
            SettingsPolicy.SAVED_NEWS_LIMITS.map { "$it خبر" },
            SettingsPolicy.SAVED_NEWS_LIMITS.indexOf(appSettings.maxSavedNews).coerceAtLeast(0)
        ) { position ->
            appSettings.maxSavedNews = SettingsPolicy.SAVED_NEWS_LIMITS[position]
            val count = NewsStorage(this).enforceLimit()
            Toast.makeText(this, "$count خبر در حافظه باقی ماند.", Toast.LENGTH_SHORT).show()
        }

        addChoiceRow(
            listSection,
            "ترتیب نمایش خبرها",
            "ترتیب فهرست اصلی و جابه‌جایی بین خبرهای قبلی و بعدی هماهنگ خواهد بود.",
            listOf("جدیدترین اول", "قدیمی‌ترین اول"),
            if (appSettings.newestFirst) 0 else 1
        ) { position ->
            appSettings.newestFirst = position == 0
            Toast.makeText(this, "ترتیب نمایش ذخیره شد.", Toast.LENGTH_SHORT).show()
        }

        val translationSection = section(page, "ترجمه", "ترجمهٔ خبرهای انگلیسی به فارسی؛ با کنترل جداگانهٔ اینترنت و حریم خصوصی.")
        addSwitchRow(
            translationSection,
            "ترجمهٔ خودکار هنگام باز کردن خبر",
            "در حالت خاموش، ترجمه فقط با فشردن دکمهٔ «ترجمهٔ خبر» شروع می‌شود.",
            appSettings.automaticTranslation
        ) { appSettings.automaticTranslation = it }

        addSwitchRow(
            translationSection,
            "دانلود مدل ترجمه فقط با Wi-Fi",
            "حالت پیشنهادی و پیش‌فرض. اگر خاموش شود، دانلود اولیهٔ مدل می‌تواند از اینترنت سیم‌کارت استفاده کند.",
            appSettings.translationModelWifiOnly
        ) { appSettings.translationModelWifiOnly = it }

        addSwitchRow(
            translationSection,
            "ترجمهٔ آنلاین جایگزین (MyMemory)",
            "فقط در صورت شکست ترجمهٔ روی دستگاه، متن خبر برای ترجمه به یک سرویس بیرونی ارسال می‌شود. فعال‌سازی نیازمند تأیید توست.",
            appSettings.onlineTranslationFallback
        ) { setOnlineTranslationFallback(it) }

        val readingSection = section(page, "مطالعه و نمایش", "چیدمان محتوای خبر در صفحهٔ جزئیات.")
        addChoiceRow(
            readingSection,
            "اندازهٔ متن خبر",
            "اندازهٔ عنوان و متن اصلی یا ترجمه را تغییر می‌دهد؛ تغییر در خبر بعدی اعمال می‌شود.",
            SettingsPolicy.ARTICLE_FONT_SIZES.map { "$it sp" },
            SettingsPolicy.ARTICLE_FONT_SIZES.indexOf(appSettings.articleFontSizeSp).coerceAtLeast(0)
        ) { position ->
            appSettings.articleFontSizeSp = SettingsPolicy.ARTICLE_FONT_SIZES[position]
        }

        addSwitchRow(
            readingSection,
            "نمایش متن اصلی انگلیسی",
            "متن اصلی را زیر ترجمهٔ فارسی نگه می‌دارد تا بتوانی با منبع مقایسه کنی.",
            appSettings.showOriginalText
        ) { appSettings.showOriginalText = it }

        addSwitchRow(
            readingSection,
            "روشن ماندن صفحه هنگام مطالعه",
            "تا وقتی صفحهٔ جزئیات خبر باز است، نمایشگر خاموش نمی‌شود.",
            appSettings.keepScreenOnWhileReading
        ) { appSettings.keepScreenOnWhileReading = it }

        val mediaSection = section(page, "تصاویر و مصرف اینترنت", "تصاویر فقط در صفحهٔ جزئیات خبر بارگیری می‌شوند.")
        val imageNetworkContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(4), 0, 0)
        }
        addSwitchRow(
            mediaSection,
            "نمایش تصاویر خبر",
            "با خاموش‌کردن این گزینه هیچ تصویر خبری در صفحهٔ جزئیات بارگیری نمی‌شود.",
            appSettings.showNewsImages
        ) {
            appSettings.showNewsImages = it
            imageNetworkContainer.visibility = if (it) View.VISIBLE else View.GONE
        }

        addSwitchRow(
            imageNetworkContainer,
            "بارگیری تصویر فقط روی شبکهٔ بدون هزینه",
            "برای کاهش مصرف اینترنت سیم‌کارت؛ هنگام اتصال به شبکهٔ هزینه‌دار تصویر نمایش داده نمی‌شود.",
            appSettings.imagesOnUnmeteredNetworkOnly
        ) { appSettings.imagesOnUnmeteredNetworkOnly = it }
        mediaSection.addView(imageNetworkContainer)
        imageNetworkContainer.visibility = if (appSettings.showNewsImages) View.VISIBLE else View.GONE

        val updateSection = section(
            page,
            "به‌روزرسانی برنامه",
            "نسخهٔ نصب‌شده: " + BuildConfig.VERSION_NAME
        )
        addSwitchRow(
            updateSection,
            "بررسی خودکار نسخهٔ جدید",
            "هنگام باز شدن برنامه، آخرین انتشار پایدار GitHub بررسی شود؛ نصب همیشه با تأیید خودت انجام می‌شود.",
            appSettings.automaticUpdateCheck
        ) { appSettings.automaticUpdateCheck = it }
        addActionButton(updateSection, "بررسی به‌روزرسانی اکنون") { checkForUpdates(it) }

        val sourceSection = section(page, "منبع خبر", "منبع فعلی دریافت خبرها")
        sourceSection.addView(TextView(this).apply {
            text = "@HuaweiCentral"
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.blue_700))
            setPadding(0, dp(2), 0, dp(8))
        })
        addActionButton(sourceSection, "باز کردن کانال اصلی در تلگرام") { openChannel() }

        val storage = NewsStorage(this)
        val storageSummary = storage.load().size.toString() +
            " خبر از حداکثر " + appSettings.maxSavedNews + " خبر ذخیره شده است.\n" +
            "حجم تقریبی متن خبرها و ترجمه‌های محلی: " +
            formatBytes(storage.storedDataSizeBytes()) +
            " (بدون احتساب مدل ترجمه)"
        val storageSection = section(page, "حافظه و پاک‌سازی", storageSummary)
        addActionButton(storageSection, "پاک کردن ترجمه‌های ذخیره‌شده") { confirmClearTranslations() }
        addActionButton(storageSection, "پاک کردن همهٔ خبرهای ذخیره‌شده") { confirmClearNews() }

        val maintenanceSection = section(
            page,
            "بازنشانی تنظیمات",
            "فقط ترجیحات برنامه به حالت اولیه برمی‌گردند؛ خبرهای ذخیره‌شده و ترجمه‌ها حذف نمی‌شوند."
        )
        addActionButton(maintenanceSection, "بازنشانی همهٔ تنظیمات") { confirmResetSettings() }

        val aboutSection = section(
            page,
            "درباره و حریم خصوصی",
            "اخبار هواوی · نسخهٔ " + BuildConfig.VERSION_NAME
        )
        aboutSection.addView(TextView(this).apply {
            text = "این برنامه مستقل و غیررسمی است و تأیید یا وابستگی رسمی به هواوی ندارد. خبرها از پیش‌نمایش عمومی تلگرام دریافت می‌شوند. تشخیص زبان روی دستگاه انجام می‌شود. مدل ترجمهٔ آفلاین هنگام نیاز دانلود می‌شود. ترجمهٔ آنلاین MyMemory به‌طور پیش‌فرض خاموش است و فقط پس از فعال‌سازی و تأیید دستی، متن خبر برای سرویس بیرونی ارسال می‌شود."
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setLineSpacing(dp(3).toFloat(), 1f)
        })
    }

    private fun setOnlineTranslationFallback(enabled: Boolean) {
        if (!enabled) {
            appSettings.onlineTranslationFallback = false
            return
        }
        AlertDialog.Builder(this)
            .setTitle("فعال‌سازی ترجمهٔ آنلاین")
            .setMessage("در صورت در دسترس نبودن ترجمهٔ روی دستگاه، متن خبر برای ترجمه به سرویس بیرونی MyMemory فرستاده می‌شود. با فعال‌سازی، این ارسال را می‌پذیری؟")
            .setNegativeButton("فعلاً نه") { _, _ -> recreate() }
            .setPositiveButton("فعال‌سازی") { _, _ ->
                appSettings.onlineTranslationFallback = true
                Toast.makeText(this, "ترجمهٔ آنلاین فعال شد.", Toast.LENGTH_SHORT).show()
            }
            .setCancelable(false)
            .show()
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes بایت"
            bytes < 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
            else -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun addChoiceRow(
        parent: LinearLayout,
        title: String,
        subtitle: String,
        options: List<String>,
        selectedIndex: Int,
        onSelected: (Int) -> Unit
    ) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(8), 0, dp(8))
        }
        container.addView(TextView(this).apply {
            text = title
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(getColor(R.color.text_primary))
        })
        container.addView(TextView(this).apply {
            text = subtitle
            textSize = 11f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(3), 0, dp(2))
        })
        addChoiceSpinner(container, options, selectedIndex, onSelected)
        parent.addView(container)
        parent.addView(View(this).apply {
            setBackgroundColor(getColor(R.color.outline))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
    }

    private fun addChoiceSpinner(
        parent: LinearLayout,
        options: List<String>,
        selectedIndex: Int,
        onSelected: (Int) -> Unit
    ) {
        val spinner = Spinner(this)
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, options).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
        spinner.adapter = adapter
        spinner.setSelection(selectedIndex.coerceIn(options.indices))
        var currentSelection = selectedIndex
        spinner.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                if (position == currentSelection) return
                currentSelection = position
                onSelected(position)
            }
        }
        parent.addView(spinner, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ))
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
        val toggle = Switch(this).apply {
            isChecked = checked
            buttonTintList = ColorStateList.valueOf(getColor(R.color.blue_700))
            setOnCheckedChangeListener { _, value -> onChanged(value) }
        }
        row.addView(toggle, LinearLayout.LayoutParams(dp(58), dp(48)))
        row.addView(textColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.isClickable = true
        row.isFocusable = true
        row.setOnClickListener { toggle.toggle() }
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

    private fun confirmClearTranslations() {
        AlertDialog.Builder(this)
            .setTitle("پاک کردن ترجمه‌ها")
            .setMessage("فقط ترجمه‌های فارسی ذخیره‌شده پاک شوند؛ خود خبرها باقی می‌مانند. با بازکردن خبر ممکن است ترجمه دوباره انجام شود.")
            .setNegativeButton("انصراف", null)
            .setPositiveButton("پاک کن") { _, _ ->
                NewsStorage(this).clearTranslations()
                Toast.makeText(this, "ترجمه‌های ذخیره‌شده پاک شدند.", Toast.LENGTH_SHORT).show()
                recreate()
            }
            .show()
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

    private fun confirmResetSettings() {
        AlertDialog.Builder(this)
            .setTitle("بازنشانی تنظیمات")
            .setMessage("همهٔ گزینه‌ها به حالت اولیه برگردند؟ خبرهای ذخیره‌شده حذف نمی‌شوند.")
            .setNegativeButton("انصراف", null)
            .setPositiveButton("بازنشانی") { _, _ ->
                appSettings.resetToDefaults()
                NewsSyncScheduler.apply(this)
                Toast.makeText(this, "تنظیمات به حالت اولیه برگشتند.", Toast.LENGTH_SHORT).show()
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
