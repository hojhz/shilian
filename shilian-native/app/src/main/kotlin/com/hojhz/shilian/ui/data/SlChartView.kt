package com.hojhz.shilian.ui.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.hojhz.shilian.R
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 体重 / 围度折线图（自绘 Canvas，不引图表库）。
 * 支持目标虚线、面积填充、首/中/末 x 轴标签；不足两点时显示提示文案。
 */
class LineChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0,
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val accent = ContextCompat.getColor(context, R.color.accent)
    private val lineColor = ContextCompat.getColor(context, R.color.line)
    private val muted = ContextCompat.getColor(context, R.color.muted)

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = lineColor; strokeWidth = dp(1f); style = Paint.Style.STROKE
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; strokeWidth = dp(2f); style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; style = Paint.Style.FILL
    }
    private val dotRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.FILL
    }
    private val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; alpha = 18; style = Paint.Style.FILL
    }
    private val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; alpha = 72; strokeWidth = dp(1f); style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = muted; textSize = dp(10f)
    }
    private val goalTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; alpha = 190; textSize = dp(10f); textAlign = Paint.Align.RIGHT
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = muted; textSize = dp(13f); textAlign = Paint.Align.CENTER
    }

    private var values: List<Float> = emptyList()
    private var labels: List<String> = emptyList()
    private var goal: Float? = null
    private var goalText: String = ""
    private var hint: String = "记两次就能看趋势了"
    private var fillArea: Boolean = false
    private var showDots: Boolean = true
    private var format: (Float) -> String = { String.format(Locale.US, "%.1f", it) }

    fun setData(
        values: List<Float>,
        labels: List<String>,
        goal: Float? = null,
        goalText: String = "",
        hint: String = "",
        fillArea: Boolean = false,
        showDots: Boolean = true,
        format: (Float) -> String = { String.format(Locale.US, "%.1f", it) },
    ) {
        this.values = values
        this.labels = labels
        this.goal = goal
        this.goalText = goalText
        this.hint = hint
        this.fillArea = fillArea
        this.showDots = showDots
        this.format = format
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        if (values.size < 2) {
            if (values.isEmpty()) {
                if (hint.isNotEmpty()) canvas.drawText(hint, w / 2f, h / 2f + dp(4f), hintPaint)
                return
            }
            if (hint.isNotEmpty()) {
                canvas.drawText(hint, w / 2f, h / 2f + dp(4f), hintPaint)
                return
            }
        }

        val left = dp(44f)
        val right = dp(8f)
        val top = dp(12f)
        val bottom = h - dp(20f)
        val plotW = w - left - right
        val plotH = bottom - top
        if (plotW <= 0f || plotH <= 0f) return

        var hi = values.maxOrNull() ?: 0f
        var lo = values.minOrNull() ?: 0f
        goal?.let {
            hi = max(hi, it)
            lo = min(lo, it)
        }
        if (hi - lo < 0.5f) {
            hi += 0.5f
            lo -= 0.5f
        }
        val pad = (hi - lo) * 0.12f
        hi += pad
        lo -= pad
        val range = (hi - lo).coerceAtLeast(0.0001f)

        fun y(v: Float): Float = bottom - ((v - lo) / range) * plotH
        fun x(i: Int): Float =
            if (values.size == 1) left + plotW / 2f
            else left + (i.toFloat() / (values.size - 1)) * plotW

        for (i in 0..2) {
            val yy = top + plotH * i / 2f
            canvas.drawLine(left, yy, w - right, yy, gridPaint)
        }

        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText(format(hi), 0f, top + dp(4f), textPaint)
        canvas.drawText(format(lo), 0f, bottom + dp(3f), textPaint)

        goal?.let { g ->
            val gy = y(g)
            if (gy in top..bottom) {
                canvas.drawLine(left, gy, w - right, gy, goalPaint)
                if (goalText.isNotEmpty()) {
                    canvas.drawText(
                        goalText,
                        w - right - dp(2f),
                        (gy - dp(4f)).coerceAtLeast(top + dp(10f)),
                        goalTextPaint
                    )
                }
            }
        }

        val path = Path()
        val pts = ArrayList<Pair<Float, Float>>()
        values.forEachIndexed { i, v ->
            val px = x(i)
            val py = y(v)
            pts.add(px to py)
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }

        if (fillArea && pts.size >= 2) {
            val area = Path()
            area.moveTo(pts.first().first, bottom)
            pts.forEach { area.lineTo(it.first, it.second) }
            area.lineTo(pts.last().first, bottom)
            area.close()
            canvas.drawPath(area, areaPaint)
        }
        if (pts.size >= 2) canvas.drawPath(path, linePaint)

        if (showDots) {
            pts.forEachIndexed { i, p ->
                val isLast = i == pts.size - 1
                val r = if (isLast) dp(3.6f) else dp(2.4f)
                canvas.drawCircle(p.first, p.second, r + dp(1.5f), dotRingPaint)
                canvas.drawCircle(p.first, p.second, r, dotPaint)
            }
        }

        if (labels.isNotEmpty()) {
            textPaint.textAlign = Paint.Align.LEFT
            canvas.drawText(labels.first(), left, h - dp(4f), textPaint)
            if (labels.size >= 3) {
                textPaint.textAlign = Paint.Align.CENTER
                canvas.drawText(labels[labels.size / 2], left + plotW / 2f, h - dp(4f), textPaint)
            }
            textPaint.textAlign = Paint.Align.RIGHT
            canvas.drawText(labels.last(), w - right, h - dp(4f), textPaint)
            textPaint.textAlign = Paint.Align.LEFT
        }
    }
}

/**
 * 热量 / 训练柱状图（自绘 Canvas）。
 * 支持目标虚线、平均线、超目标变色、隔日 x 标签、空数据提示。
 */
