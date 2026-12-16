package com.hojhz.shilian.ui.common

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.ImageViewCompat
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav

/**
 * 饮食模块共用的小控件工厂（纯代码构建，避免为每行列表项写一个 layout 文件）。
 * 颜色/字号/圆角全部走 res 里的设计 token，自动适配深色模式。
 */
object SlUi {

    fun dp(ctx: Context, v: Int): Int = (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun col(ctx: Context, id: Int): Int = ContextCompat.getColor(ctx, id)

    // ---------- 背景 ----------

    fun shape(ctx: Context, fill: Int, radiusDp: Float = 10f, stroke: Int = 0, strokeDp: Float = 1f): GradientDrawable {
        val d = GradientDrawable()
        d.shape = GradientDrawable.RECTANGLE
        d.setColor(fill)
        d.cornerRadius = dp(ctx, radiusDp.toInt()).toFloat()
        if (stroke != 0) d.setStroke(dp(ctx, strokeDp.toInt()).coerceAtLeast(1), stroke)
        return d
    }

    fun pill(ctx: Context, fill: Int, stroke: Int = 0): GradientDrawable =
        shape(ctx, fill, 999f, stroke)

    fun cardBg(ctx: Context): GradientDrawable =
        shape(ctx, col(ctx, R.color.surface), 14f, col(ctx, R.color.line_subtle))

    // ---------- 文字 ----------

    fun tv(
        ctx: Context, text: CharSequence = "", sizeSp: Float = 15f, color: Int = col(ctx, R.color.text),
        bold: Boolean = false, num: Boolean = false,
    ): TextView {
        val t = TextView(ctx)
        t.text = text
        t.textSize = sizeSp
        t.setTextColor(color)
        t.includeFontPadding = false
        t.typeface = if (bold) Typeface.create("sans-serif-medium", Typeface.BOLD) else Typeface.DEFAULT
        if (num) t.fontFeatureSettings = "tnum"
        return t
    }

    fun lp(w: Int, h: Int, weight: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight)

    fun lpMatch(w: Int = ViewGroup.LayoutParams.MATCH_PARENT, h: Int = ViewGroup.LayoutParams.WRAP_CONTENT): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h)

    fun margins(p: LinearLayout.LayoutParams, l: Int = -1, t: Int = -1, r: Int = -1, b: Int = -1): LinearLayout.LayoutParams {
        if (l >= 0) p.leftMargin = l
        if (t >= 0) p.topMargin = t
        if (r >= 0) p.rightMargin = r
        if (b >= 0) p.bottomMargin = b
        return p
    }

    // ---------- 小件 ----------

