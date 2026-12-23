package com.mobinshr.huaweinews

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LibraryActivity : AppCompatActivity() {
    private lateinit var list: LinearLayout
    private var mode: String = MODE_FAVORITES

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_FAVORITES

        val scroll = ScrollView(this).apply {
            setBackgroundColor(getColor(R.color.background))
            isFillViewport = true
        }
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(18), dp(18), dp(18), dp(24))
        }
        scroll.addView(page)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        header.addView(TextView(this).apply {
            text = if (mode == MODE_HISTORY) "تاریخچهٔ مطالعه" else "خبرهای نشان‌شده"
            textSize = 23f
            setTypeface(null, android.graphics.Typeface.BOLD)
            setTextColor(getColor(R.color.text_primary))
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        header.addView(Button(this).apply {
            text = "بازگشت"
            isAllCaps = false
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(96), dp(46)))
        page.addView(header)

        page.addView(TextView(this).apply {
            text = if (mode == MODE_HISTORY) {
                "۱۰۰ خبر آخری که باز کرده‌ای در اینجا نگهداری می‌شود."
            } else {
                "خبرهایی که برای مراجعهٔ دوباره نشان کرده‌ای."
            }
            textSize = 12f
            setTextColor(getColor(R.color.text_secondary))
            setPadding(0, dp(2), 0, dp(12))
        })

        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        page.addView(list)
        if (mode == MODE_HISTORY) {
            page.addView(Button(this).apply {
                text = "پاک کردن تاریخچه"
                isAllCaps = false
                setOnClickListener {
                    UserLibrary(this@LibraryActivity).clearHistory()
                    renderItems()
                    Toast.makeText(this@LibraryActivity, "تاریخچه پاک شد.", Toast.LENGTH_SHORT).show()
                }
            })
        }
        renderItems()
    }

    override fun onResume() {
        super.onResume()
        if (::list.isInitialized) renderItems()
    }

    private fun renderItems() {
        list.removeAllViews()
        val news = NewsStorage(this).load().associateBy { it.id }
        val library = UserLibrary(this)
        val entries = if (mode == MODE_HISTORY) {
            library.history().mapNotNull { entry ->
                news[entry.newsId]?.let { item -> item to entry.viewedAt }
            }
        } else {
            library.favoriteIds().mapNotNull { id -> news[id]?.let { item -> item to 0L } }
        }

        if (entries.isEmpty()) {
            list.addView(TextView(this).apply {
                text = if (mode == MODE_HISTORY) {
                    "هنوز خبری در تاریخچه ثبت نشده است."
                } else {
                    "هنوز خبری را نشان نکرده‌ای."
                }
                textSize = 14f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(dp(12), dp(28), dp(12), dp(28))
                gravity = Gravity.CENTER
            })
            return
        }

        entries.forEach { (item, viewedAt) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(15), dp(14), dp(15), dp(14))
                background = getDrawable(R.drawable.empty_panel)
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    startActivity(
                        Intent(this@LibraryActivity, NewsDetailActivity::class.java)
                            .putExtra(NewsDetailActivity.EXTRA_NEWS_ID, item.id)
                    )
                }
            }
            card.addView(TextView(this).apply {
                text = item.text.take(180) + if (item.text.length > 180) "…" else ""
                textSize = 15f
                setTypeface(null, android.graphics.Typeface.BOLD)
                setTextColor(getColor(R.color.text_primary))
            })
            val meta = if (viewedAt > 0L) {
                "مطالعه: " + SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale("fa")).format(Date(viewedAt))
            } else {
                item.publishedAt.ifBlank { "@HuaweiCentral" }
            }
            card.addView(TextView(this).apply {
                text = meta
                textSize = 11f
                setTextColor(getColor(R.color.text_secondary))
                setPadding(0, dp(7), 0, 0)
            })
            list.addView(card, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) })
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val EXTRA_MODE = "library_mode"
        const val MODE_FAVORITES = "favorites"
        const val MODE_HISTORY = "history"
    }
}
