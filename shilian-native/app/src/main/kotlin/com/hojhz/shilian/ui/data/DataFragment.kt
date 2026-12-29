package com.hojhz.shilian.ui.data

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.databinding.FragmentDataBinding
import com.hojhz.shilian.ui.meal.MealLogFragment
import com.hojhz.shilian.ui.train.TrainPlanFragment
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** 数据 tab：体重 / 围度 / 热量 / 训练 四个维度。 */
class DataFragment : Fragment() {

    private var _binding: FragmentDataBinding? = null
    private val binding get() = _binding!!

    private var tab = "weight"
    private var pref = DmData.Pref()

    private data class GirthEntry(
        val d: String,
        val part: SlData.GirthPart,
        val cm: Double,
        val prev: Double?,
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDataBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "数据"
        binding.topbar.btnBack.visibility = View.GONE

        val seg = DmUi.SegControl(requireContext(), listOf("体重", "围度", "热量", "训练"), 0) { idx ->
            tab = listOf("weight", "girth", "kcal", "train")[idx]
            render()
        }
        binding.segHost.addView(seg, DmUi.lpMatch())

        binding.btnCta.setOnClickListener { onCta() }
        render()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun onCta() {
        when (tab) {
            "weight" -> DmUi.showWeightSheet(requireContext()) { render() }
            "girth" -> DmUi.showGirthSheet(requireContext(), "waist") { render() }
            "kcal" -> Nav.go(Nav.Entry("meal_log") { MealLogFragment.newInstance(DmData.today()) })
            // 训练计划是「训练」tab 的根页（无返回按钮）：切 tab，而不是压栈
            else -> Nav.switchTab(Nav.Entry("train") { com.hojhz.shilian.ui.train.TrainFragment() })
        }
    }

    private fun render() {
        val b = _binding ?: return
        pref = DmData.pref()

        b.lineChart.visibility = View.GONE
        b.barChart.visibility = View.GONE
        b.goalBox.visibility = View.VISIBLE
        b.sec2.visibility = View.GONE
        b.list2.visibility = View.GONE
        b.tvSec1Action.visibility = View.GONE
        b.tvSec1Action.setOnClickListener(null)
        b.tvSec1Action.isClickable = false
        b.list1.removeAllViews()
        b.list2.removeAllViews()

        when (tab) {
            "girth" -> renderGirth()
            "kcal" -> renderKcal()
            "train" -> renderTrain()
            else -> renderWeight()
        }
    }

    // ===================== 体重 =====================

    private fun renderWeight() {
        val b = _binding ?: return
        val p = pref
        val ctx = requireContext()
        val ws = DmData.weights()
        val last = ws.lastOrNull()
        val goal = DmData.goal()

        b.tvBig.text = if (last != null) DmData.w(last.kg, p) else "—"
        b.tvUnit.text = DmData.wu(p)

        val weekAgo = DmData.addDays(last?.d ?: DmData.today(), -7)
        val prev = ws.lastOrNull { it.d <= weekAgo }
        when {
            last == null -> {
                b.tvDelta.text = "还没有体重记录"
                b.tvDelta.setTextColor(DmUi.col(ctx, R.color.muted))
            }
            prev == null || abs(last.kg - prev.kg) < 0.005 -> {
                b.tvDelta.text = "较上周持平"
                b.tvDelta.setTextColor(DmUi.col(ctx, R.color.muted))
            }
            else -> {
                val down = last.kg < prev.kg
                b.tvDelta.text = "较上周 " + (if (down) "−" else "+") +
                    DmData.w(abs(last.kg - prev.kg), p) + " " + DmData.wu(p)
                b.tvDelta.setTextColor(DmUi.col(ctx, if (down) R.color.success_ink else R.color.warning))
            }
        }
        b.tvSub.text = if (last != null) DmData.md(last.d) + " 早上" else "点下面的「记录体重」记一次"

        b.lineChart.visibility = View.VISIBLE
        val series = if (ws.isEmpty()) emptyList() else DmData.weightSeries(30)
        val factor = when (p.weight) {
            "lb" -> 2.20462
            "jin" -> 2.0
            else -> 1.0
        }
        val vals = series.map { (it.kg * factor).toFloat() }
        val labels = if (series.isNotEmpty()) listOf(
            DmData.d2(series.first().d),
            DmData.d2(series[series.size / 2].d),
            DmData.d2(series.last().d),
        ) else emptyList()
        b.lineChart.setData(
            values = vals,
            labels = labels,
            goal = (goal.weight * factor).toFloat(),
            goalText = "目标 " + DmData.w(goal.weight, p),
            hint = "记两次体重就能看趋势了",
            fillArea = false,
            showDots = true,
            format = { String.format(Locale.US, "%.2f", it) },
        )

        // 目标进度
        val from = if (goal.start > 0) goal.start else (ws.firstOrNull()?.kg ?: goal.weight + 7)
        val cur = last?.kg ?: from
        val total = from - goal.weight
        val done = from - cur
        val pct = if (total > 0) ((done / total) * 100).roundToInt().coerceIn(0, 100) else 0
        val remain = max(0.0, cur - goal.weight)
        val weeks = if (goal.weekly > 0) ceil(remain / goal.weekly).toInt() else 0
        b.tvGoalLeft.text = "目标 " + DmData.wf(goal.weight, p)
        b.tvGoalRight.text = if (remain > 0) "还差 " + DmData.wf(remain, p) else "已达成"
        b.pbGoal.progress = pct
        b.tvGoalNoteLeft.text = "从 " + DmData.wf(from, p) + " 开始"
        b.tvGoalNoteRight.text =
            if (remain > 0 && weeks > 0) "按每周 " + DmData.wf(goal.weekly, p) + "，约 " + weeks + " 周"
            else "保持就行"

        // 最近记录
        b.tvSec1.text = "最近记录"
        val recent = ws.reversed().take(8)
        if (recent.isEmpty()) {
            DmUi.addRow(
                b.list1,
                DmUi.RowSpec(title = "还没有记录", sub = "点这里记第一次", value = "—", chevron = true)
            ) { DmUi.showWeightSheet(requireContext()) { render() } }
        } else {
            recent.forEachIndexed { i, w ->
                val prevW = recent.getOrNull(i + 1)
                val sub = when {
                    prevW == null -> "首次记录"
                    abs(w.kg - prevW.kg) < 0.05 -> "与前一次持平"
                    else -> "比前一次 " + (if (w.kg < prevW.kg) "−" else "+") +
                        DmData.w(abs(w.kg - prevW.kg), p) + " " + DmData.wu(p)
                }
                DmUi.addRow(
                    b.list1,
                    DmUi.RowSpec(
                        time = DmData.d2(w.d),
                        title = "早上空腹",
                        sub = sub,
                        value = DmData.w(w.kg, p),
                        unit = DmData.wu(p),
                        valueSmall = true,
                    )
                )
            }
        }
        b.btnCta.text = "记录体重"
    }

    // ===================== 围度 =====================

    private fun renderGirth() {
        val b = _binding ?: return
        val p = pref
        val ctx = requireContext()
        val latest = DmData.girthLatest()
        val pick = latest.firstOrNull { it.id == "waist" && it.last != null }
            ?: latest.filter { it.last != null }.maxByOrNull { it.last!!.d }

        if (pick != null && pick.last != null) {
            b.tvBig.text = DmData.g(pick.last!!.cm, p)
            b.tvUnit.text = DmData.gu(p) + " " + pick.nm
            when {
                pick.n > 1 && abs(pick.diff) >= 0.05 -> {
                    b.tvDelta.text = "较首次 " + (if (pick.diff < 0) "−" else "+") +
                        DmData.g(abs(pick.diff), p) + " " + DmData.gu(p)
                    b.tvDelta.setTextColor(
                        DmUi.col(ctx, if (pick.diff < 0) R.color.success_ink else R.color.warning)
                    )
                }
                pick.n > 1 -> {
                    b.tvDelta.text = "与首次持平"
                    b.tvDelta.setTextColor(DmUi.col(ctx, R.color.muted))
                }
                else -> {
                    b.tvDelta.text = "只量过这一次"
                    b.tvDelta.setTextColor(DmUi.col(ctx, R.color.muted))
                }
            }
            b.tvSub.text = DmData.md(pick.last!!.d) + " 量的"
        } else {
            b.tvBig.text = "—"
            b.tvUnit.text = DmData.gu(p)
            b.tvDelta.text = "围度还没开始记"
            b.tvDelta.setTextColor(DmUi.col(ctx, R.color.muted))
            b.tvSub.text = "腰围变化最准"
        }

        b.lineChart.visibility = View.VISIBLE
        val waist = DmData.girths("waist")
        val factor = if (p.system == "imperial") 1.0 / 2.54 else 1.0
        val vals = waist.map { (it.cm * factor).toFloat() }
        val labels = if (waist.isNotEmpty()) listOf(
            DmData.d2(waist.first().d),
            DmData.d2(waist[waist.size / 2].d),
            DmData.d2(waist.last().d),
        ) else emptyList()
        b.lineChart.setData(
            values = vals,
            labels = labels,
            goal = null,
            goalText = "",
            hint = "腰围量够两次就能看变化了",
            fillArea = true,
            showDots = true,
        )

        b.goalBox.visibility = View.GONE

        // 四部位
        b.tvSec1.text = "围度"
        for (row in latest) {
            val last = row.last
            var value = "—"
            var unit = ""
            var sub = "还没量"
            var color: Int? = null
            if (last != null) {
                sub = if (row.n > 1 && row.first != null) {
                    DmData.d2(row.first!!.d) + " 起 · 共 " + row.n + " 次"
                } else {
                    DmData.d2(last.d) + " 量的"
                }
                if (row.n > 1 && abs(row.diff) >= 0.05) {
                    value = (if (row.diff < 0) "−" else "+") + DmData.g(abs(row.diff), p)
                    unit = DmData.gu(p)
                    color = DmUi.col(ctx, if (row.diff < 0) R.color.success_ink else R.color.warning)
                } else {
                    value = DmData.g(last.cm, p)
                    unit = DmData.gu(p)
                }
            }
            val partId = row.id
            DmUi.addRow(
                b.list1,
                DmUi.RowSpec(
                    title = row.nm,
                    sub = sub,
                    value = value,
                    unit = unit,
                    valueColor = color,
                    valueSmall = true,
                    chevron = true,
                )
            ) { DmUi.showGirthSheet(requireContext(), partId) { render() } }
        }

        // 最近围度
        b.sec2.visibility = View.VISIBLE
        b.tvSec2.text = "最近围度"
        b.list2.visibility = View.VISIBLE
        val raw = ArrayList<Triple<String, SlData.GirthPart, Double>>()
        for (part in SlData.GIRTH_PARTS) {
            for (g in DmData.girths(part.id)) raw.add(Triple(g.d, part, g.cm))
        }
        raw.sortByDescending { it.first }
        val seen = HashMap<String, Double>()
        val entries = ArrayList<GirthEntry>()
        for (e in raw) {
            val prev = seen[e.second.id]
            entries.add(GirthEntry(e.first, e.second, e.third, prev))
            seen[e.second.id] = e.third
        }
        if (entries.isEmpty()) {
            DmUi.addRow(
                b.list2,
                DmUi.RowSpec(title = "还没有围度记录", sub = "点这里记第一次", value = "—", chevron = true)
            ) { DmUi.showGirthSheet(requireContext(), "waist") { render() } }
        } else {
            entries.take(12).forEach { e ->
                val sub = when {
                    e.prev == null -> "首次记录"
                    abs(e.cm - e.prev) < 0.05 -> "与上次持平"
                    else -> "比上次 " + (if (e.cm < e.prev) "−" else "+") +
                        DmData.g(abs(e.cm - e.prev), p) + " " + DmData.gu(p)
                }
                DmUi.addRow(
                    b.list2,
                    DmUi.RowSpec(
                        time = DmData.d2(e.d),
                        title = e.part.nm,
                        sub = sub,
                        value = DmData.g(e.cm, p),
                        unit = DmData.gu(p),
                        valueSmall = true,
                        chevron = true,
                    )
                ) { DmUi.showGirthSheet(requireContext(), e.part.id) { render() } }
            }
        }
        b.btnCta.text = "记录围度"
    }

    // ===================== 热量 =====================

    private fun renderKcal() {
        val b = _binding ?: return
        val p = pref
        val ctx = requireContext()
        val today = DmData.today()
        val goal = DmData.goal()
        val meals = DmData.allMeals()
        val todayList = meals[today] ?: emptyList()
        val todayKcal = todayList.sumOf { it.kcal }

        b.tvBig.text = DmData.k(todayKcal, p)
        b.tvUnit.text = DmData.ku(p) + " 今天"
        b.tvDelta.text = "目标 " + DmData.kf(goal.kcal, p)
        b.tvDelta.setTextColor(DmUi.col(ctx, R.color.muted))
        b.tvSub.text = DmData.md(today)

        b.barChart.visibility = View.VISIBLE
        val factor = DmData.kcalFactor(p).toFloat()
        val days = (6 downTo 0).map { DmData.addDays(today, -it) }
        val vals = days.map { k ->
            (meals[k]?.sumOf { it.kcal } ?: 0).toFloat() * factor
        }
        val goalVal = goal.kcal.toFloat() * factor
        b.barChart.setData(
            values = vals,
            labels = days.map { DmData.d2(it) },
            goal = goalVal,
            goalText = "",
            highlightLast = true,
            maxFloor = goalVal,
            overGoalColor = true,
            everyOtherLabel = false,
            emptyHint = "近 7 天还没记",
        )

        val nonZero = (0..6).map { meals[DmData.addDays(today, -it)]?.sumOf { it.kcal } ?: 0 }
            .filter { it > 0 }
        val avg = if (nonZero.isEmpty()) 0 else (nonZero.sum().toDouble() / nonZero.size).roundToInt()
        b.tvGoalLeft.text = "近 7 天平均"
        b.tvGoalRight.text = DmData.kf(avg, p)
        b.pbGoal.progress = if (goal.kcal > 0) min(100, avg * 100 / goal.kcal) else 0
        b.tvGoalNoteLeft.text = "目标 " + DmData.kf(goal.kcal, p)
        b.tvGoalNoteRight.text =
            if (avg > goal.kcal) "超了 " + DmData.kf(avg - goal.kcal, p) else "还在预算内"

        b.tvSec1.text = "近 7 天"
        for (i in 0..6) {
            val k = DmData.addDays(today, -i)
            val list = meals[k] ?: emptyList()
            val title = if (k == today) "今天" else DmData.d2(k)
            val sub = if (list.isEmpty()) "没记" else "${list.size} 条记录"
            val kcal = list.sumOf { it.kcal }
            DmUi.addRow(
                b.list1,
                DmUi.RowSpec(
                    title = title,
                    sub = sub,
                    value = DmData.k(kcal, p),
                    unit = DmData.ku(p),
                    valueSmall = true,
                    chevron = true,
                )
            ) { Nav.go(Nav.Entry("meal_log") { MealLogFragment.newInstance(k) }) }
        }
        b.btnCta.text = "看饮食记录"
    }

    // ===================== 训练 =====================

    private fun renderTrain() {
        val b = _binding ?: return
        val p = pref
        val ctx = requireContext()
        val today = DmData.today()
        val sessions = DmData.sessions()
        val w7 = DmData.trainStat(DmData.addDays(today, -6), sessions)
        val w30 = DmData.trainStat(DmData.addDays(today, -29), sessions)

        b.tvBig.text = DmData.nf(w7.sets)
        b.tvUnit.text = "组 近 7 天"
        if (w7.n > 0) {
            b.tvDelta.text = "${w7.n} 次 · ${DmData.nf(w7.vol)} kg 总重 · ${DmData.kf(w7.burn, p)}"
        } else {
            b.tvDelta.text = "近 7 天还没练"
        }
        b.tvDelta.setTextColor(DmUi.col(ctx, R.color.muted))

        val lastKey = sessions.keys().asSequence()
            .filter { sessions.optJSONObject(it) != null }
            .maxOrNull()
        b.tvSub.text = when {
            w7.minutes > 0 -> "累计 ${w7.minutes} 分钟"
            lastKey != null -> "上次 " + DmData.md(lastKey)
            else -> "去训练页开第一次"
        }

        b.barChart.visibility = View.VISIBLE
        val days = (13 downTo 0).map { DmData.addDays(today, -it) }
        val vals = days.map { k ->
            sessions.optJSONObject(k)?.let { DmData.sessionDone(it) }?.toFloat() ?: 0f
        }
        val trained = vals.filter { it > 0f }
        val avg = if (trained.isEmpty()) 0f else trained.sum() / trained.size
        b.barChart.setData(
            values = vals,
            labels = days.map { DmData.d2(it) },
            avgLine = if (trained.isNotEmpty()) avg else null,
            avgText = if (trained.isNotEmpty()) "平均 ${avg.roundToInt()} 组" else "",
            highlightLast = true,
            maxFloor = 10f,
            everyOtherLabel = true,
            emptyHint = "近 14 天还没练",
        )

        // 「本周计划 / 还差」按自然周统计（周日起还是周一起，看 p.week），不能用滚动 7 天的 w7。
        val wd = DmData.weekdayMon0(today)
        val weekOffset = if (p.week == "sun") (wd + 1) % 7 else wd
        val weekStat = DmData.trainStat(DmData.addDays(today, -weekOffset), sessions)
        val targetN = DmData.planDayCount()
        val hit = min(targetN, weekStat.n)
        b.tvGoalLeft.text = "本周计划 $targetN 练"
        b.tvGoalRight.text = if (weekStat.n >= targetN) "达标了" else "还差 ${targetN - weekStat.n} 次"
        b.pbGoal.progress = if (targetN > 0) hit * 100 / targetN else 0
        b.tvGoalNoteLeft.text = "近 7 天 ${w7.n} 次 · ${w7.sets} 组"
        b.tvGoalNoteRight.text = if (w7.minutes > 0) "约 ${w7.minutes} 分钟" else "还没计时"

        b.tvSec1.text = "近 7 天训练"
        for (i in 0..6) {
            val k = DmData.addDays(today, -i)
            val s = sessions.optJSONObject(k)
            val done = if (s != null) DmData.sessionDone(s) else 0
            val dayNm = if (s != null) {
                s.optString("nm").ifEmpty { "训练" }
            } else {
                val pd = DmData.planDayName(DmData.weekdayMon0(k))
                if (pd != null) "$pd · 没练" else "休息"
            }
            DmUi.addRow(
                b.list1,
                DmUi.RowSpec(
                    title = if (k == today) "今天" else DmData.d2(k),
                    sub = dayNm,
                    value = if (done > 0) done.toString() else "—",
                    unit = if (done > 0) "组" else "",
                    valueSmall = true,
                    chevron = true,
                )
            ) {
                if (s != null) {
                    val dayId = s.optString("d")
                    if (!DmUi.openTrainSession(dayId, k)) {
                        Nav.switchTab(Nav.Entry("train") { com.hojhz.shilian.ui.train.TrainFragment() })
                    }
                } else {
                    Nav.switchTab(Nav.Entry("train") { com.hojhz.shilian.ui.train.TrainFragment() })
                }
            }
        }

        b.sec2.visibility = View.VISIBLE
        b.tvSec2.text = "近 30 天"
        b.list2.visibility = View.VISIBLE
        DmUi.addRow(b.list2, DmUi.RowSpec(title = "训练次数", value = "${w30.n}", unit = "次"))
        DmUi.addRow(b.list2, DmUi.RowSpec(title = "总组数", value = "${w30.sets}", unit = "组"))
        DmUi.addRow(b.list2, DmUi.RowSpec(title = "总重", value = DmData.nf(w30.vol), unit = "kg"))
        DmUi.addRow(b.list2, DmUi.RowSpec(title = "运动消耗", value = DmData.k(w30.burn, p), unit = DmData.ku(p)))

        b.btnCta.text = "去训练计划"
    }
}
