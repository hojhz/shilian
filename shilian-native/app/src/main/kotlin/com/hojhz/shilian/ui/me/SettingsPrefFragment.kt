package com.hojhz.shilian.ui.me

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.databinding.FragmentSettingsPrefBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi
import kotlin.math.max

/** 单位与偏好：制式 / 体重单位 / 能量 / 周起始 + 实时预览。 */
class SettingsPrefFragment : Fragment() {

    private var _binding: FragmentSettingsPrefBinding? = null
    private val binding get() = _binding!!

    private var system = "metric"
    private var weight = "kg"
    private var energy = "kcal"
    private var week = "mon"

    private var segSystem: DmUi.SegControl? = null
    private var segWeight: DmUi.SegControl? = null
    private var segEnergy: DmUi.SegControl? = null
    private var segWeek: DmUi.SegControl? = null

    private val systemVals = listOf("metric", "imperial")
    private val weightVals = listOf("kg", "jin", "lb")
    private val energyVals = listOf("kcal", "kj")
    private val weekVals = listOf("mon", "sun")

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentSettingsPrefBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "单位与偏好"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        val pref = DmData.pref()
        system = pref.system
        weight = pref.weight
        energy = pref.energy
        week = pref.week

        val ctx = requireContext()

        val sSys = DmUi.SegControl(ctx, listOf("公制", "英制"), systemVals.indexOf(system).coerceAtLeast(0)) { idx ->
            system = systemVals[idx]
            if (system == "imperial") {
                weight = "lb"
            } else if (weight == "lb") {
                weight = "kg"
            }
            syncSegs()
            renderPreview()
        }
        segSystem = sSys
        addPrefRow("计量制式", "一键切换整套单位", sSys)

        val sWt = DmUi.SegControl(ctx, listOf("公斤", "斤", "磅"), weightVals.indexOf(weight).coerceAtLeast(0)) { idx ->
            weight = weightVals[idx]
            system = if (weight == "lb") "imperial" else "metric"
            syncSegs()
            renderPreview()
        }
        segWeight = sWt
        addPrefRow("体重", "称重和趋势都按这个", sWt)

        val sEn = DmUi.SegControl(ctx, listOf("千卡", "千焦"), energyVals.indexOf(energy).coerceAtLeast(0)) { idx ->
            energy = energyVals[idx]
            renderPreview()
        }
        segEnergy = sEn
        addPrefRow("能量", "热量预算、食物库、报告", sEn)

        val sWk = DmUi.SegControl(ctx, listOf("周一", "周日"), weekVals.indexOf(week).coerceAtLeast(0)) { idx ->
            week = weekVals[idx]
            renderPreview()
        }
        segWeek = sWk
        addPrefRow("一周从哪天开始", "影响周报和训练周条", sWk)

        binding.btnSave.setOnClickListener {
            DmData.savePref(DmData.Pref(system, weight, energy, week))
            DmUi.toast(requireContext(), "已保存")
            Nav.back()
        }
        renderPreview()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun addPrefRow(title: String, sub: String, seg: DmUi.SegControl) {
        val ctx = requireContext()
        val container = binding.rowsPrefs
        if (container.childCount > 0) {
            val d = View(ctx)
            d.setBackgroundColor(DmUi.col(ctx, R.color.line))
            val dlp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                DmUi.dp(ctx, 1f).coerceAtLeast(1)
            )
            dlp.marginStart = DmUi.dp(ctx, 16f)
            container.addView(d, dlp)
        }

        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = android.view.Gravity.CENTER_VERTICAL
        row.minimumHeight = DmUi.dp(ctx, 64f)
        row.setPadding(DmUi.dp(ctx, 16f), DmUi.dp(ctx, 10f), DmUi.dp(ctx, 12f), DmUi.dp(ctx, 10f))

        val left = LinearLayout(ctx)
        left.orientation = LinearLayout.VERTICAL
        left.addView(DmUi.tv(ctx, title, 15f, DmUi.col(ctx, R.color.text)))
        val s = DmUi.tv(ctx, sub, 12f, DmUi.col(ctx, R.color.muted))
        s.setPadding(0, DmUi.dp(ctx, 2f), 0, 0)
        left.addView(s)
        row.addView(left, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val slp = LinearLayout.LayoutParams(DmUi.dp(ctx, 150f), ViewGroup.LayoutParams.WRAP_CONTENT)
        slp.marginStart = DmUi.dp(ctx, 8f)
        row.addView(seg, slp)

        container.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
    }

    private fun syncSegs() {
        segSystem?.setSelected(systemVals.indexOf(system).coerceAtLeast(0), false)
        segWeight?.setSelected(weightVals.indexOf(weight).coerceAtLeast(0), false)
        segEnergy?.setSelected(energyVals.indexOf(energy).coerceAtLeast(0), false)
        segWeek?.setSelected(weekVals.indexOf(week).coerceAtLeast(0), false)
    }

    private fun renderPreview() {
        val b = _binding ?: return
        val pv = DmData.Pref(system, weight, energy, week)
        val goal = DmData.goal()
        val wKg = DmData.lastWeight()?.kg ?: goal.start.takeIf { it > 0 } ?: 76.4
        val kcal = goal.kcal
        val todayKcal = DmData.allMeals()[DmData.today()]?.sumOf { it.kcal } ?: 0
        val left = max(0, kcal - todayKcal)

        b.tvPvWeight.text = DmData.w(wKg, pv)
        b.tvPvWeightUnit.text = DmData.wu(pv)
        b.tvPvKcal.text = DmData.k(kcal, pv)
        b.tvPvKcalUnit.text = DmData.ku(pv)
        b.tvPvLeft.text = DmData.k(left, pv)
        b.tvPvLeftUnit.text = DmData.ku(pv)
    }
}
