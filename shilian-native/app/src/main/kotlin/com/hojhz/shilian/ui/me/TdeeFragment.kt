package com.hojhz.shilian.ui.me

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlCalc
import com.hojhz.shilian.core.SlTdee
import com.hojhz.shilian.databinding.FragmentTdeeBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/** 动态 TDEE：用最近 28 天的饮食 + 体重记录，估每天真实消耗并一键采纳。 */
class TdeeFragment : Fragment() {

    private var _binding: FragmentTdeeBinding? = null
    private val binding get() = _binding!!

    private var est: SlTdee.Estimate? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTdeeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "动态 TDEE"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        binding.btnRecalc.setOnClickListener { refresh() }
        binding.btnApply.setOnClickListener { adopt() }

        binding.swAuto.setOnCheckedChangeListener(null)
        binding.swAuto.isChecked = SlTdee.isEnabled()
        binding.swAuto.setOnCheckedChangeListener { _, checked -> onAutoChecked(checked) }

        refresh()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    /** 重新 evaluate 并重绘。 */
    private fun refresh() {
        est = SlTdee.evaluate()
        render()
    }

    private fun confidenceCn(c: String): String = when (c) {
        "high" -> "高"
        "medium" -> "中"
        "low" -> "低"
        else -> "低"
    }

    private fun render() {
        val b = _binding ?: return
        val e = est ?: return
        val p = DmData.pref()
        val goal = DmData.goal()

        b.tvEst.text = if (e.ok) DmData.k(e.estKcal, p) else "—"
        b.tvEstUnit.text = DmData.ku(p) + "/天"

        val avg = if (e.loggedDays > 0) DmData.k(e.avgIntakeKcal, p) else "—"
        val slope = if (e.ok) {
            (if (e.slopeKgWeek < 0) "−" else if (e.slopeKgWeek > 0) "+" else "") +
                DmData.w(abs(e.slopeKgWeek), p) + " " + DmData.wu(p) + "/周"
        } else "—"
        b.tvDetail.text = "近 28 天平均摄入 $avg ${DmData.ku(p)} · 体重趋势 $slope · " +
            "记录 ${e.loggedDays} 天 / 称重 ${e.weighDays} 次 · 置信度 ${confidenceCn(e.confidence)}"
        b.tvNote.text = if (e.ok) e.note else ""

        if (e.ok) {
            val kcal = SlCalc.dailyKcal(e.estKcal.toDouble(), goal.weekly)
            val m = SlCalc.macros(kcal, goal.weight)
            val pi = m.protein.roundToInt()
            val fi = m.fat.roundToInt()
            val ci = max(0, ((kcal - pi * 4 - fi * 9) / 4.0).roundToInt())
            b.tvSuggest.text = "建议每日摄入 ${DmData.k(kcal, p)} ${DmData.ku(p)}"
            b.tvSuggestSub.text = "采纳后目标：蛋白 $pi g · 碳水 $ci g · 脂肪 $fi g（按当前目标体重算）"
        } else {
            b.tvSuggest.text = "建议每日摄入 — ${DmData.ku(p)}"
            b.tvSuggestSub.text = "采纳后会按当前目标体重算三大营养素，并更新目标里的每日热量"
        }
        b.btnApply.isEnabled = e.ok
        b.btnApply.alpha = if (e.ok) 1f else 0.4f

        b.cardInsufficient.visibility = if (e.ok) View.GONE else View.VISIBLE
        if (!e.ok) {
            val needFood = max(0, 14 - e.loggedDays)
            b.tvProgressIntake.text = "已记录 ${e.loggedDays} 天 / 至少还需 $needFood 天"
            b.tvProgressWeight.text = "称重 ${e.weighDays} 次 / 至少需要 4 次"
            b.tvInsufficientNote.text = e.note
        }

        val enabled = SlTdee.isEnabled()
        b.tvAutoSub.text = if (enabled) {
            val last = SlTdee.lastApplied()
            if (last.isNotEmpty()) "已开启 · 上次更新 $last" else "已开启 · 每周首次打开 App 自动更新每日预算"
        } else {
            "开启后每周首次打开 App 自动更新每日预算"
        }
    }

    private fun adopt() {
        val e = est ?: return
        if (!e.ok) {
            DmUi.toast(requireContext(), "数据还不够，先多记几天")
            return
        }
        if (SlTdee.apply(e)) {
            DmUi.toast(requireContext(), "已采用")
            refresh()
        } else {
            DmUi.toast(requireContext(), "采用失败")
        }
    }

    private fun onAutoChecked(checked: Boolean) {
        SlTdee.setEnabled(checked)
        if (checked) {
            val applied = SlTdee.autoApplyIfDue()
            val e = SlTdee.evaluate()
            val msg = when {
                applied -> "已开启，本周已按动态 TDEE 更新每日预算"
                !e.ok -> "已开启 · 数据还不够，先记录饮食和体重"
                e.confidence == "low" -> "已开启 · 当前置信度低，暂不自动更新"
                SlTdee.isAutoDue() -> "已开启 · 下次打开 App 时自动更新"
                else -> "已开启 · 本周已更新过"
            }
            DmUi.toast(requireContext(), msg)
        } else {
            DmUi.toast(requireContext(), "已关闭每周自动更新")
        }
        refresh()
    }

    companion object {
        /** static helper：别的页面可直接 newInstance() 后包 Nav.Entry 进入。 */
        @JvmStatic
        fun newInstance(): TdeeFragment = TdeeFragment()
    }
}
