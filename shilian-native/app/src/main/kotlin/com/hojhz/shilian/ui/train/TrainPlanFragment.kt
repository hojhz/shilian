package com.hojhz.shilian.ui.train

import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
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
        binding.btnEditPlan.setOnClickListener { showEditPlan() }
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

    // ===================== 编辑计划 =====================

    /** 「编辑计划」：改计划名，增 / 删 / 改训练日；改完立即 render() 刷新本页。 */
    private fun showEditPlan() {
        val ctx = context ?: return
        val page = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(4))
        }

        page.addView(TextView(ctx).apply {
            text = "计划名称"
            textSize = 13f
            setTextColor(colorOf(R.color.muted))
            includeFontPadding = false
        })

        val nmInput = EditText(ctx).apply {
            setText(SlPlan.load().nm)
            setSelection(text.length)
            hint = "计划名称"
            setSingleLine(true)
            textSize = 15f
            setTextColor(colorOf(R.color.text))
            setHintTextColor(colorOf(R.color.muted))
            setPadding(0, dp(4), 0, dp(4))
        }
        page.addView(
            nmInput,
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
        )

        page.addView(TextView(ctx).apply {
            text = "训练日"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorOf(R.color.text))
            setPadding(0, dp(14), 0, dp(4))
        })

        val dayBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val dayScroll = ScrollView(ctx).apply {
            addView(dayBox)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(220),
            )
        }
        page.addView(dayScroll)

        var dialog: AlertDialog? = null

        fun paintDays() {
            dayBox.removeAllViews()
            val p = SlPlan.load()
            if (p.days.isEmpty()) {
                dayBox.addView(TextView(ctx).apply {
                    text = "还没有训练日，点「＋ 添加训练日」排一天。"
                    textSize = 13f
                    setTextColor(colorOf(R.color.muted))
                    setPadding(dp(4), dp(12), dp(4), dp(12))
                })
                return
            }
            p.days.forEachIndexed { i, d ->
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(0, dp(8), 0, dp(8))
                    isClickable = true
                    setOnClickListener {
                        dialog?.dismiss()
                        Nav.go(Nav.Entry("train_day") { TrainDayFragment.newInstance(d.id) })
                    }
                }
                val info = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                info.addView(TextView(ctx).apply {
                    text = "${i + 1}. ${d.nm}"
                    textSize = 14f
                    setTextColor(colorOf(R.color.text))
                })
                info.addView(TextView(ctx).apply {
                    text = "${if (d.wd in 0..6) SlPlan.WD[d.wd] else "未选星期"} · ${d.ex.size} 个动作"
                    textSize = 12f
                    setTextColor(colorOf(R.color.muted))
                    setPadding(0, dp(2), 0, 0)
                })
                row.addView(info, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))

                row.addView(TextView(ctx).apply {
                    text = "改名"
                    textSize = 13f
                    setTextColor(colorOf(R.color.accent))
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    setOnClickListener { showRenameDayDialog(d.id) { paintDays() } }
                })
                row.addView(TextView(ctx).apply {
                    text = "删除"
                    textSize = 13f
                    setTextColor(colorOf(R.color.danger_ink))
                    setPadding(dp(10), dp(10), dp(10), dp(10))
                    setOnClickListener { confirmDeleteDay(d.id) { paintDays() } }
                })

                dayBox.addView(
                    row,
                    LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT),
                )
            }
        }

        page.addView(TextView(ctx).apply {
            text = "＋ 添加训练日"
            textSize = 14f
            setTextColor(colorOf(R.color.accent))
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(10))
            isClickable = true
            setOnClickListener { showAddDayDialog { paintDays() } }
        })
        page.addView(TextView(ctx).apply {
            text = "点某个训练日进入它的动作清单，继续加动作。"
            textSize = 11f
            setTextColor(colorOf(R.color.muted))
            setPadding(0, 0, 0, dp(4))
        })

        val dlg = AlertDialog.Builder(ctx)
            .setTitle("编辑计划")
            .setView(page)
            .setNegativeButton("关闭", null)
            .setPositiveButton("保存") { _, _ ->
                val p = SlPlan.load()
                val nm = nmInput.text.toString().trim()
                if (nm.isNotEmpty()) p.nm = nm
                SlPlan.save(p)
                render()
                toast("已保存")
            }
            .create()
        dialog = dlg
        dlg.show()
        paintDays()
    }

    /** 添加训练日：从没占用的星期里选一天，再填训练日名（默认「训练日 N」）。 */
    private fun showAddDayDialog(onDone: () -> Unit) {
        val ctx = context ?: return
        val plan = SlPlan.load()
        val rest = SlPlan.restDays(plan)
        if (rest.isEmpty()) {
            toast("一周七天都排满了，先删一个训练日")
            return
        }

        val nameInput = EditText(ctx).apply {
            setText("训练日 ${plan.days.size + 1}")
            setSelection(text.length)
            hint = "训练日名"
            setSingleLine(true)
            textSize = 15f
            setTextColor(colorOf(R.color.text))
            setHintTextColor(colorOf(R.color.muted))
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(4))
            addView(TextView(ctx).apply {
                text = "训练日名"
                textSize = 13f
                setTextColor(colorOf(R.color.muted))
            })
            addView(nameInput)
        }

        var sel = 0
        AlertDialog.Builder(ctx)
            .setTitle("添加训练日")
            .setView(box)
            .setSingleChoiceItems(rest.map { SlPlan.WD[it] }.toTypedArray(), sel) { _, which -> sel = which }
            .setNegativeButton("取消", null)
            .setPositiveButton("添加") { _, _ ->
                val p = SlPlan.load()
                val nm = nameInput.text.toString().trim().ifEmpty { "训练日 ${p.days.size + 1}" }
                p.days.add(SlPlan.Day(id = SlPlan.uid(), nm = nm, wd = rest[sel], ex = mutableListOf()))
                SlPlan.save(p)
                render()
                onDone()
                toast("已添加「$nm」")
            }
            .show()
    }

    /** 训练日改名（可选入口）。 */
    private fun showRenameDayDialog(dayId: String, onDone: () -> Unit) {
        val ctx = context ?: return
        val d = SlPlan.load().days.firstOrNull { it.id == dayId } ?: return
        val input = EditText(ctx).apply {
            setText(d.nm)
            setSelection(text.length)
            hint = "训练日名"
            setSingleLine(true)
            textSize = 15f
            setTextColor(colorOf(R.color.text))
            setHintTextColor(colorOf(R.color.muted))
        }
        val box = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(4), dp(20), dp(4))
            addView(input)
        }
        AlertDialog.Builder(ctx)
            .setTitle("训练日改名")
            .setView(box)
            .setNegativeButton("取消", null)
            .setPositiveButton("保存") { _, _ ->
                val nm = input.text.toString().trim()
                if (nm.isEmpty()) {
                    toast("名字不能为空")
                    return@setPositiveButton
                }
                val p = SlPlan.load()
                val day = p.days.firstOrNull { it.id == dayId } ?: return@setPositiveButton
                day.nm = nm
                SlPlan.save(p)
                render()
                onDone()
            }
            .show()
    }

    /** 删除训练日：先确认，确认后保存并刷新。 */
    private fun confirmDeleteDay(dayId: String, onDone: () -> Unit) {
        val ctx = context ?: return
        val d = SlPlan.load().days.firstOrNull { it.id == dayId } ?: return
        AlertDialog.Builder(ctx)
            .setTitle("删除训练日？")
            .setMessage("「${d.nm}」这一天的动作安排会一起删掉。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                val p = SlPlan.load()
                if (p.days.size <= 1) {
                    toast("至少要留一个训练日")
                    return@setPositiveButton
                }
                p.days.removeAll { it.id == dayId }
                SlPlan.save(p)
                render()
                onDone()
                toast("已删除「${d.nm}」")
            }
            .show()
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