class BarChartView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0,
) : View(context, attrs, defStyle) {

    private val density = resources.displayMetrics.density
    private fun dp(v: Float): Float = v * density

    private val accent = ContextCompat.getColor(context, R.color.accent)
    private val warning = ContextCompat.getColor(context, R.color.warning)
    private val lineColor = ContextCompat.getColor(context, R.color.line)
    private val muted = ContextCompat.getColor(context, R.color.muted)

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = lineColor; strokeWidth = dp(1f); style = Paint.Style.STROKE
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val goalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; alpha = 72; strokeWidth = dp(1f); style = Paint.Style.STROKE
        pathEffect = DashPathEffect(floatArrayOf(dp(4f), dp(4f)), 0f)
    }
    private val lineTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = accent; alpha = 190; textSize = dp(10f); textAlign = Paint.Align.RIGHT
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = muted; textSize = dp(9f); textAlign = Paint.Align.CENTER
    }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = muted; textSize = dp(13f); textAlign = Paint.Align.CENTER
    }
    private val rect = RectF()

    private var values: List<Float> = emptyList()
    private var labels: List<String> = emptyList()
    private var goal: Float? = null
    private var goalText: String = ""
    private var avgLine: Float? = null
    private var avgText: String = ""
    private var highlightLast: Boolean = true
    private var maxFloor: Float = 0f
    private var overGoalColor: Boolean = false
    private var everyOtherLabel: Boolean = false
    private var emptyHint: String = ""
    private var format: (Float) -> String = { it.roundToInt().toString() }

    fun setData(
        values: List<Float>,
        labels: List<String>,
        goal: Float? = null,
        goalText: String = "",
        avgLine: Float? = null,
        avgText: String = "",
        highlightLast: Boolean = true,
        maxFloor: Float = 0f,
        overGoalColor: Boolean = false,
        everyOtherLabel: Boolean = false,
        emptyHint: String = "",
        format: (Float) -> String = { it.roundToInt().toString() },
    ) {
        this.values = values
        this.labels = labels
        this.goal = goal
        this.goalText = goalText
        this.avgLine = avgLine
        this.avgText = avgText
        this.highlightLast = highlightLast
        this.maxFloor = maxFloor
        this.overGoalColor = overGoalColor
        this.everyOtherLabel = everyOtherLabel
        this.emptyHint = emptyHint
        this.format = format
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        if (values.isEmpty()) {
            if (emptyHint.isNotEmpty()) canvas.drawText(emptyHint, w / 2f, h / 2f + dp(4f), hintPaint)
            return
        }

        val top = dp(12f)
        val bottom = h - dp(20f)
        val plotH = bottom - top
        if (plotH <= 0f) return

        var maxVal = values.maxOrNull() ?: 0f
        goal?.let { maxVal = max(maxVal, it) }
        avgLine?.let { maxVal = max(maxVal, it) }
        maxVal = max(maxVal, maxFloor)
        if (maxVal <= 0f) maxVal = 1f

        canvas.drawLine(0f, top, w, top, gridPaint)
        canvas.drawLine(0f, bottom, w, bottom, gridPaint)

        if (values.all { it <= 0f }) {
            if (emptyHint.isNotEmpty()) {
                canvas.drawText(emptyHint, w / 2f, top + plotH / 2f + dp(4f), hintPaint)
            }
            drawXLabels(canvas, w, h)
            return
        }

        val slot = w / values.size
        val barW = slot * 0.62f
        values.forEachIndexed { i, v ->
            val isLast = i == values.size - 1
            val x = i * slot + (slot - barW) / 2f
            if (v > 0f) {
                val bh = max((v / maxVal) * plotH, dp(2f))
                rect.set(x, bottom - bh, x + barW, bottom)
                val over = overGoalColor && goal != null && v > goal!!
                barPaint.color = if (over) warning else accent
                barPaint.alpha = if (highlightLast && isLast) 255 else 200
                canvas.drawRoundRect(rect, dp(3f), dp(3f), barPaint)
            } else {
                barPaint.color = accent
                barPaint.alpha = 40
                rect.set(x, bottom - dp(2f), x + barW, bottom)
                canvas.drawRoundRect(rect, dp(2f), dp(2f), barPaint)
            }
        }

        goal?.let { g ->
            val gy = bottom - (g / maxVal) * plotH
            if (gy in top..bottom) {
                canvas.drawLine(0f, gy, w, gy, goalPaint)
                if (goalText.isNotEmpty()) {
                    canvas.drawText(
                        goalText,
                        w - dp(2f),
                        (gy - dp(4f)).coerceAtLeast(top + dp(10f)),
                        lineTextPaint
                    )
                }
            }
        }

        avgLine?.let { a ->
            val ay = bottom - (a / maxVal) * plotH
            if (ay in top..bottom) {
                canvas.drawLine(0f, ay, w, ay, goalPaint)
                if (avgText.isNotEmpty()) {
                    canvas.drawText(
                        avgText,
                        w - dp(2f),
                        (ay - dp(4f)).coerceAtLeast(top + dp(10f)),
                        lineTextPaint
                    )
                }
            }
        }

        drawXLabels(canvas, w, h)
    }

    private fun drawXLabels(canvas: Canvas, w: Float, h: Float) {
        if (labels.isEmpty()) return
        val n = values.size
        val slot = w / n.coerceAtLeast(1)
        labels.forEachIndexed { i, s ->
            val show = !everyOtherLabel || i % 2 == 0 || i == n - 1
            if (!show) return@forEachIndexed
            val cx = i * slot + slot / 2f
            canvas.drawText(s, cx, h - dp(4f), textPaint)
        }
    }
}
