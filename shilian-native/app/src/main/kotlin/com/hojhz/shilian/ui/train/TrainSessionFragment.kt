package com.hojhz.shilian.ui.train

import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlPlan
import com.hojhz.shilian.data.SlTrain
import com.hojhz.shilian.databinding.FragmentTrainSessionBinding
import com.hojhz.shilian.databinding.ItemSessionChipBinding
import com.hojhz.shilian.databinding.ItemSessionSetBinding
import org.json.JSONArray
import org.json.JSONObject

/**
 * 训练进行中（tag = train_session）。
 *
 * 逐组记重量/次数，完成一组写进 sl.sess.v1 并把消耗同步到 sl.burn.<日期>；
 * 上一组练完自动开始 90 秒组间休息倒计时（点一下跳过）；全部练完结束训练回计划页。
 */
class TrainSessionFragment : Fragment() {

    private var _binding: FragmentTrainSessionBinding? = null
    private val binding get() = _binding!!

    private var dayId = ""
    private var dateKey = ""
    private var day: SlPlan.Day? = null
    private var sess: JSONObject? = null
    private var cur = 0
    private var inpKg = 0.0
    private var inpReps = 0
    private var restLeft = 0
    private var finished = false
    private var restRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())

    companion object {
        fun newInstance(dayId: String, date: String? = null): TrainSessionFragment =
            TrainSessionFragment().apply {
                arguments = Bundle().apply {
                    putString("dayId", dayId)
                    if (date != null) putString("date", date)
                }
            }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTrainSessionBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dayId = arguments?.getString("dayId").orEmpty()
        dateKey = arguments?.getString("date")?.takeIf { it.isNotBlank() } ?: SlTrain.today()

        binding.tvBack.setOnClickListener { Nav.back() }
        binding.btnGoEdit.setOnClickListener {
            val d = day
            if (d != null) {
                Nav.go(Nav.Entry("train_day") { TrainDayFragment.newInstance(d.id) })
            } else {
                Nav.back()
            }
        }

        // 定训练日：指定 id → 当天星期几 → 第一个训练日
        val plan = SlPlan.load()
        val d = plan.days.firstOrNull { it.id == dayId }
            ?: plan.days.firstOrNull { it.wd == SlTrain.wdOf(dateKey) }
            ?: plan.days.firstOrNull()
        day = d
        binding.tvTitle.text = d?.nm ?: "训练"

        if (d == null || d.ex.isEmpty()) {
            showEmpty(d)
            return
        }

        val s = SlTrain.start(d.id, dateKey)
        if (s == null) {
            val curSess = SlTrain.get(dateKey)
            if (curSess != null && SlTrain.totalDone(curSess) > 0 && curSess.optString("d") != d.id) {
                showEmpty(
                    d,
                    title = "今天已经练过「${curSess.optString("nm")}」",
                    sub = "同一天只保存一场训练：先回到那场继续练，或结束它之后再练「${d.nm}」。",
                )
            } else {
                showEmpty(d)
            }
            return
        }
        sess = s
        cur = SlTrain.cursor(s)
        loadInputs()

        binding.btnKgMinus.setOnClickListener {
            val m = currentLib()
            val unit = if (m.eq == "哑铃" || m.eq == "自重") 2.0 else 2.5
            inpKg = round1(Math.max(0.0, inpKg - unit))
            render()
        }
        binding.btnKgPlus.setOnClickListener {
            val m = currentLib()
            val unit = if (m.eq == "哑铃" || m.eq == "自重") 2.0 else 2.5
            inpKg = round1(inpKg + unit)
            render()
        }
        binding.btnRepsMinus.setOnClickListener {
            inpReps = (inpReps - 1).coerceIn(1, 50)
            render()
        }
        binding.btnRepsPlus.setOnClickListener {
            inpReps = (inpReps + 1).coerceIn(1, 50)
            render()
        }
        binding.btnCta.setOnClickListener { onCta() }
        binding.btnSkip.setOnClickListener { skipExercise() }
        binding.btnEnd.setOnClickListener { finish() }
        binding.tvRest.setOnClickListener {
            stopRest()
            render()
        }
        // 首次进入必须渲染一次（之前只在加减/完成时 render，首屏只有骨架）
        render()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null && sess != null) render()
    }

    override fun onDestroyView() {
        stopRest()
        handler.removeCallbacksAndMessages(null)
        super.onDestroyView()
        _binding = null
    }

    private fun showEmpty(d: SlPlan.Day?, title: String = "这天还没排动作", sub: String? = null) {
        binding.contentBox.visibility = View.GONE
        binding.emptyBox.visibility = View.VISIBLE
        binding.tvEmptyTitle.text = title
        binding.tvEmptySub.text = sub ?: "先去计划里给「${d?.nm ?: "训练日"}」加上动作，再回来练。"
    }

    private fun loadInputs() {
        val s = sess ?: return
        val arr = SlTrain.exArr(s)
        val e = arr.optJSONObject(cur) ?: return
        val target = e.optJSONObject("target") ?: return
        inpKg = target.optDouble("kg", 0.0).let { if (it.isNaN()) 0.0 else it }
        inpReps = target.optInt("reps", 8)
    }

    private fun currentLib(): SlPlan.LibItem {
        val s = sess ?: return SlPlan.ex("")
        val e = SlTrain.exArr(s).optJSONObject(cur) ?: return SlPlan.ex("")
        return SlPlan.ex(e.optString("id", ""))
    }

    private fun render() {
        val s = sess ?: return
        val arr = SlTrain.exArr(s)
        if (cur !in 0 until arr.length()) cur = SlTrain.cursor(s)
        val e = arr.optJSONObject(cur) ?: return
        val target = e.optJSONObject("target") ?: return
        val log = e.optJSONArray("log") ?: JSONArray()
        val m = SlPlan.ex(e.optString("id", ""))
        val sets = target.optInt("sets", 0)
        val done = SlTrain.totalDone(s)
        val total = SlTrain.totalTarget(s)
        val pct = if (total > 0) done * 100 / total else 0
        val full = log.length() >= sets

        binding.tvProgSet.text = "第 ${log.length() + 1} 组 / 共 $sets 组"
        binding.tvProgDone.text = "已完成 $done / $total 组"
        binding.progBar.progress = pct

        binding.tvMainK.text = "第 ${log.length() + 1} 组 · ${cur + 1}/${arr.length()} 个动作"
        binding.tvMainName.text = m.nm
        binding.tvKg.text = fmtKg(inpKg)
        binding.tvReps.text = inpReps.toString()
        binding.btnCta.text = when {
            !full -> "完成这组"
            cur < arr.length() - 1 -> "这个动作练完了 · 下一个"
            else -> "全部练完 · 结束训练"
        }

        binding.tvDoneTitle.text = "已完成 $done 组"
        binding.tvRest.text = if (restLeft > 0) "休息 $restLeft 秒 · 点一下跳过" else "组间休息 90 秒"
        binding.tvRest.setTextColor(colorOf(if (restLeft > 0) R.color.accent else R.color.muted))

        // 动作切换 chips
        binding.chipRow.removeAllViews()
        for (ei in 0 until arr.length()) {
            val ex = arr.optJSONObject(ei) ?: continue
            val em = SlPlan.ex(ex.optString("id", ""))
            val doneI = ex.optJSONArray("log")?.length() ?: 0
            val setsI = ex.optJSONObject("target")?.optInt("sets", 0) ?: 0
            val okAll = doneI >= setsI
            val on = ei == cur
            val chip = ItemSessionChipBinding.inflate(layoutInflater, binding.chipRow, false).root
            chip.text = (if (okAll) "✓ " else "") + em.nm + "  $doneI/$setsI"
            chip.setTextColor(colorOf(if (on) R.color.primary_ink else if (okAll) R.color.success_ink else R.color.text))
            chip.setBackgroundResource(if (on) R.drawable.bg_chip_on else R.drawable.bg_chip)
            chip.setOnClickListener {
                cur = ei
                loadInputs()
                render()
            }
            binding.chipRow.addView(chip)
        }

        // 已完成列表
        binding.listDone.removeAllViews()
        val rows = ArrayList<ItemSessionSetBinding>()
        for (ei in 0 until arr.length()) {
            val ex = arr.optJSONObject(ei) ?: continue
            val em = SlPlan.ex(ex.optString("id", ""))
            val l = ex.optJSONArray("log") ?: continue
            for (li in 0 until l.length()) {
                val lg = l.optJSONObject(li) ?: continue
                val row = ItemSessionSetBinding.inflate(layoutInflater, binding.listDone, false)
                row.tvNo.text = "第 ${li + 1} 组"
                row.tvMain.text = "${em.nm} · ${fmtKg(lg.optDouble("kg", 0.0))} kg × ${lg.optInt("reps", 0)}"
                row.tvState.text = "完成 · 点撤销"
                row.tvCheck.visibility = View.VISIBLE
                row.root.setOnClickListener { onUndo(ei, li) }
                rows.add(row)
                binding.listDone.addView(row.root)
            }
        }
        if (!full) {
            val row = ItemSessionSetBinding.inflate(layoutInflater, binding.listDone, false)
            row.tvNo.text = "第 ${log.length() + 1} 组"
            row.tvMain.text = "${m.nm} · ${fmtKg(inpKg)} kg × $inpReps"
            row.tvState.text = "进行中"
            row.tvState.setTextColor(colorOf(R.color.accent))
            row.tvNo.setTextColor(colorOf(R.color.accent))
            row.tvNo.setTypeface(null, Typeface.BOLD)
            row.tvCheck.visibility = View.GONE
            rows.add(row)
            binding.listDone.addView(row.root)
        }
        if (rows.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = "还没开始，练完第一组会出现在这里"
                setTextSize(13f)
                setTextColor(colorOf(R.color.muted))
                setPadding(dp(16), dp(16), dp(16), dp(16))
            }
            binding.listDone.addView(empty)
        } else {
            rows.forEachIndexed { i, r -> r.vDivider.showDivider(i < rows.size - 1) }
        }
    }

    private fun onCta() {
        val s = sess ?: return
        if (finished) return
        val arr = SlTrain.exArr(s)
        val e = arr.optJSONObject(cur) ?: return
        val target = e.optJSONObject("target") ?: return
        val log = e.optJSONArray("log") ?: JSONArray()

        // 这个动作已经满了 → 跳到下一个没满的动作；都满了就结束
        if (log.length() >= target.optInt("sets", 0)) {
            var next = cur + 1
            while (next < arr.length()) {
                val ne = arr.optJSONObject(next) ?: break
                val nlog = ne.optJSONArray("log")?.length() ?: 0
                val nsets = ne.optJSONObject("target")?.optInt("sets", 0) ?: 0
                if (nlog < nsets) break
                next++
            }
            if (next < arr.length()) {
                cur = next
                loadInputs()
                render()
            } else {
                finish()
            }
            return
        }

        SlTrain.addSet(s, cur, inpKg, inpReps, dateKey)
        val m = SlPlan.ex(e.optString("id", ""))
        val sets = target.optInt("sets", 0)
        if (log.length() >= sets && target.optBoolean("prog", false) && inpReps >= target.optInt("reps", 0)) {
            val up = if (m.eq == "哑铃" || m.eq == "自重") 2.0 else 2.5
            toast("${m.nm} 练满了，下次加到 ${fmtKg(round1(target.optDouble("kg", 0.0) + up))} kg")
        }
        startRest(90)
        render()
    }

    private fun skipExercise() {
        val s = sess ?: return
        if (finished) return
        val arr = SlTrain.exArr(s)
        val next = cur + 1
        if (next < arr.length()) {
            cur = next
            loadInputs()
            render()
        } else {
            finish()
        }
    }

    private fun onUndo(ei: Int, li: Int) {
        val s = sess ?: return
        if (finished) return
        val arr = SlTrain.exArr(s)
        val ex = arr.optJSONObject(ei) ?: return
        val log = ex.optJSONArray("log") ?: return
        if (log.length() != li + 1) {
            toast("只能撤销这个动作最近一组，先撤销后面几组")
            return
        }
        SlTrain.undoSet(s, ei, dateKey)
        cur = ei
        loadInputs()
        stopRest()
        toast("已撤销第 ${li + 1} 组")
        render()
    }

    private fun startRest(sec: Int) {
        stopRest()
        restLeft = sec
        val r = object : Runnable {
            override fun run() {
                if (_binding == null) return
                restLeft--
                if (restLeft <= 0) {
                    restLeft = 0
                    restRunnable = null
                    toast("休息结束，下一组该上了 · ${currentLib().nm}")
                } else {
                    handler.postDelayed(this, 1000)
                }
                render()
            }
        }
        restRunnable = r
        handler.postDelayed(r, 1000)
    }

    private fun stopRest() {
        restRunnable?.let { handler.removeCallbacks(it) }
        restRunnable = null
        restLeft = 0
    }

    private fun finish() {
        val s = sess ?: return
        if (finished) return
        finished = true
        stopRest()
        SlTrain.finish(s, dateKey)
        val burn = SlTrain.burn(s)
        binding.btnCta.isEnabled = false
        binding.btnCta.alpha = 0.6f
        binding.btnSkip.isEnabled = false
        binding.btnSkip.alpha = 0.6f
        binding.btnEnd.text = "已结束 · 消耗 $burn kcal"
        toast("练完了 · 消耗 $burn kcal，已计入今天")
        handler.postDelayed({
            if (_binding != null) {
                if (!Nav.backTo("train")) Nav.back()
            }
        }, 800)
    }
}
