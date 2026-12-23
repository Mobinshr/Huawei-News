package com.mobinshr.huaweinews

import android.content.Context
import androidx.appcompat.app.AppCompatDelegate

object AppTheme {
    fun apply(context: Context) {
        val mode = when (AppSettings(context).themeMode) {
            AppSettings.THEME_LIGHT -> AppCompatDelegate.MODE_NIGHT_NO
            AppSettings.THEME_DARK -> AppCompatDelegate.MODE_NIGHT_YES
            else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
        }
        AppCompatDelegate.setDefaultNightMode(mode)
    }
}
