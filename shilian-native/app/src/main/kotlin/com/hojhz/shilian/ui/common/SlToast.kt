package com.hojhz.shilian.ui.common

import android.content.Context
import android.view.Gravity
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import com.hojhz.shilian.R

/**
 * 轻提示（Toast 的圆角药丸版）。全局同一时刻只显示一个，避免连点叠成一串。
 */
object SlToast {

    private var current: PopupWindow? = null

    fun show(ctx: Context, msg: String) {
        try {
            current?.dismiss()
            val c = ctx
            val t = SlUi.tv(c, msg, 13f, SlUi.col(c, R.color.primary_ink))
            t.gravity = Gravity.CENTER
            t.setPadding(SlUi.dp(c, 18), SlUi.dp(c, 10), SlUi.dp(c, 18), SlUi.dp(c, 10))
            t.background = SlUi.pill(c, SlUi.col(c, R.color.primary))
            t.elevation = SlUi.dp(c, 4).toFloat()
            val pw = PopupWindow(t, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, false)
            pw.isOutsideTouchable = false
            pw.isFocusable = false
            val root = (c as? android.app.Activity)?.window?.decorView
            if (root != null) {
                pw.showAtLocation(root, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL, 0, SlUi.dp(c, 110))
                current = pw
                t.postDelayed({ try { pw.dismiss() } catch (_: Exception) {} }, 1600)
            }
        } catch (_: Exception) {
        }
    }
}
