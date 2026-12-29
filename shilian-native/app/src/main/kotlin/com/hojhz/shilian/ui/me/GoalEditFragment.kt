package com.hojhz.shilian.ui.me

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlCalc
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.databinding.FragmentGoalEditBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** 目标设置：当前体重 / 目标体重 / 每周减重 / 活动水平 → 每日建议摄入 + 三大宏。 */
class GoalEditFragment : Fragment() {

    private var _binding: FragmentGoalEditBinding? = null
    private val binding get() = _binding!!

    private var p = DmData.Pref()
    private var cur = 76.4
    private var target = 72.0
    private var weekly = 0.5
    private var act = 1
    private var bodySex = "m"
    private var bodyAge = 20
    private var bodyH = 175.0

    private var segWeekly: DmUi.SegControl? = null
    private var chipAct: DmUi.ChipControl? = null

    private val actNames = listOf("久坐", "轻度", "中度", "高强度")
    private val actFactors = listOf(1.2, 1.375, 1.55, 1.725)
    private val weeklyOptions = listOf(0.25, 0.5, 0.75)

    private data class Calc(
        val bmr: Int,
        val tdee: Int,
        val deficit: Int,
        val kcal: Int,
        val p: Int,
        val c: Int,
        val f: Int,
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentGoalEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "目标设置"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        p = DmData.pref()
        val goal = DmData.goal()
        val last = DmData.lastWeight()

        cur = last?.kg ?: goal.start.takeIf { it > 0 } ?: 76.4
        target = goal.weight
        weekly = if (weeklyOptions.any { abs(it - goal.weekly) < 0.001 }) goal.weekly else 0.5
        act = goal.act.roundToInt().coerceIn(0, 3)
        bodySex = goal.bodySex
        bodyAge = goal.bodyAge
        bodyH = goal.bodyH

        val unit = DmData.wu(p)
        binding.tvCurUnit.text = unit
        binding.tvTargetUnit.text = unit
        binding.etCur.setText(DmData.w(cur, p))
        binding.etTarget.setText(DmData.w(target, p))
        binding.etCur.setSelection(binding.etCur.text.length)
        binding.etTarget.setSelection(binding.etTarget.text.length)

        val weeklyInitial = weeklyOptions.indexOfFirst { abs(it - weekly) < 0.001 }.coerceAtLeast(0)
        val seg = DmUi.SegControl(
            requireContext(),
            weeklyOptions.map { DmData.w(it, p) + " " + unit },
            weeklyInitial,
        ) { idx ->
            weekly = weeklyOptions[idx]
            paint()
        }
        segWeekly = seg
        binding.segWeeklyHost.addView(seg, DmUi.lpMatch())

        val chips = DmUi.ChipControl(requireContext(), actNames, act) { idx ->
            act = idx
            paint()
        }
        chipAct = chips
        binding.chipActHost.addView(chips, DmUi.lpMatch())

        binding.etCur.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val v = s?.toString()?.trim()?.toDoubleOrNull() ?: return
                val kg = DmData.toKg(v, p)
                if (kg in 20.0..300.0) {
                    cur = kg
                    paint()
                }
            }
        })
        binding.etTarget.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val v = s?.toString()?.trim()?.toDoubleOrNull() ?: return
                val kg = DmData.toKg(v, p)
                if (kg in 20.0..300.0) {
                    target = kg
                    paint()
                }
            }
        })

        binding.btnSave.setOnClickListener { save() }
        binding.tvTdeeEntry.setOnClickListener { Nav.go(Nav.Entry("tdee") { TdeeFragment() }) }
        paint()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun calc(): Calc {
        val bmr = SlCalc.bmr(bodySex, bodyAge, bodyH, cur)
        val tdee = SlCalc.tdee(bmr, actFactors[act])
        val kcal = SlCalc.dailyKcal(tdee, weekly)
        val m = SlCalc.macros(kcal, target)
        val pi = m.protein.roundToInt()
        val fi = m.fat.roundToInt()
        val ci = max(0, ((kcal - pi * 4 - fi * 9) / 4.0).roundToInt())
        val deficit = (weekly * 7700.0 / 7.0).roundToInt()
        return Calc(
            bmr = bmr.roundToInt(),
            tdee = tdee.roundToInt(),
            deficit = deficit,
            kcal = kcal,
            p = pi,
            c = ci,
            f = fi,
        )
    }

    private fun paint() {
        val b = _binding ?: return
        val r = calc()
        b.tvKcal.text = DmData.k(r.kcal, p)
        b.tvKcalUnit.text = DmData.ku(p)
        val gap = r.tdee - r.kcal
        b.tvNote.text = "按${actNames[act]}活动、每周减 ${DmData.wf(weekly, p)} 算的，比维持体重少 ${DmData.kf(gap, p)}。" +
            if (target >= cur) "（目标体重不低于当前，按维持算）" else ""
        b.tvMacroP.text = r.p.toString()
        b.tvMacroC.text = r.c.toString()
        b.tvMacroF.text = r.f.toString()
        b.tvBmrLine.text = "基础代谢 ${DmData.kf(r.bmr, p)} · 维持 ${DmData.kf(r.tdee, p)} · 每日缺口 ${DmData.kf(r.deficit, p)}"
    }

    private fun save() {
        val vCur = binding.etCur.text.toString().trim().toDoubleOrNull()
        val vTarget = binding.etTarget.text.toString().trim().toDoubleOrNull()
        val curKg = if (vCur == null) null else DmData.toKg(vCur, p)
        val targetKg = if (vTarget == null) null else DmData.toKg(vTarget, p)
        if (curKg == null || curKg < 20.0 || curKg > 300.0) {
            DmUi.toast(requireContext(), "当前体重需在 20–300 kg")
            return
        }
        if (targetKg == null || targetKg < 20.0 || targetKg > 300.0) {
            DmUi.toast(requireContext(), "目标体重需在 20–300 kg")
            return
        }
        cur = curKg
        target = targetKg

        val r = calc()
        val oldStart = SlData.goal().start
        SlData.setGoal(
            kcal = r.kcal,
            p = r.p.toDouble(),
            c = r.c.toDouble(),
            f = r.f.toDouble(),
            weight = target,
            weekly = weekly,
            // start 是「起始体重」的锚点：只在还没有时写一次，不能每次保存都改成当前体重
            // （否则数据页目标进度恒为 0%、我的页永远显示「与起始持平」）
            start = if (oldStart > 0) oldStart else cur,
            act = act.toDouble(),
            bodySex = bodySex,
            bodyAge = bodyAge,
            bodyH = bodyH,
        )
        DmData.addWeight(cur)
        DmData.updateProfile(
            sex = bodySex,
            age = bodyAge,
            h = bodyH,
            kg0 = cur,
            target = target,
            weekly = weekly,
            act = act,
        )
        DmUi.toast(requireContext(), "已保存")
        Nav.back()
    }
}
