package com.hojhz.shilian.ui.train

import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlPlan
import com.hojhz.shilian.databinding.FragmentExercisePickerBinding
import com.hojhz.shilian.databinding.ItemPickerExBinding
import com.hojhz.shilian.databinding.ItemSessionChipBinding

/**
 * 动作库（tag = exercise_picker）：搜索 · 肌群 chip · 分组动作列表（加入 / 已加 / 替换）· 完成。
 *
 * 参数：dayId、mode（"add" 加入/移出 | "swap" 替换第 swapIndex 个动作）。
 */
class ExercisePickerFragment : Fragment() {

    private var _binding: FragmentExercisePickerBinding? = null
    private val binding get() = _binding!!

    private var dayId = ""
    private var mode = "add"
    private var swapIndex = -1
    private var mg = "全部"
    private var q = ""
    private var plan: SlPlan.Plan? = null
    private var day: SlPlan.Day? = null

    companion object {
        fun newInstance(dayId: String, mode: String, swapIndex: Int = -1): ExercisePickerFragment =
            ExercisePickerFragment().apply {
                arguments = Bundle().apply {
                    putString("dayId", dayId)
                    putString("mode", mode)
                    putInt("swapIndex", swapIndex)
                }
            }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentExercisePickerBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dayId = arguments?.getString("dayId").orEmpty()
        mode = arguments?.getString("mode") ?: "add"
        swapIndex = arguments?.getInt("swapIndex", -1) ?: -1

        binding.tvBack.setOnClickListener { Nav.back() }
        binding.btnDone.setOnClickListener { Nav.back() }
        binding.etSearch.doAfterTextChanged {
            q = it?.toString()?.trim().orEmpty()
            render()
        }
        buildChips()
    }

    override fun onResume() {
        super.onResume()
        reload()
        render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun reload() {
        val p = SlPlan.load()
        plan = p
        day = p.days.firstOrNull { it.id == dayId } ?: p.days.firstOrNull()
        day?.let { dayId = it.id }
    }

    private fun buildChips() {
        binding.chipRow.removeAllViews()
        (listOf("全部") + SlPlan.MLIST).forEach { name ->
            val chip = ItemSessionChipBinding.inflate(layoutInflater, binding.chipRow, false).root
            chip.text = name
            chip.setOnClickListener {
                mg = name
                paintChips()
                render()
            }
            binding.chipRow.addView(chip)
        }
        paintChips()
    }

    private fun paintChips() {
        for (i in 0 until binding.chipRow.childCount) {
            val chip = binding.chipRow.getChildAt(i) as? TextView ?: continue
            chip.paintChip(chip.text.toString() == mg)
        }
    }

    private fun render() {
        val d = day ?: return
        binding.tvTip.text = if (mode == "swap") "点一个动作替换掉原来那个" else "点右边的 + 加到这个训练日"
        binding.tvCount.text = d.ex.size.toString()

        val hit = SlPlan.LIB.filter { m ->
            val okMg = mg == "全部" || m.mg == mg
            val okQ = q.isEmpty() || (m.nm + m.mg + m.eq).contains(q, ignoreCase = true)
            okMg && okQ
        }

        binding.listBox.removeAllViews()
        if (hit.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = "没有匹配的动作。\n换个词，或者上面切到「全部」。"
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setTextColor(colorOf(R.color.muted))
                gravity = Gravity.CENTER
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(dp(16), dp(28), dp(16), dp(28))
            }
            binding.listBox.addView(empty)
            return
        }

        // 按肌群分组，保持动作库顺序
        val groups = LinkedHashMap<String, MutableList<SlPlan.LibItem>>()
        hit.forEach { groups.getOrPut(it.mg) { ArrayList() }.add(it) }

        groups.forEach { (groupName, items) ->
            binding.listBox.addView(groupHeader(groupName, items.size))
            val rows = LinearLayout(requireContext()).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_card)
            }
            val bindings = ArrayList<ItemPickerExBinding>()
            items.forEach { m ->
                val added = d.ex.any { it.id == m.id }
                val marked = added && mode != "swap"
                val row = ItemPickerExBinding.inflate(layoutInflater, rows, false)
                row.tvName.text = m.nm
                row.tvSub.text = "${m.eq} · ${m.mg}" + (if (m.main) " · 主项" else "") +
                    " · 约 ${fmtKg(m.kcal)} kcal/分钟"
                if (marked) {
                    row.tvName.setTextColor(colorOf(R.color.muted))
                    row.tvSub.setTextColor(colorOf(R.color.success_ink))
                    row.tvAdd.text = "✓"
                    row.tvAdd.setTextColor(colorOf(R.color.success))
                } else {
                    row.tvAdd.text = "+"
                    row.tvAdd.setTextColor(colorOf(R.color.muted))
                }
                row.root.setOnClickListener { pick(m) }
                row.tvAdd.setOnClickListener { pick(m) }
                bindings.add(row)
                rows.addView(row.root)
            }
            bindings.forEachIndexed { i, r -> r.vDivider.showDivider(i < bindings.size - 1) }
            binding.listBox.addView(rows)
        }
    }

    private fun groupHeader(title: String, count: Int): LinearLayout {
        val ctx = requireContext()
        val row = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.BOTTOM
            setPadding(0, dp(18), 0, dp(8))
        }
        val t = TextView(ctx).apply {
            text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(null, Typeface.BOLD)
            setTextColor(colorOf(R.color.text))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        val c = TextView(ctx).apply {
            text = "$count 个"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTextColor(colorOf(R.color.muted))
        }
        row.addView(t)
        row.addView(c)
        return row
    }

    private fun pick(m: SlPlan.LibItem) {
        val d = day ?: return
        val p = plan ?: return

        if (mode == "swap") {
            val old = d.ex.getOrNull(swapIndex)
            if (old == null) {
                Nav.back()
                return
            }
            old.id = m.id
            if (m.eq == "自重" && old.kg > 0) old.kg = 0.0
            SlPlan.save(p)
            toast("换成「${m.nm}」")
            Nav.back()
            return
        }

        val at = d.ex.indexOfFirst { it.id == m.id }
        if (at >= 0) {
            d.ex.removeAt(at)
            SlPlan.save(p)
            toast("已移出这天")
            render()
            return
        }
        if (d.ex.size >= 10) {
            toast("一个训练日最多 10 个动作")
            return
        }
        d.ex.add(
            SlPlan.Ex(
                id = m.id,
                sets = if (m.main) 4 else 3,
                reps = if (m.main) 8 else 12,
                kg = if (m.eq == "自重") 0.0 else 20.0,
                prog = m.main,
            )
        )
        SlPlan.save(p)
        toast("已加入，回去调组数和重量")
        render()
    }
}
