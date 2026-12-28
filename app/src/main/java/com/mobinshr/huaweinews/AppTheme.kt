package com.mobinshr.huaweinews

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import androidx.appcompat.app.AppCompatDelegate

/** Applies the selected light/dark mode and the app-wide accent palette. */
object AppTheme {
    fun apply(context: Context) {
        val settings = AppSettings(context)
        val paletteStyle = when (settings.accentPalette) {
            AppSettings.ACCENT_BLUE -> R.style.Theme_HuaweiNews_Palette_Blue
            AppSettings.ACCENT_PURPLE -> R.style.Theme_HuaweiNews_Palette_Purple
            AppSettings.ACCENT_OLED -> R.style.Theme_HuaweiNews_Palette_Oled
            else -> R.style.Theme_HuaweiNews_Palette_Pink
        }
        (context as? Activity)?.setTheme(paletteStyle)

        val mode = if (settings.accentPalette == AppSettings.ACCENT_OLED) {
            // OLED mode always uses true black surfaces, independent of the system appearance.
            AppCompatDelegate.MODE_NIGHT_YES
        } else {
            when (settings.themeMode) {
                AppSettings.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
                AppSettings.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }

    fun isDark(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    fun isOled(context: Context): Boolean =
        AppSettings(context).accentPalette == AppSettings.ACCENT_OLED

    fun backgroundColor(context: Context): Int =
        if (isOled(context)) Color.BLACK else context.getColor(R.color.background)

    fun surfaceColor(context: Context): Int =
        if (isOled(context)) Color.BLACK else context.getColor(R.color.surface)

    fun outlineColor(context: Context): Int {
        if (isOled(context)) return Color.rgb(34, 34, 34)
        val dark = isDark(context)
        return when (AppSettings(context).accentPalette) {
            AppSettings.ACCENT_BLUE -> if (dark) Color.rgb(42, 61, 89) else Color.rgb(218, 230, 255)
            AppSettings.ACCENT_PURPLE -> if (dark) Color.rgb(65, 48, 91) else Color.rgb(230, 220, 255)
            else -> context.getColor(R.color.outline)
        }
    }

    fun accentColor(context: Context): Int {
        val dark = isDark(context)
        return when (AppSettings(context).accentPalette) {
            AppSettings.ACCENT_BLUE -> if (dark) Color.rgb(130, 177, 255) else Color.rgb(37, 99, 235)
            AppSettings.ACCENT_PURPLE -> if (dark) Color.rgb(190, 166, 255) else Color.rgb(124, 58, 237)
            AppSettings.ACCENT_OLED -> Color.WHITE
            else -> if (dark) Color.rgb(240, 82, 104) else Color.rgb(200, 16, 46)
        }
    }

    fun accentSoftColor(context: Context): Int {
        val dark = isDark(context)
        return when (AppSettings(context).accentPalette) {
            AppSettings.ACCENT_BLUE -> if (dark) Color.rgb(24, 42, 69) else Color.rgb(234, 241, 255)
            AppSettings.ACCENT_PURPLE -> if (dark) Color.rgb(43, 32, 66) else Color.rgb(243, 237, 255)
            AppSettings.ACCENT_OLED -> Color.rgb(28, 28, 28)
            else -> if (dark) Color.rgb(43, 27, 34) else Color.rgb(255, 241, 243)
        }
    }

    fun onAccentColor(context: Context): Int =
        if (isOled(context)) Color.BLACK else Color.WHITE

    fun paletteSwatch(palette: Int): Int = when (palette) {
        AppSettings.ACCENT_BLUE -> Color.rgb(37, 99, 235)
        AppSettings.ACCENT_PURPLE -> Color.rgb(124, 58, 237)
        AppSettings.ACCENT_OLED -> Color.BLACK
        else -> Color.rgb(200, 16, 46)
    }

    fun accentBadgeBackground(context: Context): GradientDrawable =
        GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            if (isOled(context)) {
                intArrayOf(Color.rgb(42, 42, 42), Color.rgb(18, 18, 18))
            } else {
                intArrayOf(accentColor(context), accentColor(context))
            }
        ).apply {
            cornerRadius = 16f * context.resources.displayMetrics.density
        }
}
