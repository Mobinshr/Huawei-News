package com.mobinshr.huaweinews

import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView

/**
 * Native update dialog inspired by Qandil's version-comparison and download-progress window.
 * Download verification and Android's final package-install confirmation remain in UpdateManager
 * and the system package installer.
 */
class UpdateDialog(
    context: Context,
    update: UpdateInfo,
    onDownloadRequested: () -> Unit
) : Dialog(context) {
    private val progressBar: ProgressBar
    private val statusText: TextView
    private val downloadButton: Button
    private val laterButton: Button

    init {
        requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(20), dp(20), dp(18))
            background = rounded(
                context.getColor(R.color.surface),
                context.getColor(R.color.outline),
                24
            )
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val headerText = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        headerText.addView(label(
            context,
            "به‌روزرسانی برنامه",
            19f,
            context.getColor(R.color.text_primary),
            bold = true
        ))
        headerText.addView(label(
            context,
            "نسخهٔ پایدار جدید برای نصب آماده است",
            11.5f,
            context.getColor(R.color.text_secondary)
        ).apply { setPadding(0, dp(4), 0, 0) })
        header.addView(headerText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(TextView(context).apply {
            text = "نسخه رسمی"
            textSize = 10.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(context.getColor(R.color.white))
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = rounded(context.getColor(R.color.blue_700), null, 30)
        })
        root.addView(header)

        val versionCard = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                intArrayOf(context.getColor(R.color.blue_50), context.getColor(R.color.surface))
            ).apply {
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), context.getColor(R.color.outline))
            }
        }.also {
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = dp(17)
            it.layoutParams = params
        }

        versionCard.addView(versionColumn(
            context,
            "نسخهٔ جدید",
            update.version,
            context.getColor(R.color.blue_700)
        ), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        versionCard.addView(View(context).apply {
            setBackgroundColor(context.getColor(R.color.outline))
        }, LinearLayout.LayoutParams(dp(1), dp(46)))
        versionCard.addView(versionColumn(
            context,
            "نسخهٔ فعلی",
            BuildConfig.VERSION_NAME,
            context.getColor(R.color.text_primary)
        ), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        root.addView(versionCard)

        root.addView(label(
            context,
            "تغییرات این نسخه",
            13f,
            context.getColor(R.color.text_primary),
            bold = true
        ).apply {
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.topMargin = dp(16)
            params.bottomMargin = dp(8)
            layoutParams = params
        })

        val notesText = label(
            context,
            UpdateNotesFormatter.format(update.releaseNotes)
                .ifBlank { "بهبود عملکرد و رفع اشکال‌ها" },
            12f,
            context.getColor(R.color.text_secondary)
        ).apply {
            setLineSpacing(dp(3).toFloat(), 1f)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setTextIsSelectable(true)
        }
        val notesScroll = ScrollView(context).apply {
            isFillViewport = false
            overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
            background = rounded(context.getColor(R.color.background), context.getColor(R.color.outline), 14)
            addView(notesText, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            ))
        }
        root.addView(notesScroll, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(116)
        ))

        progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            isIndeterminate = false
            progressTintList = ColorStateList.valueOf(context.getColor(R.color.blue_700))
            progressBackgroundTintList = ColorStateList.valueOf(context.getColor(R.color.outline))
        }
        root.addView(progressBar, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            dp(6)
        ).apply {
            topMargin = dp(15)
        })

        statusText = label(
            context,
            "فایل رسمی پس از دانلود از نظر سلامت و امضا بررسی می‌شود.",
            11f,
            context.getColor(R.color.text_secondary)
        ).apply {
            maxLines = 3
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(0, dp(8), 0, 0)
        }
        root.addView(statusText)

        root.addView(label(
            context,
            "پس از دریافت، نصب‌کنندهٔ اندروید برای تأیید نهایی باز می‌شود.",
            10.5f,
            context.getColor(R.color.text_hint)
        ).apply {
            setPadding(0, dp(7), 0, 0)
        })

        val buttons = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        downloadButton = Button(context).apply {
            text = "دانلود و نصب"
            NewsUi.styleButton(this, primary = true)
            setOnClickListener { onDownloadRequested() }
        }
        laterButton = Button(context).apply {
            text = "بعداً"
            NewsUi.styleButton(this, primary = false)
            setOnClickListener { dismiss() }
        }
        buttons.addView(downloadButton, LinearLayout.LayoutParams(0, dp(46), 1.4f))
        buttons.addView(View(context), LinearLayout.LayoutParams(dp(8), 1))
        buttons.addView(laterButton, LinearLayout.LayoutParams(0, dp(46), 0.8f))
        root.addView(buttons, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(15)
        })

        setContentView(root)
        setCancelable(true)
        setCanceledOnTouchOutside(true)
        window?.let { dialogWindow ->
            dialogWindow.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            val attributes = dialogWindow.attributes
            attributes.width = (context.resources.displayMetrics.widthPixels * 0.92f)
                .toInt().coerceAtLeast(dp(280))
            attributes.height = WindowManager.LayoutParams.WRAP_CONTENT
            attributes.dimAmount = 0.56f
            dialogWindow.attributes = attributes
            dialogWindow.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        }
    }

    fun showPermissionRequired() {
        statusText.text = "برای ادامه، اجازهٔ نصب از این برنامه را در صفحهٔ تنظیمات اندروید فعال کن."
    }

    fun showDownloading() {
        setCancelable(false)
        setCanceledOnTouchOutside(false)
        downloadButton.isEnabled = false
        downloadButton.text = "در حال دریافت..."
        laterButton.visibility = View.GONE
        progressBar.visibility = View.VISIBLE
        progressBar.isIndeterminate = true
        statusText.setTextColor(context.getColor(R.color.text_secondary))
        statusText.text = "در حال دریافت APK از GitHub و آماده‌سازی بررسی امنیتی..."
    }

    fun updateProgress(value: Int) {
        val safeValue = value.coerceIn(0, 100)
        progressBar.isIndeterminate = false
        progressBar.progress = safeValue
        statusText.text = "در حال دانلود نسخهٔ جدید: $safeValue٪"
    }

    fun showDownloadComplete() {
        progressBar.isIndeterminate = false
        progressBar.progress = 100
        statusText.setTextColor(context.getColor(R.color.blue_700))
        statusText.text = "دانلود و بررسی فایل کامل شد؛ در حال باز کردن نصب‌کنندهٔ اندروید..."
        downloadButton.isEnabled = false
        laterButton.visibility = View.GONE
    }

    fun showFailure(message: String) {
        setCancelable(true)
        setCanceledOnTouchOutside(true)
        progressBar.isIndeterminate = false
        progressBar.progress = 0
        downloadButton.isEnabled = true
        downloadButton.text = "تلاش دوباره"
        laterButton.visibility = View.VISIBLE
        statusText.setTextColor(context.getColor(R.color.red_600))
        statusText.text = message.take(240)
    }

    private fun versionColumn(
        context: Context,
        title: String,
        version: String,
        versionColor: Int
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        addView(label(context, title, 10.5f, context.getColor(R.color.text_secondary)))
        addView(label(context, version, 20f, versionColor, bold = true).apply {
            setPadding(0, dp(4), 0, 0)
        })
    }

    private fun label(
        context: Context,
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView = TextView(context).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        layoutDirection = View.LAYOUT_DIRECTION_RTL
        textDirection = View.TEXT_DIRECTION_RTL
    }

    private fun rounded(color: Int, stroke: Int?, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radiusDp).toFloat()
            if (stroke != null) setStroke(dp(1), stroke)
        }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}

/** Converts GitHub Markdown release notes into compact, readable native Android text. */
object UpdateNotesFormatter {
    fun format(notes: String): String {
        if (notes.isBlank()) return ""
        val cleaned = notes
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")

        val lines = cleaned.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                when {
                    line.startsWith("#") -> line.dropWhile { it == '#' }.trim()
                    line.startsWith("- ") || line.startsWith("* ") -> "• " + line.drop(2).trim()
                    else -> line
                }
            }
            .toList()

        return lines.joinToString("\n").take(1800)
    }
}