    /** 细进度条：底 line，前景 accent，宽度按 pct(0..100) 在父容器宽度确定后设置。 */
    fun meter(ctx: Context, pct: Int, heightDp: Int = 4): LinearLayout {
        val wrap = LinearLayout(ctx)
        wrap.orientation = LinearLayout.HORIZONTAL
        wrap.background = pill(ctx, col(ctx, R.color.line))
        wrap.layoutParams = LinearLayout.LayoutParams(0, dp(ctx, heightDp), 1f)
        val fill = View(ctx)
        fill.background = pill(ctx, col(ctx, R.color.accent))
        val frac = (pct.coerceIn(0, 100)) / 100f
        wrap.addView(fill, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, frac))
        val rest = View(ctx)
        wrap.addView(rest, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f - frac))
        wrap.clipToOutline = true
        return wrap
    }

    /** 药丸 chip：on=true 用 primary 底 + primary_ink 字。 */
    fun chip(ctx: Context, text: String, on: Boolean, onClick: () -> Unit): TextView {
        val t = tv(
            ctx, text, 13f,
            if (on) col(ctx, R.color.primary_ink) else col(ctx, R.color.text),
        )
        t.gravity = Gravity.CENTER
        t.setPadding(dp(ctx, 14), 0, dp(ctx, 14), 0)
        t.minHeight = dp(ctx, 40)
        t.background = if (on) pill(ctx, col(ctx, R.color.primary)) else pill(ctx, col(ctx, R.color.surface), col(ctx, R.color.line))
        t.setOnClickListener { onClick() }
        return t
    }

    /** 白底卡片容器。 */
    fun card(ctx: Context): LinearLayout {
        val c = LinearLayout(ctx)
        c.orientation = LinearLayout.VERTICAL
        c.background = cardBg(ctx)
        c.setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
        return c
    }

    /** 一行列表项的白色圆角底板（rows 容器）。 */
    fun rowsBox(ctx: Context): LinearLayout {
        val c = LinearLayout(ctx)
        c.orientation = LinearLayout.VERTICAL
        c.background = cardBg(ctx)
        c.clipToOutline = true
        return c
    }

    fun divider(ctx: Context): View {
        val v = View(ctx)
        v.setBackgroundColor(col(ctx, R.color.line))
        v.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 1).coerceAtLeast(1))
        return v
    }

    /** 分区标题行：左标题（可选），右侧「查看全部 ›」链接（可选）。 */
    fun sectionHeader(ctx: Context, title: String, action: String? = null, onAction: (() -> Unit)? = null): LinearLayout {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val t = tv(ctx, title, 17f, col(ctx, R.color.text), bold = true)
        row.addView(t, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (action != null) {
            val a = tv(ctx, action, 13f, col(ctx, R.color.accent))
            a.setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
            a.setOnClickListener { onAction?.invoke() }
            row.addView(a)
        }
        return row
    }

    // ---------- 图标（系统符号，无需新资源） ----------

    fun iconText(ctx: Context, glyph: String, sizeSp: Float = 18f, color: Int = col(ctx, R.color.muted)): TextView {
        val t = tv(ctx, glyph, sizeSp, color, bold = true)
        t.gravity = Gravity.CENTER
        return t
    }

    /** 顶部栏：返回箭头 + 居中标题 + 右侧可选操作文字。 */
    fun topBar(ctx: Context, title: String, action: String? = null, onAction: (() -> Unit)? = null, onBack: () -> Unit = { Nav.back() }): LinearLayout {
        val bar = LinearLayout(ctx)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 52))
        val back = iconText(ctx, "‹", 30f, col(ctx, R.color.text))
        back.setPadding(dp(ctx, 8), 0, dp(ctx, 8), 0)
        back.setOnClickListener { onBack() }
        bar.addView(back, LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)))
        val t = tv(ctx, title, 17f, col(ctx, R.color.text), bold = true)
        t.gravity = Gravity.CENTER
        bar.addView(t, lp(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        if (action != null) {
            val a = tv(ctx, action, 15f, col(ctx, R.color.text))
            a.setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 6), dp(ctx, 10))
            a.setOnClickListener { onAction?.invoke() }
            bar.addView(a)
        } else {
            // 占位，保证标题居中
            bar.addView(View(ctx), LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)))
        }
        return bar
    }

    /** 底部固定 CTA 栏（白底 + 顶部细线 + 48dp 主按钮）。 */
    fun actionBar(ctx: Context, text: String, onClick: () -> Unit): LinearLayout {
        val bar = LinearLayout(ctx)
        bar.orientation = LinearLayout.VERTICAL
        bar.background = shape(ctx, col(ctx, R.color.bg), 0f)
        bar.setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 12))
        bar.addView(divider(ctx), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1).also {
            it.bottomMargin = dp(ctx, 10)
        })
        val btn = tv(ctx, text, 15f, col(ctx, R.color.primary_ink), bold = true)
        btn.gravity = Gravity.CENTER
        btn.minHeight = dp(ctx, 48)
        btn.background = shape(ctx, col(ctx, R.color.primary), 10f)
        btn.setOnClickListener { onClick() }
        bar.addView(btn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(ctx, 48)))
        return bar
    }

    fun setIconTint(iv: ImageView, color: Int) {
        ImageViewCompat.setImageTintList(iv, ColorStateList.valueOf(color))
    }

    fun transparent(c: Int): Int = Color.argb(Color.alpha(c), Color.red(c), Color.green(c), Color.blue(c))

    /** 单行省略。 */
    fun ellipsize(t: TextView, maxLines: Int = 1) {
        t.ellipsize = TextUtils.TruncateAt.END
        t.maxLines = maxLines
        t.setSingleLine(maxLines == 1)
    }
}
