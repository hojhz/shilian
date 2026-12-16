package com.hojhz.shilian.ui.train

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlPlan
import com.hojhz.shilian.databinding.FragmentTrainTemplateBinding
import com.hojhz.shilian.databinding.ItemTemplateBinding
import kotlin.math.roundToInt

/**
 * 计划库（tag = train_template）：5 张模板卡（名称 + 统计 + 动作排布 + 套用/使用中）+ 自定义计划卡。
 */
class TrainTemplateFragment : Fragment() {

    private var _binding: FragmentTrainTemplateBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTrainTemplateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.tvBack.setOnClickListener { Nav.back() }
        binding.customCard.setOnClickListener { Nav.back() }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun setCount(days: List<SlPlan.Day>): Int = days.sumOf { d -> d.ex.sumOf { it.sets } }

    private fun avgMinutes(days: List<SlPlan.Day>): Int =
        if (days.isEmpty()) 0 else days.map { SlPlan.minutes(it) }.average().roundToInt()

    private fun render() {
        val cur = SlPlan.load()
        binding.boxThree.removeAllViews()
        binding.boxFour.removeAllViews()

        SlPlan.TPL.forEach { t ->
            val item = ItemTemplateBinding.inflate(layoutInflater, binding.boxThree, false)
            item.tvName.text = t.nm
            item.tvTag.text = t.tag
            item.tvDesc.text = t.desc
            item.tvMeta.text = "每周 ${t.days.size} 练 · 每次约 ${avgMinutes(t.days)} 分 · 每周 ${setCount(t.days)} 组"
            item.tvDays.text = t.days.joinToString(" · ") { it.nm.substringBefore(" · ") }

            val on = SlPlan.isUsing(t.id)
            if (on) {
                item.btnApply.text = "✓ 使用中"
                item.btnApply.setTextColor(colorOf(R.color.success_ink))
                item.btnApply.setBackgroundResource(R.drawable.bg_chip)
                item.btnApply.isClickable = false
                item.btnApply.setOnClickListener(null)
            } else {
                item.btnApply.text = "套用"
                item.btnApply.setTextColor(colorOf(R.color.text))
                item.btnApply.setBackgroundResource(R.drawable.bg_tpl_apply)
                item.btnApply.setOnClickListener {
                    val applied = SlPlan.apply(t.id)
                    if (applied == null) {
                        toast("套用失败")
                        return@setOnClickListener
                    }
                    toast("已套用「${applied.nm}」")
                    if (!Nav.backTo("train")) Nav.back()
                }
            }
            if (t.grp == "四分化") binding.boxFour.addView(item.root) else binding.boxThree.addView(item.root)
        }

        val planned = cur.days.sumOf { it.ex.size }
        if (planned > 0) {
            binding.tvCustomNm.text = "自定义计划 · ${cur.nm}"
            binding.tvCustomSub.text = "每周 ${cur.days.size} 天 · $planned 个动作 · ${setCount(cur.days)} 组 · 点开回训练计划编辑"
        } else {
            binding.tvCustomNm.text = "自定义计划"
            binding.tvCustomSub.text = "自己排训练日、动作和组数"
        }
    }
}
