package com.mobinshr.huaweinews

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import java.util.concurrent.Executors

class LibraryActivity : AppCompatActivity() {
    private lateinit var list: ListView
    private lateinit var adapter: LibraryAdapter
    private var mode: String = MODE_FAVORITES
    private var hasResumedOnce = false
    private val io = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        AppTheme.apply(this)
        super.onCreate(savedInstanceState)
        NewsUi.configureSystemBars(this)
        mode = intent.getStringExtra(EXTRA_MODE) ?: MODE_FAVORITES

        list = ListView(this).apply {
            setBackgroundColor(AppTheme.backgroundColor(this@LibraryActivity))
            divider = ColorDrawable(AppTheme.backgroundColor(this@LibraryActivity))
            dividerHeight = dp(10)
            selector = ColorDrawable(Color.TRANSPARENT)
            clipToPadding = false
            setPadding(dp(18), 0, dp(18), dp(24))
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(18), 0, dp(12))
        }
        val titleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        titleRow.addView(TextView(this).apply {
            text = if (mode == MODE_HISTORY) "تاریخچهٔ مطالعه" else "خبرهای نشان‌شده"
            NewsUi.stylePageTitle(this, 23f)
        }, LinearLayout.LayoutParams(0, dp(52), 1f))
        titleRow.addView(Button(this).apply {
            text = "بازگشت"
            NewsUi.styleButton(this, primary = false)
            setOnClickListener { finish() }
        }, LinearLayout.LayoutParams(dp(96), dp(46)))
        header.addView(titleRow)
        header.addView(TextView(this).apply {
            text = "کتابخانهٔ شخصی خبرها"
            NewsUi.styleSupportingText(this, 12f)
            setPadding(0, dp(2), 0, dp(10))
        })

        header.addView(TextView(this).apply {
            text = if (mode == MODE_HISTORY) {
                "۱۰۰ خبر آخری که باز کرده‌ای در اینجا نگهداری می‌شود."
            } else {
                "خبرهایی که برای مراجعهٔ دوباره نشان کرده‌ای."
            }
            NewsUi.styleSupportingText(this, 12f)
            setPadding(0, dp(2), 0, dp(12))
        })

        if (mode == MODE_HISTORY) {
            header.addView(Button(this).apply {
                text = "پاک کردن تاریخچه"
                NewsUi.styleButton(this, primary = false)
                setOnClickListener {
                    UserLibrary(this@LibraryActivity).clearHistory()
                    renderItems()
                    Toast.makeText(this@LibraryActivity, "تاریخچه پاک شد.", Toast.LENGTH_SHORT).show()
                }
            })
        }

        list.addHeaderView(header, null, false)
        adapter = LibraryAdapter()
        list.adapter = adapter
        setContentView(list)
        NewsUi.applySystemBarInsets(list, includeHorizontal = true)
        renderItems()
    }

    override fun onResume() {
        super.onResume()
        if (!hasResumedOnce) {
            hasResumedOnce = true
            return
        }
        renderItems()
    }

    private fun renderItems() {
        // File-backed preferences can contain up to 200 full news records; parse them off the UI thread.
        io.execute {
            val news = NewsStorage(applicationContext).load().associateBy { it.id }
            val library = UserLibrary(applicationContext)
            val entries = if (mode == MODE_HISTORY) {
                library.history().mapNotNull { entry ->
                    news[entry.newsId]?.let { item -> item to entry.viewedAt }
                }
            } else {
                library.favoriteIds().mapNotNull { id ->
                    news[id]?.let { item -> item to 0L }
                }
            }
            runOnUiThread {
                if (!isFinishing && !isDestroyed) adapter.submitList(entries)
            }
        }
    }

    private inner class LibraryAdapter : BaseAdapter() {
        private var entries: List<Pair<NewsItem, Long>> = emptyList()

        fun submitList(updated: List<Pair<NewsItem, Long>>) {
            if (entries == updated) return
            entries = updated.toList()
            notifyDataSetChanged()
        }

        override fun getCount(): Int = entries.size.coerceAtLeast(1)

        override fun getItem(position: Int): Pair<NewsItem, Long>? = entries.getOrNull(position)

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            if (entries.isEmpty()) {
                return (convertView as? TextView ?: TextView(this@LibraryActivity).apply {
                    textSize = 14f
                    setTextColor(getColor(R.color.text_secondary))
                    setPadding(dp(12), dp(28), dp(12), dp(28))
                    gravity = Gravity.CENTER
                }).apply {
                    text = if (mode == MODE_HISTORY) {
                        "هنوز خبری در تاریخچه ثبت نشده است."
                    } else {
                        "هنوز خبری را نشان نکرده‌ای."
                    }
                }
            }

            val holder = if (convertView?.tag is LibraryRowHolder) {
                convertView.tag as LibraryRowHolder
            } else {
                createRowHolder()
            }
            val (item, _) = entries[position]
            holder.title.text = NewsDisplayText.preview(item, 180)
            val publishedAt = NewsDateFormatter.format(item.publishedAt)
            holder.publishedAt.text = publishedAt.orEmpty()
            holder.publishedAt.visibility = if (publishedAt == null) View.GONE else View.VISIBLE
            holder.root.setOnClickListener {
                startActivity(
                    Intent(this@LibraryActivity, NewsDetailActivity::class.java)
                        .putExtra(NewsDetailActivity.EXTRA_NEWS_ID, item.id)
                )
            }
            return holder.root
        }

        private fun createRowHolder(): LibraryRowHolder {
            val card = LinearLayout(this@LibraryActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(17), dp(16), dp(17), dp(16))
                background = NewsUi.clickableCardBackground(this@LibraryActivity, 22)
                elevation = dp(1).toFloat()
                isClickable = true
                isFocusable = true
            }
            val eyebrow = TextView(this@LibraryActivity).apply {
                text = if (mode == MODE_HISTORY) "مطالعه‌شده" else "نشان‌شده"
                NewsUi.styleTag(this)
            }
            card.addView(eyebrow)
            val title = TextView(this@LibraryActivity).apply {
                NewsUi.styleNewsHeadline(this, 16f)
                setPadding(0, dp(10), 0, 0)
            }
            card.addView(title)
            val publishedAt = TextView(this@LibraryActivity).apply {
                NewsUi.styleSupportingText(this, 12f)
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                textDirection = View.TEXT_DIRECTION_RTL
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(0, dp(6), 0, 0)
                contentDescription = "تاریخ و ساعت انتشار"
            }
            card.addView(publishedAt)
            return LibraryRowHolder(card, eyebrow, title, publishedAt).also { card.tag = it }
        }
    }

    private data class LibraryRowHolder(
        val root: LinearLayout,
        val eyebrow: TextView,
        val title: TextView,
        val publishedAt: TextView
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        io.shutdown()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_MODE = "library_mode"
        const val MODE_FAVORITES = "favorites"
        const val MODE_HISTORY = "history"
    }
}
