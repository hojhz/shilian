package com.hojhz.shilian.ui.home

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlStore
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.data.SlPlan
import com.hojhz.shilian.data.SlTrain
import com.hojhz.shilian.ui.common.SlUi
import com.hojhz.shilian.ui.common.SlUi.dp
import com.hojhz.shilian.ui.common.SlUi.lp
import com.hojhz.shilian.ui.common.SlUi.tv
import com.hojhz.shilian.ui.meal.MealAddFragment
import com.hojhz.shilian.ui.meal.MealLogFragment
import com.hojhz.shilian.ui.meal.MealSearchFragment
import com.hojhz.shilian.ui.train.TrainFragment
import com.hojhz.shilian.ui.train.TrainSessionFragment

/**
 * 今日（tag: home）—— 真实数据版。
 * 顶部问候 → 热量预算卡（剩余/目标/已摄入 + 环形进度）→ 三大宏 → 今日训练卡
 * → 今日饮食最近 3 条 → 记录一餐 CTA；点饮食记录进 MealLogFragment。
 */
class HomeFragment : Fragment() {

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(SlUi.col(ctx, R.color.bg))
        fill(root, ctx)
        return root
    }

    override fun onResume() {
        super.onResume()
        // 数据可能变了（记了一餐/体重/训练）：只重建 root 的子视图。
        // 严禁替换 Fragment 的 root 视图本身 —— 那样 FragmentManager 记录的 mView 就不在容器里，
        // 之后 Nav.go 新加的页面会被插到旧视图后面（index = -1+1 = 0），表现为「点了没反应」。
        refresh()
    }

    private fun refresh() {
        val root = view as? LinearLayout ?: return
        val y = (root.getChildAt(0) as? ScrollView)?.scrollY ?: 0
        root.removeAllViews()
        fill(root, requireContext())
        val newScroll = root.getChildAt(0) as? ScrollView
        newScroll?.post { newScroll.scrollTo(0, y) }
    }

    /** 往 root 里填充页面内容（root 由 Fragment 持有并由 FragmentManager 管理，不在这里新建/替换）。 */
    private fun fill(root: LinearLayout, ctx: Context) {
        val scroll = ScrollView(ctx)
        scroll.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        scroll.isFillViewport = true
        val page = LinearLayout(ctx)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 16), dp(ctx, 24))
        scroll.addView(page, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll)

        val k = SlData.today()
        val sum = SlData.daySum(k)
        val goal = SlData.goal()
        val tot = sum.total
        val burn = burnFor(k)
        val left = Math.max(0, goal.kcal + burn - tot.kcal)
        val pct = if (goal.kcal > 0) Math.min(100, Math.round(tot.kcal * 100.0 / goal.kcal).toInt()) else 0

        // ---- 顶部日期 + 问候 ----
        val c = java.util.Calendar.getInstance()
        val wd = listOf("周日", "周一", "周二", "周三", "周四", "周五", "周六")
        val dateLine = "${c.get(java.util.Calendar.MONTH) + 1} 月 ${c.get(java.util.Calendar.DAY_OF_MONTH)} 日 ${wd[c.get(java.util.Calendar.DAY_OF_WEEK) - 1]}"
        val topRow = LinearLayout(ctx)
        topRow.orientation = LinearLayout.HORIZONTAL
        topRow.gravity = Gravity.CENTER_VERTICAL
        topRow.addView(tv(ctx, "今日", 20f, SlUi.col(ctx, R.color.text), bold = true), lp(0, WRAP_CONTENT, 1f))
        topRow.addView(tv(ctx, dateLine, 13f, SlUi.col(ctx, R.color.muted)))
        topRow.minimumHeight = dp(ctx, 40)
        page.addView(topRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val greet = tv(
            ctx,
            if (tot.kcal > 0) "今天还剩 ${SlData.nf(left)} 千卡" else "今天还没记，先记一餐",
            28f, SlUi.col(ctx, R.color.text), bold = true,
        )
        page.addView(greet, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 6) })
        val subLine = "目标 ${SlData.nf(goal.kcal)} ｜ 已摄入 ${SlData.nf(tot.kcal)}" + if (burn > 0) " ｜ 运动抵扣 ${SlData.nf(burn)}" else ""
        page.addView(tv(ctx, subLine, 13f, SlUi.col(ctx, R.color.muted)), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also {
            it.topMargin = dp(ctx, 6)
        })

        // ---- 热量预算卡 ----
        val card = SlUi.card(ctx)
        card.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 16) }
        val cardRow = LinearLayout(ctx)
        cardRow.orientation = LinearLayout.HORIZONTAL
        cardRow.gravity = Gravity.CENTER_VERTICAL
        val main = LinearLayout(ctx)
        main.orientation = LinearLayout.VERTICAL
        main.addView(tv(ctx, "热量预算", 13f, SlUi.col(ctx, R.color.muted)))
        val big = LinearLayout(ctx)
        big.orientation = LinearLayout.HORIZONTAL
        big.gravity = Gravity.BOTTOM
        big.setPadding(0, dp(ctx, 2), 0, 0)
        big.addView(tv(ctx, SlData.nf(left), 44f, SlUi.col(ctx, R.color.text), bold = true, num = true))
        big.addView(tv(ctx, " kcal 可用", 13f, SlUi.col(ctx, R.color.muted)).also { it.setPadding(0, 0, 0, dp(ctx, 6)) })
        main.addView(big)
        main.addView(SlUi.meter(ctx, pct, 5), LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 5)).also { it.topMargin = dp(ctx, 12) })
        val notes = LinearLayout(ctx)
        notes.orientation = LinearLayout.HORIZONTAL
        notes.setPadding(0, dp(ctx, 7), 0, 0)
        notes.addView(tv(ctx, "已摄入 ${SlData.nf(tot.kcal)}", 11f, SlUi.col(ctx, R.color.muted)), lp(0, WRAP_CONTENT, 1f))
        notes.addView(tv(ctx, "目标 ${SlData.nf(goal.kcal)}", 11f, SlUi.col(ctx, R.color.muted)))
        main.addView(notes)
        cardRow.addView(main, lp(0, WRAP_CONTENT, 1f))
        val ring = RingView(ctx, pct)
        cardRow.addView(ring, LinearLayout.LayoutParams(dp(ctx, 92), dp(ctx, 92)).also { it.leftMargin = dp(ctx, 16) })
        card.addView(cardRow)
        page.addView(card)

        // ---- 三大宏 ----
        val macroGrid = LinearLayout(ctx)
        macroGrid.orientation = LinearLayout.HORIZONTAL
        macroGrid.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.line), 10f)
        val mset = listOf(
            Triple("蛋白质", tot.p, goal.p),
            Triple("碳水", tot.c, goal.c),
            Triple("脂肪", tot.f, goal.f),
        )
        mset.forEachIndexed { i, m ->
            val cell = LinearLayout(ctx)
            cell.orientation = LinearLayout.VERTICAL
            cell.setBackgroundColor(SlUi.col(ctx, R.color.surface))
            cell.setPadding(dp(ctx, 12), dp(ctx, 14), dp(ctx, 12), dp(ctx, 14))
            cell.addView(tv(ctx, m.first, 11f, SlUi.col(ctx, R.color.muted)))
            val v = LinearLayout(ctx)
            v.orientation = LinearLayout.HORIZONTAL
            v.gravity = Gravity.BOTTOM
            v.setPadding(0, dp(ctx, 5), 0, 0)
            v.addView(tv(ctx, "${SlData.r0(m.second)}", 17f, SlUi.col(ctx, R.color.text), bold = true, num = true))
            v.addView(tv(ctx, " / ${m.third.toInt()} g", 11f, SlUi.col(ctx, R.color.muted)))
            cell.addView(v)
            macroGrid.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).also {
                if (i > 0) it.leftMargin = dp(ctx, 1)
            })
        }
        page.addView(macroGrid, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 12) })

        // ---- 今日训练：按当前计划的 wd 找到今天该练的训练日（SlPlan.load()）----
        val trainHead = SlUi.sectionHeader(ctx, "今日训练", "查看计划") {
            Nav.switchTab(Nav.Entry("train") { TrainFragment() })
        }
        page.addView(trainHead, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 44)).also { it.topMargin = dp(ctx, 10) })
        val sess = SlUi.card(ctx)
        sess.addView(tv(ctx, "训练", 11f, SlUi.col(ctx, R.color.muted)))

        val plan = SlPlan.load()
        val todayWd = ((c.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7)   // 周一 = 0，与 SlPlan.WD 对齐
        val planDay = plan.days.firstOrNull { it.wd == todayWd }
        if (planDay != null && planDay.ex.isNotEmpty()) {
            val sObj = SlTrain.get(k)?.takeIf { it.optString("d") == planDay.id }
            val done = sObj?.let { SlTrain.totalDone(it) } ?: 0
            val target = sObj?.let { SlTrain.totalTarget(it) } ?: planDay.ex.sumOf { it.sets }
            val mins = SlPlan.minutes(planDay)
            val kcalDay = SlPlan.kcal(planDay)

            val sessTitle = tv(ctx, planDay.nm, 17f, SlUi.col(ctx, R.color.text), bold = true)
            sessTitle.setPadding(0, dp(ctx, 3), 0, dp(ctx, 4))
            sessTitle.maxLines = 2
            sess.addView(sessTitle)
            sess.addView(tv(ctx, "${planDay.ex.size} 个动作 · $mins 分钟 · 约 $kcalDay kcal", 13f, SlUi.col(ctx, R.color.muted)))

            val stats = LinearLayout(ctx)
            stats.orientation = LinearLayout.HORIZONTAL
            stats.setPadding(0, dp(ctx, 12), 0, 0)
            val s1 = statCell(ctx, "$done / $target", "已完成组数")
            val s2 = statCell(ctx, "$mins 分", "预计时长")
            val s3 = statCell(ctx, "$kcalDay", "预计消耗 kcal")
            stats.addView(s1.first, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            stats.addView(s2.first, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            stats.addView(s3.first, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            sess.addView(stats)

            val goText = when {
                target > 0 && done >= target -> "已完成"
                done > 0 -> "继续训练 · 还剩 ${target - done} 组"
                else -> "开始训练"
            }
            val go = tv(ctx, goText, 15f, SlUi.col(ctx, R.color.primary_ink), bold = true)
            go.gravity = Gravity.CENTER
            go.minHeight = dp(ctx, 44)
            go.isSingleLine = true
            go.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.primary), 10f)
            go.setOnClickListener {
                Nav.go(Nav.Entry("train_session") { TrainSessionFragment.newInstance(planDay.id) })
            }
            sess.addView(go, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 44)).also { it.topMargin = dp(ctx, 14) })
        } else {
            val noEx = planDay != null      // 今天有计划，但这个训练日一个动作都没排
            val sessTitle = tv(ctx, if (noEx) (planDay?.nm ?: "训练日") else "今天休息", 17f, SlUi.col(ctx, R.color.text), bold = true)
            sessTitle.setPadding(0, dp(ctx, 3), 0, dp(ctx, 4))
            sess.addView(sessTitle)
            var nextText = if (noEx) "这个训练日还没排动作，点这里去训练页加动作"
            else "当前计划还没排训练日，点这里去排"
            if (!noEx) {
                // 下一个训练日（按星期往后找）
                for (off in 1..7) {
                    val wd = (todayWd + off) % 7
                    val d = plan.days.firstOrNull { it.wd == wd }
                    if (d != null) {
                        nextText = "下一个训练日：${SlPlan.WD[wd]} · ${d.nm}"
                        break
                    }
                }
            }
            sess.addView(tv(ctx, nextText, 13f, SlUi.col(ctx, R.color.muted)))
        }
        sess.setOnClickListener {
            if (planDay != null && planDay.ex.isNotEmpty()) {
                Nav.go(Nav.Entry("train_session") { TrainSessionFragment.newInstance(planDay.id) })
            } else {
                Nav.switchTab(Nav.Entry("train") { TrainFragment() })
            }
        }
        page.addView(sess)

        // ---- 今日饮食 ----
        val dietHead = SlUi.sectionHeader(ctx, "今日饮食", "全部记录") {
            Nav.go(Nav.Entry("meal_log") { MealLogFragment.newInstance(k) })
        }
        page.addView(dietHead, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 44)).also { it.topMargin = dp(ctx, 6) })
        val rows = SlUi.rowsBox(ctx)
        val list = sum.list
        if (list.isEmpty()) {
            val empty = LinearLayout(ctx)
            empty.orientation = LinearLayout.HORIZONTAL
            empty.gravity = Gravity.CENTER_VERTICAL
            empty.minimumHeight = dp(ctx, 56)
            empty.setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 14), dp(ctx, 12))
            val mid = LinearLayout(ctx)
            mid.orientation = LinearLayout.VERTICAL
            mid.addView(tv(ctx, "今天还没记录", 15f, SlUi.col(ctx, R.color.text)))
            mid.addView(tv(ctx, "点这里记第一餐", 11f, SlUi.col(ctx, R.color.muted)).also { it.setPadding(0, dp(ctx, 2), 0, 0) })
            empty.addView(mid, lp(0, WRAP_CONTENT, 1f))
            empty.addView(tv(ctx, "0 kcal", 13f, SlUi.col(ctx, R.color.muted), num = true))
            empty.setOnClickListener {
                Nav.go(Nav.Entry("meal_add") { MealAddFragment.newInstance(k, SlData.guessGrp(), "") })
            }
            rows.addView(empty)
        } else {
            list.takeLast(3).forEachIndexed { i, m ->
                if (i > 0) rows.addView(SlUi.divider(ctx))
                val row = LinearLayout(ctx)
                row.orientation = LinearLayout.HORIZONTAL
                row.gravity = Gravity.CENTER_VERTICAL
                row.minimumHeight = dp(ctx, 56)
                row.setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
                row.foreground = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_ripple_row)
                row.addView(tv(ctx, m.time, 11f, SlUi.col(ctx, R.color.muted), num = true), LinearLayout.LayoutParams(dp(ctx, 42), WRAP_CONTENT))
                val mid = LinearLayout(ctx)
                mid.orientation = LinearLayout.VERTICAL
                mid.addView(tv(ctx, m.nm, 15f, SlUi.col(ctx, R.color.text)).also { SlUi.ellipsize(it) })
                mid.addView(tv(ctx, SlData.grpName(m.grp), 11f, SlUi.col(ctx, R.color.muted)).also { it.setPadding(0, dp(ctx, 2), 0, 0) })
                row.addView(mid, lp(0, WRAP_CONTENT, 1f).also { it.leftMargin = dp(ctx, 8); it.rightMargin = dp(ctx, 8) })
                row.addView(tv(ctx, "${SlData.nf(m.kcal)} kcal", 13f, SlUi.col(ctx, R.color.muted), num = true))
                row.setOnClickListener {
                    Nav.go(Nav.Entry("meal_log") { MealLogFragment.newInstance(k) })
                }
                rows.addView(row)
            }
        }
        page.addView(rows)

        // ---- CTA ----
        val cta = LinearLayout(ctx)
        cta.orientation = LinearLayout.HORIZONTAL
        cta.gravity = Gravity.CENTER
        cta.minimumHeight = dp(ctx, 48)
        cta.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.primary), 10f)
        cta.addView(SlUi.iconText(ctx, "+", 18f, SlUi.col(ctx, R.color.primary_ink)))
        cta.addView(tv(ctx, "记录一餐", 15f, SlUi.col(ctx, R.color.primary_ink), bold = true).also {
            it.setPadding(dp(ctx, 7), 0, 0, 0)
        })
        cta.setOnClickListener {
            Nav.go(Nav.Entry("meal_add") { MealAddFragment.newInstance(k, SlData.guessGrp(), "") })
        }
        page.addView(cta, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 48)).also { it.topMargin = dp(ctx, 18) })
    }

    private fun statCell(ctx: Context, value: String, label: String): Pair<View, TextView> {
        val col = LinearLayout(ctx)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        val v = tv(ctx, value, 15f, SlUi.col(ctx, R.color.text), bold = true, num = true)
        v.gravity = Gravity.CENTER
        col.addView(v)
        val l = tv(ctx, label, 11f, SlUi.col(ctx, R.color.muted))
        l.gravity = Gravity.CENTER
        col.addView(l)
        return col to v
    }

    /** 今日运动抵扣：优先读训练模块写入的 sl.burn.<日期>，其次 Health Connect 的 sl.burn.hc.<日期>。 */
    private fun burnFor(k: String): Int {
        // 统一走 SlHealth.burnFor：它会在 Health Connect 被关掉时忽略 hc 值，并与数据页/导出保持一致
        return com.hojhz.shilian.core.SlHealth.burnFor(k)
    }

    /** 92dp 环形进度：底 line，前景 accent，中心显示百分比。 */
    private class RingView(ctx: Context, private val pct: Int) : View(ctx) {
        private val stroke = dp(ctx, 6).toFloat()
        private val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke; color = SlUi.col(ctx, R.color.line); strokeCap = Paint.Cap.ROUND
        }
        private val fg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = stroke; color = SlUi.col(ctx, R.color.accent); strokeCap = Paint.Cap.ROUND
        }
        private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SlUi.col(ctx, R.color.text); textAlign = Paint.Align.CENTER; typeface = android.graphics.Typeface.DEFAULT_BOLD
            textSize = dp(ctx, 17).toFloat()
        }
        private val sub = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = SlUi.col(ctx, R.color.muted); textAlign = Paint.Align.CENTER
            textSize = dp(ctx, 10).toFloat()
        }
        private val rect = RectF()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val pad = stroke / 2f
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawArc(rect, 0f, 360f, false, bg)
            canvas.drawArc(rect, -90f, 360f * pct / 100f, false, fg)
            val cx = width / 2f
            val cy = height / 2f
            canvas.drawText("$pct%", cx, cy + txt.textSize * 0.35f, txt)
            canvas.drawText("进度", cx, cy + txt.textSize * 0.35f + sub.textSize + dp(context, 2), sub)
        }
    }
}
