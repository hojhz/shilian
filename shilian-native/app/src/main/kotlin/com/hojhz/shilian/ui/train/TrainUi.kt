package com.hojhz.shilian.ui.train

import android.content.Context
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import java.util.Locale

/** 训练模块内部小工具（只在本包使用）。 */

internal fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

internal fun Fragment.dp(v: Int): Int = requireContext().dp(v)

internal fun Context.colorOf(res: Int): Int = ContextCompat.getColor(this, res)

internal fun Fragment.colorOf(res: Int): Int = requireContext().colorOf(res)

internal fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}

internal fun Fragment.toast(msg: String) {
    context?.toast(msg)
}

/** 重量显示：整数不带小数，否则保留 1 位。 */
internal fun fmtKg(kg: Double): String =
    if (kg == Math.floor(kg)) kg.toInt().toString() else String.format(Locale.US, "%.1f", kg)

internal fun round1(v: Double): Double = Math.round(v * 10) / 10.0

/** 药丸 chip 的选中态（背景 + 文字色）。 */
internal fun TextView.paintChip(on: Boolean) {
    setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_chip)
    setTextColor(ContextCompat.getColor(context, if (on) R.color.primary_ink else R.color.text))
}

/** 行末分割线：最后一行隐藏。 */
internal fun android.view.View.showDivider(show: Boolean) {
    visibility = if (show) android.view.View.VISIBLE else android.view.View.GONE
}
