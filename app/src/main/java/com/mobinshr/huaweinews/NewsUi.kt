package com.mobinshr.huaweinews

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.widget.Button

/** Shared native styling; no extra UI framework dependency is added. */
object NewsUi {
    fun surfaceCard(context: Context, radiusDp: Int = 20): GradientDrawable =
        GradientDrawable().apply {
            setColor(context.getColor(R.color.surface))
            cornerRadius = dp(context, radiusDp).toFloat()
            setStroke(dp(context, 1), context.getColor(R.color.outline))
        }

    private fun buttonBackground(context: Context, primary: Boolean): GradientDrawable =
        GradientDrawable().apply {
            setColor(context.getColor(if (primary) R.color.blue_700 else R.color.blue_50))
            cornerRadius = dp(context, 15).toFloat()
            if (!primary) setStroke(dp(context, 1), context.getColor(R.color.outline))
        }

    fun styleButton(button: Button, primary: Boolean) {
        val context = button.context
        button.isAllCaps = false
        button.textSize = 13f
        button.setTextColor(context.getColor(if (primary) R.color.white else R.color.text_primary))
        button.backgroundTintList = null
        button.background = buttonBackground(context, primary)
        button.minimumHeight = dp(context, 46)
        button.minHeight = dp(context, 46)
        button.setPadding(dp(context, 12), 0, dp(context, 12), 0)
        button.elevation = dp(context, 1).toFloat()
    }

    private fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
