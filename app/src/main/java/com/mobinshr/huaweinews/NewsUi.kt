package com.mobinshr.huaweinews

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.widget.Button

/** Shared visual language for every screen in the app. */
object NewsUi {
    fun surfaceCard(context: Context, radiusDp: Int = 22): GradientDrawable =
        GradientDrawable().apply {
            setColor(context.getColor(R.color.surface))
            cornerRadius = dp(context, radiusDp).toFloat()
            setStroke(dp(context, 1), context.getColor(R.color.outline))
        }

    fun popupPanel(context: Context): GradientDrawable =
        GradientDrawable().apply {
            setColor(context.getColor(R.color.surface))
            cornerRadius = dp(context, 22).toFloat()
            setStroke(dp(context, 1), context.getColor(R.color.outline))
        }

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
            setColor(context.getColor(R.color.blue_50))
            cornerRadius = dp(context, 13).toFloat()
        }

    fun tagBackground(context: Context): GradientDrawable =
        GradientDrawable().apply {
            setColor(context.getColor(R.color.blue_50))
            cornerRadius = dp(context, 9).toFloat()
        }

    private fun buttonBackground(context: Context, primary: Boolean): GradientDrawable =
        GradientDrawable().apply {
            setColor(context.getColor(if (primary) R.color.blue_700 else R.color.blue_50))
            cornerRadius = dp(context, 16).toFloat()
            if (!primary) setStroke(dp(context, 1), context.getColor(R.color.outline))
        }

    fun styleButton(button: Button, primary: Boolean) {
        val context = button.context
        button.isAllCaps = false
        button.textSize = 13f
        button.includeFontPadding = false
        button.setTextColor(context.getColor(if (primary) R.color.white else R.color.text_primary))
        button.backgroundTintList = null
        button.background = RippleDrawable(
            ColorStateList.valueOf(
                if (primary) 0x26FFFFFF else 0x18000000
            ),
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
