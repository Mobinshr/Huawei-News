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
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.nio.charset.StandardCharsets
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import java.io.File
import java.util.concurrent.Executors

class SettingsActivity : AppCompatActivity() {
    private val io = Executors.newSingleThreadExecutor()
    private lateinit var appSettings: AppSettings
    private lateinit var updateManager: UpdateManager
    private lateinit var intervalContainer: LinearLayout
    private var pendingUpdate: UpdateInfo? = null
    private var updateDialog: UpdateDialog? = null
    private lateinit var translationModelStatusText: TextView
    private lateinit var translationModelProgress: ProgressBar
    private lateinit var downloadTranslationModelButton: Button
    private lateinit var deleteTranslationModelButton: Button
    private var translationModelBusy = false
    private var translationModelError: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
        super.onCreate(savedInstanceState)
        NewsUi.configureSystemBars(this)

        appSettings = AppSettings(this)
        updateManager = UpdateManager(this)
        buildSettingsPage()
    }

    override fun onResume() {
        super.onResume()
        if (::translationModelStatusText.isInitialized) refreshTranslationModelStatus()
    }

    private fun buildSettingsPage() {
        val scroll = android.widget.ScrollView(this).apply {
            setBackgroundColor(AppTheme.backgroundColor(this@SettingsActivity))
            isFillViewport = true
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(14), dp(18), dp(30))
        }
        scroll.addView(page)
        setContentView(scroll)
        NewsUi.applySystemBarInsets(scroll, includeHorizontal = true)

        val toolbar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val titleColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        titleColumn.addView(TextView(this).apply {
            text = "تنظیمات"
            NewsUi.stylePageTitle(this, 24f)
        })
        titleColumn.addView(TextView(this).apply {
            text = "شخصی‌سازی تجربهٔ خبرخوان"
            NewsUi.styleSupportingText(this, 12f)
            setPadding(0, dp(3), 0, 0)
        })
        toolbar.addView(titleColumn, LinearLayout.LayoutParams(0, dp(58), 1f))
        val backButton = makeButton("بازگشت") { finish() }
        NewsUi.styleButton(backButton, primary = false)
        toolbar.addView(backButton, LinearLayout.LayoutParams(dp(104), dp(46)))
        page.addView(toolbar)

        val newsSection = section(page, "دریافت خبرها", "نحوهٔ تازه‌سازی، مرتب‌سازی و نگهداری خبرها را مدیریت کن.")
        addSwitchRow(
            newsSection,
            "تازه‌سازی هنگام باز شدن برنامه",
            "با ورود به صفحهٔ خبرها، خبرهای تازه دریافت شوند.",
            appSettings.refreshOnOpen
        ) { appSettings.refreshOnOpen = it }

        addSwitchRow(
            newsSection,
            "همگام‌سازی خودکار پس‌زمینه",
            "حتی وقتی برنامه باز نیست خبرها تازه شوند؛ محدودیت باتری EMUI ممکن است زمان اجرا را عقب بیندازد.",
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
        addChoiceSpinner(
            intervalContainer,
            AppSettings.SYNC_INTERVALS.map { "تقریباً هر $it ساعت" },
            AppSettings.SYNC_INTERVALS.indexOf(appSettings.syncIntervalHours).coerceAtLeast(0)
        ) { position ->
            appSettings.syncIntervalHours = AppSettings.SYNC_INTERVALS[position]
            NewsSyncScheduler.apply(this)
        }
        addSwitchRow(
            intervalContainer,
            "فقط اتصال غیرمصرفی (معمولاً Wi-Fi)",
            "همگام‌سازی فقط روی شبکه‌ای اجرا می‌شود که اندروید آن را بدون هزینه تشخیص دهد؛ این الزاماً به معنی Wi-Fi نیست.",
            appSettings.syncOnUnmeteredNetwork
        ) {
            appSettings.syncOnUnmeteredNetwork = it
            NewsSyncScheduler.apply(this)
        }
        newsSection.addView(intervalContainer)
        intervalContainer.visibility = if (appSettings.automaticSync) View.VISIBLE else View.GONE

        addChoiceRow(
            newsSection,
            "تعداد خبرهای صفحهٔ اصلی",
            "فقط تعداد کارت‌های قابل‌مشاهده در صفحهٔ اصلی تغییر می‌کند؛ خبرهای ذخیره‌شده حذف نمی‌شوند.",
            AppSettings.HOME_NEWS_LIMITS.map { "$it خبر" },
            AppSettings.HOME_NEWS_LIMITS.indexOf(appSettings.homeNewsLimit).coerceAtLeast(0)
        ) { position ->
            appSettings.homeNewsLimit = AppSettings.HOME_NEWS_LIMITS[position]
            Toast.makeText(this, "تعداد خبرهای صفحهٔ اصلی ذخیره شد.", Toast.LENGTH_SHORT).show()
        }

        addChoiceRow(
            newsSection,
            "ترتیب نمایش خبرها",
            "این ترتیب در فهرست اصلی و جابه‌جایی بین خبرها یکسان اعمال می‌شود.",
            listOf("جدیدترین اول", "قدیمی‌ترین اول"),
            if (appSettings.newestFirst) 0 else 1
        ) { position ->
            appSettings.newestFirst = position == 0
            Toast.makeText(this, "ترتیب نمایش ذخیره شد.", Toast.LENGTH_SHORT).show()
        }

        addActionButton(newsSection, "تازه‌سازی خبرها اکنون") { refreshNews(it) }

        val translationSection = section(
            page,
            "ترجمه",
            "هنگام باز کردن هر خبر، ترجمهٔ فارسی به‌صورت خودکار نمایش داده می‌شود. مدل آفلاین را جداگانه دانلود کن؛ ترجمهٔ آنلاین جایگزین اختیاری است."
        )
        translationModelStatusText = TextView(this).apply {
            text = "در حال بررسی وضعیت مدل ترجمه..."
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(8), 0, dp(4))
        }
        translationSection.addView(translationModelStatusText)
        addSwitchRow(
            translationSection,
            "آماده‌سازی ترجمه در صفحهٔ اصلی",
            "فقط وقتی مدل فارسی از قبل دانلود شده باشد، چند خبر تازه در پس‌زمینه ترجمه می‌شوند؛ دانلود مدل یا ارسال متن به اینترنت انجام نمی‌شود.",
            appSettings.automaticTranslation
        ) { appSettings.automaticTranslation = it }

        translationModelProgress = ProgressBar(this).apply {
            isIndeterminate = true
            visibility = View.GONE
        }
        translationSection.addView(translationModelProgress, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(4)
        ).apply { topMargin = dp(4); bottomMargin = dp(4) })

        downloadTranslationModelButton = addActionButton(
            translationSection,
            "دانلود مدل فارسی آفلاین (حدود ۳۰ مگابایت)"
        ) { downloadTranslationModel(it) }
        deleteTranslationModelButton = addActionButton(
            translationSection,
            "حذف مدل دانلودشده"
        ) { confirmDeleteTranslationModel() }
        deleteTranslationModelButton.visibility = View.GONE
        refreshTranslationModelStatus()

        val onlineTranslationNetworkContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(2), 0, dp(4))
        }
        addSwitchRow(
            translationSection,
            "استفاده از ترجمهٔ آنلاین جایگزین",
            "در صورت شکست ترجمهٔ روی دستگاه، متن خبر برای ترجمه به MyMemory ارسال می‌شود. این گزینه به‌طور پیش‌فرض خاموش است.",
            appSettings.onlineTranslationFallback
        ) { enabled ->
            setOnlineTranslationFallback(enabled, onlineTranslationNetworkContainer)
        }
        addSwitchRow(
            onlineTranslationNetworkContainer,
            "فقط روی اتصال غیرمصرفی",
            "برای جلوگیری از ارسال متن خبر از طریق اینترنت سیم‌کارت؛ شبکهٔ فعال باید از دید اندروید بدون هزینه باشد.",
            appSettings.onlineTranslationUnmeteredOnly
        ) { appSettings.onlineTranslationUnmeteredOnly = it }
        translationSection.addView(onlineTranslationNetworkContainer)
        onlineTranslationNetworkContainer.visibility =
            if (appSettings.onlineTranslationFallback) View.VISIBLE else View.GONE

        val dataSection = section(page, "تصاویر و مصرف اینترنت", "کنترل دریافت تصاویر و محدودکردن مصرف داده.")
        val imageNetworkContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(2), 0, dp(4))
        }
        addSwitchRow(
            dataSection,
            "نمایش تصاویر خبر",
            "تصویر خبر در صفحهٔ جزئیات بارگیری شود.",
            appSettings.showNewsImages
        ) {
            appSettings.showNewsImages = it
            imageNetworkContainer.visibility = if (it) View.VISIBLE else View.GONE
        }
        addSwitchRow(
            imageNetworkContainer,
            "بارگیری تصویر فقط روی اتصال غیرمصرفی",
            "وقتی شبکهٔ فعال مصرفی باشد، تصویر دانلود نمی‌شود؛ متن خبر همچنان در دسترس است.",
            appSettings.imagesOnUnmeteredOnly
        ) { appSettings.imagesOnUnmeteredOnly = it }
        dataSection.addView(imageNetworkContainer)
        imageNetworkContainer.visibility = if (appSettings.showNewsImages) View.VISIBLE else View.GONE

        val readingSection = section(page, "مطالعه و نمایش", "در صفحهٔ خبر فقط ترجمهٔ فارسی نمایش داده می‌شود.")
        addChoiceRow(
            readingSection,
            "اندازهٔ متن خبر",
            "اندازهٔ متن عنوان و بدنهٔ خبر تغییر می‌کند.",
            AppSettings.ARTICLE_FONT_SIZES.map { "$it sp" },
            AppSettings.ARTICLE_FONT_SIZES.indexOf(appSettings.articleFontSizeSp).coerceAtLeast(0)
        ) { position ->
            appSettings.articleFontSizeSp = AppSettings.ARTICLE_FONT_SIZES[position]
        }

        addChoiceRow(
            readingSection,
            "پوستهٔ برنامه",
            if (appSettings.accentPalette == AppSettings.ACCENT_OLED) {
                "در حالت مشکی OLED، ظاهر تاریک و پس‌زمینهٔ مشکی خالص فعال است؛ با انتخاب رنگ دیگری حالت روشن/تاریک دلخواهت اعمال می‌شود."
            } else {
                "حالت خودکار با تنظیم ظاهر گوشی هماهنگ می‌شود؛ روشن و تاریک را هم می‌توانی مستقل انتخاب کنی."
            },
            listOf("هماهنگ با گوشی", "روشن", "تاریک"),
            AppSettings.THEME_MODES.indexOf(appSettings.themeMode).coerceAtLeast(0)
        ) { position ->
            appSettings.themeMode = AppSettings.THEME_MODES[position]
            AppTheme.apply(this)
            recreate()
        }
        addSwitchRow(
            readingSection,
            "روشن ماندن صفحه هنگام مطالعه",
            "تا وقتی صفحهٔ خبر باز است، نمایشگر به‌خاطر زمان خاموشی خودکار خاموش نمی‌شود.",
            appSettings.keepScreenOnWhileReading
        ) { appSettings.keepScreenOnWhileReading = it }

        val paletteSection = section(
            page,
            "رنگ رابط کاربری",
            "رنگ دلخواهت را انتخاب کن؛ تغییر رنگ روی دکمه‌ها، برچسب‌ها، آیکون‌ها و پنجره‌ها در همهٔ صفحه‌ها اعمال می‌شود."
        )
        addAccentPaletteSelector(paletteSection)

        val storage = NewsStorage(this)
        val storageSection = section(
            page,
            "حافظه و نگهداری",
            "مجموع " + storage.load().size + " خبر ذخیره شده است؛ سقف " +
                appSettings.maxSavedNews + " خبر برای فهرست عادی است و خبرهای نشان‌شده/تاریخچه جداگانه حفظ می‌شوند." +
                "\nحجم تقریبی خبرها و ترجمه‌های محلی: " +
                formatBytes(storage.storedDataSizeBytes()) +
                "؛ بدون احتساب مدل ترجمه و فایل‌های موقت."
        )
        addChoiceRow(
            storageSection,
            "سقف خبرهای ذخیره‌شده",
            "قدیمی‌ترین خبرهای عادیِ مازاد حذف می‌شوند؛ خبرهای نشان‌شده و تاریخچه حفظ می‌شوند. تعداد خبرهای صفحهٔ اصلی جداگانه تنظیم می‌شود.",
            AppSettings.SAVED_NEWS_LIMITS.map { "$it خبر" },
            AppSettings.SAVED_NEWS_LIMITS.indexOf(appSettings.maxSavedNews).coerceAtLeast(0)
        ) { position ->
            appSettings.maxSavedNews = AppSettings.SAVED_NEWS_LIMITS[position]
            val count = NewsStorage(this).enforceLimit()
            Toast.makeText(this, "$count خبر در حافظه نگهداری می‌شود.", Toast.LENGTH_SHORT).show()
            recreate()
        }
        addActionButton(storageSection, "پاک کردن ترجمه‌های ذخیره‌شده") { confirmClearTranslations() }
        addActionButton(storageSection, "پاک کردن خبرهای ذخیره‌شده") { confirmClearNews() }
        addActionButton(storageSection, "تهیهٔ نسخهٔ پشتیبان") { chooseBackupDestination() }
        addActionButton(storageSection, "بازیابی از نسخهٔ پشتیبان") { chooseBackupSource() }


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
            setTextColor(AppTheme.accentColor(this@SettingsActivity))
            setPadding(0, dp(2), 0, dp(8))
        })
        addActionButton(sourceSection, "باز کردن کانال اصلی") { openChannel() }

        val maintenanceSection = section(page, "مدیریت تنظیمات", "تنظیمات را به حالت اولیه برگردان؛ خبرهای ذخیره‌شده پاک نمی‌شوند.")
        addActionButton(maintenanceSection, "بازنشانی همهٔ تنظیمات") { confirmResetSettings() }

        val aboutSection = section(
            page,
            "دربارهٔ برنامه",
            "اخبار هواوی · نسخهٔ " + BuildConfig.VERSION_NAME
        )
        aboutSection.addView(TextView(this).apply {
            text = "این برنامه مستقل و غیررسمی است. خبرها از پیش‌نمایش عمومی تلگرام دریافت می‌شوند. تشخیص زبان روی دستگاه انجام می‌شود. ترجمهٔ آنلاین فقط با انتخاب کاربر فعال می‌شود و می‌توان ارسال متن به MyMemory را به شبکهٔ غیرمصرفی محدود کرد."
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setLineSpacing(dp(3).toFloat(), 1f)
        })
    }

    private fun persianTranslationModel(): TranslateRemoteModel =
        TranslateRemoteModel.Builder(TranslateLanguage.PERSIAN).build()

    private fun refreshTranslationModelStatus() {
        if (!::translationModelStatusText.isInitialized || translationModelBusy) return

        translationModelStatusText.text = "در حال بررسی وضعیت مدل ترجمه..."
        downloadTranslationModelButton.isEnabled = false
        deleteTranslationModelButton.isEnabled = false

        RemoteModelManager.getInstance()
            .isModelDownloaded(persianTranslationModel())
            .addOnSuccessListener { downloaded ->
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                if (downloaded) {
                    translationModelError = null
                    translationModelStatusText.text = "مدل فارسی ترجمه آماده است؛ ترجمه بدون اینترنت کار می‌کند."
                    downloadTranslationModelButton.isEnabled = false
                    downloadTranslationModelButton.text = "مدل نصب شده است"
                    deleteTranslationModelButton.isEnabled = true
                    deleteTranslationModelButton.visibility = View.VISIBLE
                } else {
                    translationModelStatusText.text = translationModelError?.let {
                        "آخرین دانلود موفق نبود: $it\nبرای تلاش دوباره، دکمهٔ زیر را بزن."
                    } ?: "مدل هنوز دانلود نشده است؛ ترجمهٔ آفلاین تا دریافت مدل در دسترس نیست."
                    downloadTranslationModelButton.isEnabled = true
                    downloadTranslationModelButton.text = if (translationModelError == null) {
                        "دانلود مدل فارسی آفلاین (حدود ۳۰ مگابایت)"
                    } else {
                        "تلاش دوباره برای دانلود مدل فارسی"
                    }
                    deleteTranslationModelButton.isEnabled = false
                    deleteTranslationModelButton.visibility = View.GONE
                }
            }
            .addOnFailureListener { error ->
                if (isFinishing || isDestroyed) return@addOnFailureListener
                translationModelError = error.message ?: "خطای نامشخص"
                translationModelStatusText.text = "بررسی مدل ممکن نشد: $translationModelError"
                downloadTranslationModelButton.isEnabled = true
                downloadTranslationModelButton.text = "بررسی دوباره / تلاش برای دانلود"
                deleteTranslationModelButton.isEnabled = false
                deleteTranslationModelButton.visibility = View.GONE
            }
    }

    private fun downloadTranslationModel(button: Button) {
        if (translationModelBusy) return

        translationModelBusy = true
        button.isEnabled = false
        deleteTranslationModelButton.isEnabled = false
        translationModelProgress.visibility = View.VISIBLE
        translationModelStatusText.text =
            "در حال دریافت مدل فارسی؛ دانلود فقط از طریق Wi-Fi انجام می‌شود. درصد پیشرفت توسط سرویس مدل گزارش نمی‌شود؛ لطفاً برنامه را نبند."

        RemoteModelManager.getInstance()
            .download(
                persianTranslationModel(),
                DownloadConditions.Builder().requireWifi().build()
            )
            .addOnSuccessListener {
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                translationModelBusy = false
                translationModelError = null
                translationModelProgress.visibility = View.GONE
                button.text = "مدل نصب شده است"
                Toast.makeText(this, "مدل ترجمهٔ آفلاین با موفقیت دانلود شد.", Toast.LENGTH_LONG).show()
                refreshTranslationModelStatus()
            }
            .addOnFailureListener { error ->
                if (isFinishing || isDestroyed) return@addOnFailureListener
                translationModelBusy = false
                translationModelError = error.message ?: "خطای نامشخص"
                translationModelProgress.visibility = View.GONE
                button.isEnabled = true
                button.text = "تلاش دوباره برای دانلود مدل فارسی"
                translationModelStatusText.text =
                    "دانلود ناموفق بود: $translationModelError\nاتصال Wi-Fi و فضای خالی دستگاه را بررسی کن؛ سپس دوباره تلاش کن."
                deleteTranslationModelButton.isEnabled = false
                deleteTranslationModelButton.visibility = View.GONE
                Toast.makeText(this, "دانلود مدل ترجمه ناموفق بود؛ امکان تلاش دوباره وجود دارد.", Toast.LENGTH_LONG).show()
            }
    }

    private fun confirmDeleteTranslationModel() {
        AlertDialog.Builder(this)
            .setTitle("حذف مدل ترجمهٔ آفلاین")
            .setMessage(
                "مدل فارسی حدود ۳۰ مگابایت از حافظهٔ برنامه حذف می‌شود. " +
                    "برای ترجمهٔ آفلاین باید بعداً دوباره آن را دانلود کنی."
            )
            .setNegativeButton("انصراف", null)
            .setPositiveButton("حذف مدل") { _, _ -> deleteTranslationModel() }
            .show()
    }

    private fun deleteTranslationModel() {
        if (translationModelBusy) return

        translationModelBusy = true
        downloadTranslationModelButton.isEnabled = false
        deleteTranslationModelButton.isEnabled = false
        translationModelProgress.visibility = View.VISIBLE
        translationModelStatusText.text = "در حال حذف مدل ترجمه..."

        RemoteModelManager.getInstance()
            .deleteDownloadedModel(persianTranslationModel())
            .addOnSuccessListener {
                if (isFinishing || isDestroyed) return@addOnSuccessListener
                translationModelBusy = false
                translationModelError = null
                translationModelProgress.visibility = View.GONE
                Toast.makeText(this, "مدل ترجمه از حافظه حذف شد.", Toast.LENGTH_SHORT).show()
                refreshTranslationModelStatus()
            }
            .addOnFailureListener { error ->
                if (isFinishing || isDestroyed) return@addOnFailureListener
                translationModelBusy = false
                translationModelError = error.message ?: "خطای نامشخص"
                translationModelProgress.visibility = View.GONE
                translationModelStatusText.text = "حذف مدل ناموفق بود: $translationModelError"
                downloadTranslationModelButton.isEnabled = true
                deleteTranslationModelButton.isEnabled = true
                Toast.makeText(this, "حذف مدل ترجمه انجام نشد؛ دوباره تلاش کن.", Toast.LENGTH_LONG).show()
            }
    }

    private fun setOnlineTranslationFallback(enabled: Boolean, networkOptions: View) {
        if (!enabled) {
            appSettings.onlineTranslationFallback = false
            networkOptions.visibility = View.GONE
            return
        }

        AlertDialog.Builder(this)
            .setTitle("فعال‌سازی ترجمهٔ آنلاین")
            .setMessage(
                "اگر ترجمهٔ روی دستگاه در دسترس نباشد، متن خبر برای ترجمه به سرویس بیرونی MyMemory فرستاده می‌شود. " +
                    "با فعال‌سازی این گزینه، ارسال متن خبر به این سرویس را می‌پذیری؟"
            )
            .setNegativeButton("فعلاً نه") { _, _ ->
                appSettings.onlineTranslationFallback = false
                recreate()
            }
            .setPositiveButton("فعال‌سازی") { _, _ ->
                appSettings.onlineTranslationFallback = true
                networkOptions.visibility = View.VISIBLE
                Toast.makeText(this, "ترجمهٔ آنلاین فعال شد.", Toast.LENGTH_SHORT).show()
            }
            .setCancelable(false)
            .show()
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes < 1024L -> "$bytes بایت"
            bytes < 1024L * 1024L ->
                String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
            else ->
                String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        }
    }

    private fun addAccentPaletteSelector(parent: LinearLayout) {
        val options = listOf(
            AppSettings.ACCENT_PINK to "صورتی",
            AppSettings.ACCENT_BLUE to "آبی",
            AppSettings.ACCENT_PURPLE to "بنفش",
            AppSettings.ACCENT_OLED to "مشکی\nOLED"
        )
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER
        }

        options.forEach { (palette, label) ->
            val selected = appSettings.accentPalette == palette
            val tile = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(3), dp(8), dp(3), dp(6))
                background = GradientDrawable().apply {
                    setColor(if (selected) AppTheme.accentSoftColor(this@SettingsActivity)
                        else AppTheme.surfaceColor(this@SettingsActivity))
                    cornerRadius = dp(15).toFloat()
                    setStroke(
                        dp(if (selected) 2 else 1),
                        if (selected) AppTheme.accentColor(this@SettingsActivity)
                        else AppTheme.outlineColor(this@SettingsActivity)
                    )
                }
                isClickable = true
                isFocusable = true
                contentDescription = "انتخاب رنگ $label"
                setOnClickListener {
                    if (appSettings.accentPalette != palette) {
                        appSettings.accentPalette = palette
                        AppTheme.apply(this@SettingsActivity)
                        recreate()
                    }
                }
            }

            val swatch = View(this).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(AppTheme.paletteSwatch(palette))
                    setStroke(
                        dp(1),
                        if (palette == AppSettings.ACCENT_OLED) 0xFF8A8A8A.toInt()
                        else AppTheme.outlineColor(this@SettingsActivity)
                    )
                }
            }
            tile.addView(swatch, LinearLayout.LayoutParams(dp(25), dp(25)))

            tile.addView(TextView(this).apply {
                text = label
                textSize = 10.5f
                includeFontPadding = false
                gravity = Gravity.CENTER
                setTextColor(getColor(R.color.text_primary))
                setPadding(0, dp(6), 0, 0)
                maxLines = 2
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(30)
            ))

            tile.addView(TextView(this).apply {
                text = if (selected) "✓ انتخاب‌شده" else " "
                textSize = 9f
                includeFontPadding = false
                gravity = Gravity.CENTER
                setTextColor(AppTheme.accentColor(this@SettingsActivity))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(16)
            ))

            row.addView(tile, LinearLayout.LayoutParams(
                0,
                dp(92),
                1f
            ).apply {
                if (palette != AppSettings.ACCENT_OLED) marginEnd = dp(5)
                if (palette != AppSettings.ACCENT_PINK) marginStart = dp(5)
            })
        }
        parent.addView(row, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(6)
            bottomMargin = dp(6)
        })

        parent.addView(TextView(this).apply {
            text = "مشکی OLED پس‌زمینه را کاملاً مشکی می‌کند و حالت تاریک را فعال نگه می‌دارد."
            NewsUi.styleSupportingText(this, 11f)
            setPadding(0, dp(5), 0, 0)
        })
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
            NewsUi.styleRowTitle(this)
        })
        container.addView(TextView(this).apply {
            text = subtitle
            NewsUi.styleSupportingText(this, 11f)
            setPadding(0, dp(3), 0, dp(2))
        })
        addChoiceSpinner(container, options, selectedIndex, onSelected)
        parent.addView(container)
        parent.addView(View(this).apply {
            setBackgroundColor(AppTheme.outlineColor(this@SettingsActivity))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
    }

    private fun addChoiceSpinner(
        parent: LinearLayout,
        options: List<String>,
        selectedIndex: Int,
        onSelected: (Int) -> Unit
    ) {
        val spinner = Spinner(this).apply {
            background = NewsUi.surfaceCard(this@SettingsActivity, 13)
            setPadding(dp(12), 0, dp(12), 0)
            dropDownVerticalOffset = dp(4)
        }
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
            background = NewsUi.surfaceCard(this@SettingsActivity, 22)
            elevation = dp(1).toFloat()
        }
        card.addView(TextView(this).apply {
            text = title
            NewsUi.styleSectionTitle(this)
        })
        card.addView(TextView(this).apply {
            text = subtitle
            NewsUi.styleSupportingText(this, 12f)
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
            NewsUi.styleRowTitle(this)
        })
        textColumn.addView(TextView(this).apply {
            text = subtitle
            NewsUi.styleSupportingText(this, 11f)
            setPadding(0, dp(3), 0, 0)
        })
        val toggle = Switch(this).apply {
            isChecked = checked
            thumbTintList = ColorStateList.valueOf(AppTheme.accentColor(this@SettingsActivity))
            trackTintList = ColorStateList.valueOf(AppTheme.accentSoftColor(this@SettingsActivity))
            setOnCheckedChangeListener { _, value -> onChanged(value) }
        }
        row.addView(toggle, LinearLayout.LayoutParams(dp(58), dp(48)))
        row.addView(textColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        row.isClickable = true
        row.isFocusable = true
        row.setOnClickListener { toggle.toggle() }
        parent.addView(row)
        parent.addView(View(this).apply {
            setBackgroundColor(AppTheme.outlineColor(this@SettingsActivity))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(1)))
    }

    private fun addActionButton(parent: LinearLayout, title: String, action: (Button) -> Unit): Button {
        val button = makeButton(title) { }
        button.setOnClickListener { action(button) }
        parent.addView(button, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(48)
        ).apply { topMargin = dp(8) })
        return button
    }

    private fun makeButton(title: String, action: () -> Unit): Button {
        return Button(this).apply {
            text = title
            NewsUi.styleButton(this, primary = true)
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
        if (requestCode == REQUEST_EXPORT_BACKUP) {
            if (resultCode == Activity.RESULT_OK && data?.data != null) exportBackup(data.data!!)
            return
        } else if (requestCode == REQUEST_IMPORT_BACKUP) {
            if (resultCode == Activity.RESULT_OK && data?.data != null) confirmRestoreBackup(data.data!!)
            return
        } else if (requestCode == REQUEST_INSTALL_PERMISSION) {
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

    private fun chooseBackupDestination() {
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "Huawei-News-backup.json")
        }
        startActivityForResult(intent, REQUEST_EXPORT_BACKUP)
    }

    private fun chooseBackupSource() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivityForResult(intent, REQUEST_IMPORT_BACKUP)
    }

    private fun exportBackup(uri: Uri) {
        io.execute {
            try {
                val json = BackupRestoreManager.createBackup(this).toString(2)
                contentResolver.openOutputStream(uri)?.use { output ->
                    output.write(json.toByteArray(StandardCharsets.UTF_8))
                } ?: throw IllegalStateException("ساخت فایل پشتیبان ممکن نشد.")
                runOnUiThread {
                    Toast.makeText(this, "نسخهٔ پشتیبان خبرها، نشان‌شده‌ها، تاریخچه و تنظیمات ذخیره شد.", Toast.LENGTH_LONG).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    Toast.makeText(this, error.message ?: "تهیهٔ نسخهٔ پشتیبان ناموفق بود.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun confirmRestoreBackup(uri: Uri) {
        AlertDialog.Builder(this)
            .setTitle("بازیابی نسخهٔ پشتیبان")
            .setMessage("خبرها، نشان‌شده‌ها، تاریخچه و تنظیمات فعلی با اطلاعات داخل فایل جایگزین می‌شوند. پیش از ادامه مطمئن شو فایل را خودت انتخاب کرده‌ای.")
            .setNegativeButton("انصراف", null)
            .setPositiveButton("بازیابی") { _, _ -> restoreBackup(uri) }
            .show()
    }

    private fun restoreBackup(uri: Uri) {
        io.execute {
            try {
                val bytes = contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: throw IllegalStateException("خواندن فایل پشتیبان ممکن نشد.")
                require(bytes.size <= MAX_BACKUP_BYTES) { "حجم فایل پشتیبان بیش از حد مجاز است." }
                val json = JSONObject(String(bytes, StandardCharsets.UTF_8))
                val summary = BackupRestoreManager.restore(this, json)
                NewsSyncScheduler.apply(this)
                runOnUiThread {
                    AppTheme.apply(this)
                    Toast.makeText(
                        this,
                        "بازیابی انجام شد: ${summary.newsCount} خبر، ${summary.favoriteCount} نشان‌شده و ${summary.historyCount} سابقه.",
                        Toast.LENGTH_LONG
                    ).show()
                    recreate()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    Toast.makeText(this, error.message ?: "بازیابی نسخهٔ پشتیبان ناموفق بود.", Toast.LENGTH_LONG).show()
                }
            }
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
            startActivityForResult(Intent(Intent.ACTION_INSTALL_PACKAGE).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                putExtra(Intent.EXTRA_RETURN_RESULT, true)
            }, REQUEST_INSTALL_APK)
            updateDialog?.dismiss()
            updateDialog = null
        } catch (_: Exception) {
            apk.delete()
            updateDialog?.showFailure("باز کردن نصب‌کنندهٔ اندروید ممکن نشد؛ فایل موقت پاک شد.")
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
            .setMessage("همهٔ خبرها و ترجمه‌های محلی، نشان‌شده‌ها و تاریخچهٔ مطالعه پاک شوند؟ این کار قابل بازگشت نیست؛ پیش از ادامه می‌توانی نسخهٔ پشتیبان بگیری.")
            .setNegativeButton("انصراف", null)
            .setPositiveButton("پاک کن") { _, _ ->
                NewsStorage(this).clear()
                UserLibrary(this).apply {
                    clearFavorites()
                    clearHistory()
                }
                Toast.makeText(this, "خبرها، نشان‌شده‌ها و تاریخچه پاک شدند.", Toast.LENGTH_SHORT).show()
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
        updateDialog?.dismiss()
        updateDialog = null
        io.shutdown()
        updateManager.close()
        super.onDestroy()
    }

    companion object {
        private const val REQUEST_INSTALL_PERMISSION = 2402
        private const val REQUEST_INSTALL_APK = 2403
        private const val REQUEST_EXPORT_BACKUP = 2404
        private const val REQUEST_IMPORT_BACKUP = 2405
        private const val MAX_BACKUP_BYTES = 8 * 1024 * 1024
    }
}
