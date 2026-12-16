package com.hojhz.shilian.ui.meal

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.ui.common.SlUi
import com.hojhz.shilian.ui.common.SlUi.dp
import com.hojhz.shilian.ui.common.SlUi.lp
import com.hojhz.shilian.ui.common.SlUi.tv

/**
 * 饮食记录（tag: meal_log）
 * args: date=YYYY-MM-DD（可选，默认今天）
 *
 * 日期 chip（今天/昨天/前天/更早）→ 当日合计卡（已摄入/目标/还剩 + 三大宏进度条）
 * → 早餐/午餐/加餐/晚餐四组（记录行点进编辑；空餐次显示添加入口）→ 底部「记录一餐」CTA。
 */
class MealLogFragment : Fragment() {

    private var dateKey: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val d = arguments?.getString("date") ?: ""
        dateKey = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(d) && SlData.parseKeyOrNull(d) != null) d else SlData.today()
    }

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
        // 从记录一餐/搜索返回时数据可能变了：重建内容。
        // 只重建 root 的子视图 —— 绝不能替换 Fragment 的 root 视图本身，
        // 否则 FragmentManager 记录的 mView 不在容器里，后续 Nav.go 的新页面会被插到旧视图后面，点了没反应。
        refresh()
    }

    private fun refresh() {
        val root = view as? LinearLayout ?: return
        val scroll = (0 until root.childCount)
            .map { root.getChildAt(it) }
            .firstOrNull { it is ScrollView } as? ScrollView
        val y = scroll?.scrollY ?: 0
        root.removeAllViews()
        fill(root, requireContext())
        val ns = (0 until root.childCount)
            .map { root.getChildAt(it) }
            .firstOrNull { it is ScrollView } as? ScrollView
        ns?.post { ns.scrollTo(0, y) }
    }

    private fun fill(root: LinearLayout, ctx: android.content.Context) {
        // 顶栏：返回 + 标题
        val top = LinearLayout(ctx)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(ctx, 8), 0, dp(ctx, 16), 0)
        top.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 52))
        val back = SlUi.iconText(ctx, "‹", 30f, SlUi.col(ctx, R.color.text))
        // meal_log 偶尔会作为栈底（冷启动/重置进来）：没有上一页就回今日 tab，不能什么都不发生
        back.setOnClickListener {
            if (!Nav.back()) {
                Nav.switchTab(Nav.Entry("home") { com.hojhz.shilian.ui.home.HomeFragment() })
            }
        }
        top.addView(back, LinearLayout.LayoutParams(dp(ctx, 44), dp(ctx, 44)))
        top.addView(tv(ctx, "饮食记录", 17f, SlUi.col(ctx, R.color.text), bold = true), lp(0, WRAP_CONTENT, 1f))
        root.addView(top)

        // 滚动区
        val scroll = ScrollView(ctx)
        scroll.isFillViewport = true
        scroll.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        val page = LinearLayout(ctx)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(ctx, 16), dp(ctx, 4), dp(ctx, 16), dp(ctx, 24))
        scroll.addView(page, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll)

        val goal = SlData.goal()
        val sum = SlData.daySum(dateKey)
        val tot = sum.total
        val left = Math.max(0, goal.kcal - tot.kcal)

        // ---- 日期 chips ----
        val chipsRow = LinearLayout(ctx)
        chipsRow.orientation = LinearLayout.HORIZONTAL
        chipsRow.setPadding(dp(ctx, 16), dp(ctx, 4), dp(ctx, 16), dp(ctx, 12))
        val today = SlData.today()
        val base = listOf(today, SlData.addDays(today, -1), SlData.addDays(today, -2))
        val days = if (base.contains(dateKey)) base else listOf(dateKey, SlData.addDays(dateKey, 1), SlData.addDays(dateKey, 2))
        val hs = HorizontalScrollView(ctx)
        hs.isHorizontalScrollBarEnabled = false
        hs.isFillViewport = true
        hs.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        chipsRow.addView(SlUi.chip(ctx, chipLabel(days[0]), days[0] == dateKey) { openDate(days[0]) })
        for (i in 1 until days.size) {
            chipsRow.addView(SlUi.chip(ctx, chipLabel(days[i]), days[i] == dateKey) { openDate(days[i]) },
                lp(WRAP_CONTENT, WRAP_CONTENT).also { it.leftMargin = dp(ctx, 8) })
        }
        chipsRow.addView(SlUi.chip(ctx, "更早", false) { openDate(SlData.addDays(dateKey, -1)) },
            lp(WRAP_CONTENT, WRAP_CONTENT).also { it.leftMargin = dp(ctx, 8) })
        hs.addView(chipsRow)
        // 日期切换放在滚动内容顶部（原来加在 root 上会跑到列表底部、压在底栏上面）
        page.addView(hs, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 4) })

        // ---- 当日合计卡 ----
        val card = SlUi.card(ctx)
        card.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.addView(tv(ctx, "已摄入 ${SlData.nf(tot.kcal)} kcal", 13f, SlUi.col(ctx, R.color.muted)), lp(0, WRAP_CONTENT, 1f))
        head.addView(tv(ctx, "目标 ${SlData.nf(goal.kcal)}", 13f, SlUi.col(ctx, R.color.muted)))
        card.addView(head)

        val bigRow = LinearLayout(ctx)
        bigRow.orientation = LinearLayout.HORIZONTAL
        bigRow.gravity = Gravity.BOTTOM
        bigRow.setPadding(0, dp(ctx, 4), 0, 0)
        bigRow.addView(tv(ctx, SlData.nf(tot.kcal), 28f, SlUi.col(ctx, R.color.text), bold = true, num = true))
        bigRow.addView(tv(ctx, " kcal", 13f, SlUi.col(ctx, R.color.muted)).also { it.setPadding(0, 0, 0, dp(ctx, 3)) })
        val restWrap = LinearLayout(ctx)
        restWrap.orientation = LinearLayout.HORIZONTAL
        restWrap.gravity = Gravity.BOTTOM
        restWrap.addView(tv(ctx, "还剩 ", 13f, SlUi.col(ctx, R.color.muted)).also { it.setPadding(0, 0, 0, dp(ctx, 3)) })
        restWrap.addView(tv(ctx, "${SlData.nf(left)} kcal", 13f, SlUi.col(ctx, R.color.text), bold = true, num = true).also { it.setPadding(0, 0, 0, dp(ctx, 3)) })
        bigRow.addView(restWrap, lp(0, WRAP_CONTENT, 1f).also { it.gravity = Gravity.END })
        card.addView(bigRow)

        // 三大宏进度条
        val macros = listOf(
            Triple("蛋白质", tot.p, goal.p),
            Triple("碳水", tot.c, goal.c),
            Triple("脂肪", tot.f, goal.f),
        )
        macros.forEachIndexed { i, m ->
            val row = LinearLayout(ctx)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, if (i == 0) dp(ctx, 14) else dp(ctx, 9), 0, 0)
            row.addView(tv(ctx, m.first, 11f, SlUi.col(ctx, R.color.muted)), LinearLayout.LayoutParams(dp(ctx, 44), WRAP_CONTENT))
            val pct = if (m.third > 0) Math.min(100, Math.round(m.second / m.third * 100).toInt()) else 0
            val meter = SlUi.meter(ctx, pct)
            row.addView(meter, LinearLayout.LayoutParams(0, dp(ctx, 4), 1f).also { it.leftMargin = dp(ctx, 10); it.rightMargin = dp(ctx, 10) })
            val valTv = tv(ctx, "${SlData.r0(m.second)} / ${m.third.toInt()} g", 11f, SlUi.col(ctx, R.color.muted), num = true)
            valTv.gravity = Gravity.END
            row.addView(valTv, LinearLayout.LayoutParams(dp(ctx, 76), WRAP_CONTENT))
            card.addView(row)
        }
        page.addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // ---- 四个餐次 ----
        val order = listOf("breakfast", "lunch", "snack", "dinner")
        order.forEach { gid ->
            val g = sum.byGrp[gid] ?: SlData.GrpSum()
            val list = sum.list.filter { it.grp == gid }
            val sec = LinearLayout(ctx)
            sec.orientation = LinearLayout.VERTICAL
            sec.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 22) }

            val gh = LinearLayout(ctx)
            gh.orientation = LinearLayout.HORIZONTAL
            gh.gravity = Gravity.CENTER_VERTICAL
            gh.addView(tv(ctx, SlData.grpName(gid), 13f, SlUi.col(ctx, R.color.text), bold = true), lp(0, WRAP_CONTENT, 1f))
            gh.addView(tv(ctx, if (list.isNotEmpty()) "${SlData.nf(g.kcal)} kcal" else "还没记", 11f, SlUi.col(ctx, R.color.muted), num = true))
            sec.addView(gh, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 8) })

            val box = SlUi.rowsBox(ctx)
            if (list.isEmpty()) {
                val empty = LinearLayout(ctx)
                empty.orientation = LinearLayout.HORIZONTAL
                empty.gravity = Gravity.CENTER_VERTICAL
                empty.minimumHeight = dp(ctx, 56)
                empty.setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
                empty.addView(tv(ctx, "还没记录${SlData.grpName(gid)}，还剩 ${SlData.nf(left)} kcal", 15f, SlUi.col(ctx, R.color.muted)), lp(0, WRAP_CONTENT, 1f))
                empty.addView(SlUi.iconText(ctx, "+", 20f, SlUi.col(ctx, R.color.muted)))
                empty.setOnClickListener { openAdd(gid, null) }
                box.addView(empty, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            } else {
                list.forEachIndexed { i, m ->
                    if (i > 0) box.addView(SlUi.divider(ctx))
                    box.addView(mealRow(ctx, m))
                }
            }
            sec.addView(box)
            page.addView(sec)
        }

        // ---- 底部 CTA ----
        root.addView(SlUi.actionBar(ctx, "＋ 记录一餐") { openAdd(SlData.guessGrp(), null) })
    }

    private fun mealRow(ctx: android.content.Context, m: SlData.Meal): View {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(ctx, 60)
        row.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        row.setBackgroundColor(SlUi.col(ctx, R.color.surface))
        row.isClickable = true
        row.foreground = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_ripple_row)

        val time = tv(ctx, m.time, 11f, SlUi.col(ctx, R.color.muted), num = true)
        row.addView(time, LinearLayout.LayoutParams(dp(ctx, 42), WRAP_CONTENT))

        val mid = LinearLayout(ctx)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(tv(ctx, m.nm, 15f, SlUi.col(ctx, R.color.text)).also { SlUi.ellipsize(it) })
        val sub = if (m.items.isNotEmpty()) m.items.joinToString(" · ") { "${it.nm} ${it.g}g" } else SlData.grpName(m.grp)
        mid.addView(tv(ctx, sub, 11f, SlUi.col(ctx, R.color.muted)).also { SlUi.ellipsize(it) }
            .also { it.setPadding(0, dp(ctx, 2), 0, 0) })
        row.addView(mid, lp(0, WRAP_CONTENT, 1f).also { it.leftMargin = dp(ctx, 10); it.rightMargin = dp(ctx, 8) })

        row.addView(tv(ctx, SlData.nf(m.kcal), 13f, SlUi.col(ctx, R.color.muted), num = true))
        row.addView(SlUi.iconText(ctx, "›", 20f, SlUi.col(ctx, R.color.line_strong)).also {
            it.setPadding(dp(ctx, 6), 0, 0, 0)
        })

        row.setOnClickListener { openAdd(m.grp, m.id) }
        row.setOnLongClickListener {
            removeMeal(m)
            true
        }
        return row
    }

    private fun removeMeal(m: SlData.Meal) {
        val ctx = context ?: return
        androidx.appcompat.app.AlertDialog.Builder(ctx)
            .setTitle("删除这条记录？")
            .setMessage("${m.nm} · ${m.kcal} kcal")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                SlData.removeMeal(m.id, dateKey)
                refresh()
            }
            .show()
    }

    private fun chipLabel(dk: String): String {
        val d = SlData.parseKey(dk)
        val c = java.util.Calendar.getInstance()
        c.time = d
        val base = "${c.get(java.util.Calendar.MONTH) + 1}月${c.get(java.util.Calendar.DAY_OF_MONTH)}日"
        val today = SlData.today()
        return when (dk) {
            today -> "$base 今天"
            SlData.addDays(today, -1) -> "$base 昨天"
            else -> base
        }
    }

    private fun openDate(dk: String) {
        Nav.go(Nav.Entry("meal_log") { MealLogFragment.newInstance(dk) })
    }

    private fun openAdd(grp: String, editId: String?) {
        Nav.go(Nav.Entry("meal_add") { MealAddFragment.newInstance(dateKey, grp, editId ?: "") })
    }

    companion object {
        fun newInstance(date: String = ""): MealLogFragment {
            val f = MealLogFragment()
            if (date.isNotEmpty()) f.arguments = Bundle().apply { putString("date", date) }
            return f
        }
    }
}
