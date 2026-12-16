package com.hojhz.shilian.ui.train

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlPlan
import com.hojhz.shilian.data.SlTrain
import com.hojhz.shilian.databinding.FragmentTrainPlanBinding
import com.hojhz.shilian.databinding.ItemTrainExBinding
import com.hojhz.shilian.databinding.ItemWeekDayBinding

/**
 * 训练计划页（训练 tab 根页面，tag = train）。
 *
 * 周切换（上周/本周/下周）· 计划名行 · 周条 7 天（训练日圆点、今天高亮）·
 * 今天那张卡（动作数 / 分钟 / kcal / 开始训练）· 动作清单（组×次·kg、上次重量）·
 * 训练记录入口 · 编辑计划 / 改今天的动作。
 */
open class TrainPlanFragment : Fragment() {

    private var _binding: FragmentTrainPlanBinding? = null
    private val binding get() = _binding!!

    /** 相对本周的偏移：-1 上周 / 0 本周 / +1 下周。 */
    private var offset = 0
    private var showDay: SlPlan.Day? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTrainPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.segPrev.setOnClickListener { setOffset(-1) }
        binding.segCur.setOnClickListener { setOffset(0) }
        binding.segNext.setOnClickListener { setOffset(1) }
        binding.planRow.setOnClickListener { openTemplate() }
        binding.btnSwapPlan.setOnClickListener { openTemplate() }
        binding.btnEditPlan.setOnClickListener { openTemplate() }
        binding.btnHistory.setOnClickListener { showHistory() }
        binding.btnEditDay.setOnClickListener {
            val d = showDay ?: return@setOnClickListener
            Nav.go(Nav.Entry("train_day") { TrainDayFragment.newInstance(d.id) })
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun openTemplate() {
        Nav.go(Nav.Entry("train_template") { TrainTemplateFragment() })
    }

    private fun setOffset(d: Int) {
        if (d < 0 && SlTrain.weekIndex() + offset - 1 < 1) {
            toast("已经是第 1 周了")
            return
        }
        offset = d
        render()
    }

    private fun render() {
        val plan = SlPlan.load()
        val todayKey = SlTrain.today()
        val todayWd = SlTrain.wdOf(todayKey)
        val weekNo = SlTrain.weekIndex()
        if (weekNo + offset < 1) offset = 0
        val viewWeekNo = weekNo + offset
        val viewMon = SlTrain.addDays(SlTrain.weekStart(todayKey), offset * 7L)
        val isThisWeek = offset == 0

        binding.tvTopLeft.text = "第 $viewWeekNo 周"
        paintSeg(binding.segPrev, offset == -1, weekNo + offset - 1 >= 1)
        paintSeg(binding.segCur, offset == 0, true)
        paintSeg(binding.segNext, offset == 1, true)

        // 计划名行
        binding.tvPlanNm.text = plan.nm.ifBlank { "自定义计划" }
        val route = if (plan.days.isEmpty()) "" else
            " · " + plan.days.joinToString(" → ") { it.nm.substringBefore(" · ") }
        binding.tvPlanSub.text = "每周 ${plan.days.size} 天 · 第 $viewWeekNo 周$route"

        // 周条
        val mon = SlTrain.parseKey(viewMon)
        val sun = SlTrain.parseKey(SlTrain.addDays(viewMon, 6))
        binding.tvWeekRange.text = if (mon != null && sun != null) {
            if (mon.monthValue == sun.monthValue) {
                "${mon.monthValue} 月 ${mon.dayOfMonth} 日 – ${sun.dayOfMonth} 日"
            } else {
                "${mon.monthValue} 月 ${mon.dayOfMonth} 日 – ${sun.monthValue} 月 ${sun.dayOfMonth} 日"
            }
        } else ""

        binding.weekDays.removeAllViews()
        for (i in 0..6) {
            val dateKey = SlTrain.addDays(viewMon, i.toLong())
            val dt = SlTrain.parseKey(dateKey)
            val pd = plan.days.firstOrNull { it.wd == i }
            val isToday = isThisWeek && i == todayWd

            val item = ItemWeekDayBinding.inflate(layoutInflater, binding.weekDays, false)
            val lp = item.root.layoutParams as LinearLayout.LayoutParams
            lp.weight = 1f
            item.root.layoutParams = lp

            item.tvNum.text = (dt?.dayOfMonth ?: 0).toString()
            item.tvWd.text = SlPlan.WD[i].substring(1)
            item.tvNum.setTextColor(colorOf(if (isToday) R.color.accent else R.color.text))
            item.tvNum.setTypeface(null, if (isToday || pd != null) Typeface.BOLD else Typeface.NORMAL)
            item.tvWd.setTextColor(colorOf(if (isToday) R.color.accent else R.color.muted))
            item.dot.setBackgroundResource(
                when {
                    isToday -> R.drawable.bg_dot_accent
                    pd != null -> R.drawable.bg_dot_on
                    else -> R.drawable.bg_dot_off
                }
            )
            if (isToday) item.root.setBackgroundResource(R.drawable.bg_day_today)
            item.root.setOnClickListener {
                if (pd != null) {
                    Nav.go(Nav.Entry("train_day") { TrainDayFragment.newInstance(pd.id) })
                } else {
                    toast("休息日，点「编辑计划」去排训练日")
                }
            }
            binding.weekDays.addView(item.root)
        }

        // 今天那张卡
        val todayDay = plan.days.firstOrNull { it.wd == todayWd }
        val viewDate = if (isThisWeek) todayKey else SlTrain.addDays(viewMon, todayWd.toLong())
        val vd = SlTrain.parseKey(viewDate)
        if (todayDay != null) {
            val no = plan.days.indexOf(todayDay) + 1
            val prefix = if (isThisWeek || vd == null) "" else "${vd.monthValue} 月 ${vd.dayOfMonth} 日 · "
            binding.tvTodayK.text = "${prefix}第 $viewWeekNo 周 · 训练日 $no · ${SlPlan.WD[todayWd]}"
            binding.tvTodayNm.text = todayDay.nm
            binding.tvTodayMeta.text =
                "${todayDay.ex.size} 个动作 · ${SlPlan.minutes(todayDay)} 分 · ${SlPlan.kcal(todayDay)} kcal"
            val sess = SlTrain.get(viewDate)
            val activeSess = if (sess != null && sess.optString("d") == todayDay.id && SlTrain.totalDone(sess) > 0) sess else null
            val sDone = activeSess?.let { SlTrain.totalDone(it) } ?: 0
            val sTarget = activeSess?.let { SlTrain.totalTarget(it) } ?: 0
            binding.btnStart.text = when {
                // 全部组数都完成的当天会话：不要再显示「继续训练 · 12/12 组」
                activeSess != null && sTarget > 0 && sDone >= sTarget -> "已完成 · $sDone/$sTarget 组"
                activeSess != null -> "继续训练 · $sDone/$sTarget 组"
                !isThisWeek -> "补练这一天"
                else -> "开始训练"
            }
            binding.btnStart.setOnClickListener {
                val date = if (isThisWeek) null else viewDate
                Nav.go(Nav.Entry("train_session") { TrainSessionFragment.newInstance(todayDay.id, date) })
            }
        } else {
            binding.tvTodayK.text = "第 $viewWeekNo 周 · ${SlPlan.WD[todayWd]}"
            binding.tvTodayNm.text = if (isThisWeek) "今天休息" else "这一天是休息日"
            binding.tvTodayMeta.text = "本周排了 ${plan.days.size} 天"
            binding.btnStart.text = "去排训练日"
            binding.btnStart.setOnClickListener { openTemplate() }
        }

        // 动作清单：今天该练的，或计划里的第一个训练日
        val sd = todayDay ?: plan.days.firstOrNull()
        showDay = sd
        binding.tvListTitle.text = if (todayDay != null) "今天要练的" else "计划里的第一个训练日"

        binding.listEx.removeAllViews()
        if (sd == null || sd.ex.isEmpty()) {
            val empty = TextView(requireContext())
            empty.text = "这天还没排动作。点下面「改今天的动作」去加。"
            empty.setTextSize(13f)
            empty.setTextColor(colorOf(R.color.muted))
            empty.setPadding(dp(16), dp(16), dp(16), dp(16))
            binding.listEx.addView(empty)
            return
        }

        val sess = if (todayDay != null && isThisWeek) SlTrain.get(todayKey) else null
        val active = sess != null && sess.optString("d") == sd.id
        val rows = ArrayList<ItemTrainExBinding>()
        sd.ex.forEachIndexed { i, e ->
            val m = SlPlan.ex(e.id)
            val last = SlTrain.lastOf(sd.id, e.id)
            val row = ItemTrainExBinding.inflate(layoutInflater, binding.listEx, false)
            row.tvIdx.text = String.format("%02d", i + 1)
            row.tvName.text = m.nm
            val sb = StringBuilder()
            sb.append("${e.sets} 组 × ${e.reps} 次 · ${fmtKg(e.kg)} kg")
            if (last != null && last.kg > 0) {
                sb.append(" · 上次 ${fmtKg(last.kg)} kg")
            } else if (last == null && e.prog) {
                sb.append(" · 渐进")
            }
            row.tvSub.text = sb.toString()

            if (active && sess != null) {
                val arr = SlTrain.exArr(sess)
                var doneEx = 0
                for (j in 0 until arr.length()) {
                    val x = arr.optJSONObject(j) ?: continue
                    if (x.optString("id") == e.id) {
                        doneEx = x.optJSONArray("log")?.length() ?: 0
                        break
                    }
                }
                if (doneEx >= e.sets) {
                    row.tvTail.text = "✓ 已完成"
                    row.tvTail.setTextColor(colorOf(R.color.success_ink))
                } else if (doneEx > 0) {
                    row.tvTail.text = "已练 $doneEx/${e.sets} 组"
                    row.tvTail.setTextColor(colorOf(R.color.accent))
                } else {
                    row.tvTail.text = ""
                }
            } else {
                row.tvTail.text = ""
            }
            rows.add(row)
            binding.listEx.addView(row.root)
        }
        rows.forEachIndexed { i, r -> r.vDivider.showDivider(i < rows.size - 1) }
    }

    private fun paintSeg(tv: TextView, on: Boolean, enabled: Boolean) {
        tv.setBackgroundResource(if (on) R.drawable.bg_seg_on else android.R.color.transparent)
        tv.setTextColor(colorOf(if (on) R.color.text else R.color.muted))
        tv.setTypeface(null, if (on) Typeface.BOLD else Typeface.NORMAL)
        tv.alpha = if (enabled) 1f else 0.35f
    }

    /** 训练记录：最近练过的会话（日期 / 训练日 / 组数 / 消耗 / 时长）。 */
    private fun showHistory() {
        val ctx = context ?: return
        val all = SlTrain.all()
        val items = all.keys().asSequence().sortedDescending()
            .mapNotNull { k -> all.optJSONObject(k)?.let { k to it } }
            .filter { SlTrain.totalDone(it.second) > 0 }
            .take(30)
            .toList()

        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), dp(8))
        }
        if (items.isEmpty()) {
            box.addView(TextView(ctx).apply {
                text = "还没有训练记录，练完一次就会出现在这里。"
                setTextSize(14f)
                setTextColor(colorOf(R.color.muted))
                setPadding(0, dp(12), 0, dp(12))
            })
        } else {
            items.forEach { (k, s) ->
                val done = SlTrain.totalDone(s)
                val total = SlTrain.totalTarget(s)
                val burn = SlTrain.burn(s)
                val start = s.optLong("start", 0L)
                val end = if (s.isNull("end")) System.currentTimeMillis() else s.optLong("end", 0L)
                val mins = if (start > 0) Math.max(0, ((end - start) / 60000).toInt()) else 0
                val tv = TextView(ctx).apply {
                    text = "$k  ${s.optString("nm")}\n$done/$total 组 · $burn kcal · $mins 分"
                    setTextSize(13f)
                    setTextColor(colorOf(R.color.text))
                    setLineSpacing(dp(2).toFloat(), 1f)
                    setPadding(0, dp(10), 0, dp(10))
                }
                box.addView(tv)
            }
        }
        val sv = ScrollView(ctx).apply { addView(box) }
        AlertDialog.Builder(ctx)
            .setTitle("训练记录")
            .setView(sv)
            .setPositiveButton("关闭", null)
            .show()
    }
}
