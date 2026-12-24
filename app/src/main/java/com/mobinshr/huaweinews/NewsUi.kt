package com.mobinshr.huaweinews

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

/** Shared visual language and system-window handling for every screen in the app. */
object NewsUi {
    fun surfaceCard(context: Context, radiusDp: Int = 22): GradientDrawable =
        GradientDrawable().apply {
            setColor(AppTheme.surfaceColor(context))
            cornerRadius = dp(context, radiusDp).toFloat()
            setStroke(dp(context, 1), AppTheme.outlineColor(context))
        }

    fun clickableCardBackground(context: Context, radiusDp: Int = 22): RippleDrawable =
        RippleDrawable(
            ColorStateList.valueOf(0x14000000),
            surfaceCard(context, radiusDp),
            null
        )

    fun popupPanel(context: Context): GradientDrawable = surfaceCard(context, 22)

    fun menuRowBackground(context: Context): RippleDrawable {
        val shape = GradientDrawable().apply {
            setColor(context.getColor(R.color.surface))
            cornerRadius = dp(context, 14).toFloat()
        }
        return RippleDrawable(
            ColorStateList.valueOf(0x16000000),
            shape,
            null
        )
    }

    fun menuIconBackground(context: Context): GradientDrawable =
        GradientDrawable().apply {
            setColor(AppTheme.accentSoftColor(context))
            cornerRadius = dp(context, 13).toFloat()
        }

    fun tagBackground(context: Context): GradientDrawable =
        GradientDrawable().apply {
            setColor(context.getColor(R.color.blue_50))
            cornerRadius = dp(context, 9).toFloat()
        }

    fun stylePageTitle(textView: TextView, sizeSp: Float = 23f) {
        textView.textSize = sizeSp
        textView.includeFontPadding = false
        textView.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textView.setTextColor(textView.context.getColor(R.color.text_primary))
    }

    fun styleSectionTitle(textView: TextView) {
        textView.textSize = 17f
        textView.includeFontPadding = false
        textView.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textView.setTextColor(textView.context.getColor(R.color.text_primary))
    }

    fun styleRowTitle(textView: TextView) {
        textView.textSize = 14f
        textView.includeFontPadding = false
        textView.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textView.setTextColor(textView.context.getColor(R.color.text_primary))
    }

    fun styleSupportingText(textView: TextView, sizeSp: Float = 12f) {
        textView.textSize = sizeSp
        textView.includeFontPadding = false
        textView.setTextColor(textView.context.getColor(R.color.text_secondary))
    }

    fun styleNewsHeadline(textView: TextView, sizeSp: Float = 16f) {
        textView.textSize = sizeSp
        textView.includeFontPadding = false
        textView.maxLines = 4
        textView.ellipsize = android.text.TextUtils.TruncateAt.END
        textView.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textView.setTextColor(textView.context.getColor(R.color.text_primary))
        textView.setLineSpacing(dp(textView.context, 3).toFloat(), 1.04f)
    }

    fun styleTag(textView: TextView) {
        textView.textSize = 11f
        textView.includeFontPadding = false
        textView.setTypeface(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
        textView.setTextColor(AppTheme.accentColor(textView.context))
        textView.setPadding(dp(textView.context, 9), dp(textView.context, 5),
            dp(textView.context, 9), dp(textView.context, 5))
        textView.background = tagBackground(textView.context)
    }

    /** Applies matching system-bar colors and readable icon contrast for light/dark themes. */
    fun configureSystemBars(activity: Activity) {
        val isDark = (activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val barColor = AppTheme.backgroundColor(activity)
        activity.window.statusBarColor = barColor
        activity.window.navigationBarColor = barColor
        WindowInsetsControllerCompat(activity.window, activity.window.decorView).apply {
            isAppearanceLightStatusBars = !isDark
            isAppearanceLightNavigationBars = !isDark
        }
    }

    /**
     * Adds system-bar and display-cutout insets to the view's original padding.
     * This keeps scrollable roots usable on Android 15+ edge-to-edge windows
     * without changing the existing layout spacing on earlier Android versions.
     */
    fun applySystemBarInsets(view: View, includeHorizontal: Boolean = true) {
        val initialLeft = view.paddingLeft
        val initialTop = view.paddingTop
        val initialRight = view.paddingRight
        val initialBottom = view.paddingBottom

        ViewCompat.setOnApplyWindowInsetsListener(view) { target, windowInsets ->
            val insets = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            target.setPadding(
                initialLeft + if (includeHorizontal) insets.left else 0,
                initialTop + insets.top,
                initialRight + if (includeHorizontal) insets.right else 0,
                initialBottom + insets.bottom
            )
            windowInsets
        }
        ViewCompat.requestApplyInsets(view)
    }

    private fun buttonBackground(context: Context, primary: Boolean): GradientDrawable =
        GradientDrawable().apply {
            setColor(if (primary) AppTheme.accentColor(context) else AppTheme.accentSoftColor(context))
            cornerRadius = dp(context, 16).toFloat()
            if (!primary) setStroke(dp(context, 1), AppTheme.outlineColor(context))
        }

    fun styleButton(button: Button, primary: Boolean) {
        val context = button.context
        button.isAllCaps = false
        button.textSize = 13f
        button.includeFontPadding = false
        button.setTextColor(if (primary) AppTheme.onAccentColor(context) else context.getColor(R.color.text_primary))
        button.backgroundTintList = null
        button.background = RippleDrawable(
            ColorStateList.valueOf(if (primary) 0x26FFFFFF else 0x18000000),
            buttonBackground(context, primary),
            null
        )
        button.minimumWidth = 0
        button.minWidth = 0
        button.minimumHeight = dp(context, 44)
        button.minHeight = dp(context, 44)
        button.setPadding(dp(context, 12), 0, dp(context, 12), 0)
        button.elevation = dp(context, 1).toFloat()
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
