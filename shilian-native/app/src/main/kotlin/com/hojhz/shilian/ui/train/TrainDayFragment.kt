package com.hojhz.shilian.ui.train

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlPlan
import com.hojhz.shilian.databinding.FragmentTrainDayBinding
import com.hojhz.shilian.databinding.ItemDayWeekBinding
import com.hojhz.shilian.databinding.ItemTrainExBinding

/**
 * 训练日编辑页（tag = train_day）：训练日名 · 练哪天 · 动作清单 ·
 * 添加动作 · 动作操作底部弹层（组数/次数/重量步进、渐进、上移/下移/换一个/删除）· 保存。
 */
class TrainDayFragment : Fragment() {

    private var _binding: FragmentTrainDayBinding? = null
    private val binding get() = _binding!!

    private var dayId = ""
    private var plan: SlPlan.Plan? = null
    private var day: SlPlan.Day? = null
    private var cur = -1
    private var settingName = false
    private var settingProg = false

    companion object {
        fun newInstance(dayId: String): TrainDayFragment = TrainDayFragment().apply {
            arguments = Bundle().apply { putString("dayId", dayId) }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentTrainDayBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        dayId = arguments?.getString("dayId").orEmpty()

        binding.tvBack.setOnClickListener { saveAndBack() }
        binding.btnSave.setOnClickListener { saveAndBack() }
        binding.btnAdd.setOnClickListener { goPicker("add", -1) }
        binding.sheetScrim.setOnClickListener { closeSheet(); render() }
        binding.btnSheetClose.setOnClickListener { closeSheet(); render() }

        binding.etName.doAfterTextChanged { s ->
            if (settingName) return@doAfterTextChanged
            val d = day ?: return@doAfterTextChanged
            d.nm = s?.toString()?.trim().orEmpty().ifEmpty { "未命名训练日" }
            persist()
        }

        binding.btnSetsMinus.setOnClickListener { step("sets", -1) }
        binding.btnSetsPlus.setOnClickListener { step("sets", 1) }
        binding.btnRepsMinus.setOnClickListener { step("reps", -1) }
        binding.btnRepsPlus.setOnClickListener { step("reps", 1) }
        binding.btnKgMinus.setOnClickListener { step("kg", -1) }
        binding.btnKgPlus.setOnClickListener { step("kg", 1) }

        binding.swProg.setOnCheckedChangeListener { _, checked ->
            if (settingProg) return@setOnCheckedChangeListener
            val d = day ?: return@setOnCheckedChangeListener
            val e = d.ex.getOrNull(cur) ?: return@setOnCheckedChangeListener
            e.prog = checked
            persist()
            if (checked) toast("已开启渐进，下次开始加重量")
        }

        binding.btnUp.setOnClickListener { move(-1) }
        binding.btnDown.setOnClickListener { move(1) }
        binding.btnSwap.setOnClickListener {
            val d = day ?: return@setOnClickListener
            if (cur in d.ex.indices) goPicker("swap", cur)
        }
        binding.btnDel.setOnClickListener {
            val d = day ?: return@setOnClickListener
            if (cur in d.ex.indices) {
                d.ex.removeAt(cur)
                persist()
                closeSheet()
                render()
                toast("已从这天删掉")
            }
        }
    }

    override fun onResume() {
        super.onResume()
        closeSheet()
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

    private fun persist() {
        plan?.let { SlPlan.save(it) }
    }

    private fun saveAndBack() {
        persist()
        toast("已保存")
        Nav.back()
    }

    private fun goPicker(mode: String, index: Int) {
        val d = day ?: return
        persist()
        Nav.go(Nav.Entry("exercise_picker") { ExercisePickerFragment.newInstance(d.id, mode, index) })
    }

    private fun render() {
        val d = day ?: run {
            toast("训练日不存在")
            Nav.back()
            return
        }
        val p = plan ?: return

        if (binding.etName.text.toString() != d.nm) {
            settingName = true
            binding.etName.setText(d.nm)
            binding.etName.setSelection(binding.etName.text.length)
            settingName = false
        }

        // 练哪天
        binding.weekBtns.removeAllViews()
        for (i in 0..6) {
            val used = p.days.firstOrNull { it.id != d.id && it.wd == i }
            val selected = d.wd == i
            val item = ItemDayWeekBinding.inflate(layoutInflater, binding.weekBtns, false)
            item.root.layoutParams = LinearLayout.LayoutParams(0, dp(56), 1f).apply {
                setMargins(dp(2), 0, dp(2), 0)
            }
            item.tvWd.text = SlPlan.WD[i].substring(1)
            item.tvOcc.text = if (used != null) "已占" else "空"
            item.root.setBackgroundResource(if (selected) R.drawable.bg_chip_on else R.drawable.bg_week_btn)
            item.tvWd.setTextColor(colorOf(if (selected) R.color.primary_ink else R.color.muted))
            item.tvOcc.setTextColor(colorOf(if (selected) R.color.primary_ink else R.color.muted))
            item.tvOcc.alpha = if (selected) 0.66f else 1f
            item.root.setOnClickListener { pickWd(i) }
            binding.weekBtns.addView(item.root)
        }
        binding.tvWdHint.text = if (d.wd in 0..6) SlPlan.WD[d.wd] else "还没选"

        val conflict = if (d.wd in 0..6) p.days.firstOrNull { it.id != d.id && it.wd == d.wd } else null
        if (conflict != null) {
            binding.tvBusy.visibility = View.VISIBLE
            binding.tvBusy.text = "${SlPlan.WD[d.wd]}已经排了「${conflict.nm}」，选别的日子更清楚。"
        } else {
            binding.tvBusy.visibility = View.GONE
        }

        // 动作清单
        binding.tvStat.text = "${d.ex.size} 个动作 · ${SlPlan.totalSets(d)} 组 · ${SlPlan.minutes(d)} 分钟"
        binding.listEx.removeAllViews()
        if (d.ex.isEmpty()) {
            val empty = TextView(requireContext()).apply {
                text = "这天还没排动作。\n点下面「添加动作」从动作库挑。"
                setTextSize(13f)
                setTextColor(colorOf(R.color.muted))
                gravity = android.view.Gravity.CENTER
                setLineSpacing(dp(3).toFloat(), 1f)
                setPadding(dp(16), dp(22), dp(16), dp(22))
            }
            binding.listEx.addView(empty)
        } else {
            val rows = ArrayList<ItemTrainExBinding>()
            d.ex.forEachIndexed { i, e ->
                val m = SlPlan.ex(e.id)
                val row = ItemTrainExBinding.inflate(layoutInflater, binding.listEx, false)
                row.tvIdx.text = String.format("%02d", i + 1)
                row.tvName.text = m.nm
                row.tvSub.text = "${e.sets} 组 × ${e.reps} 次 · ${fmtKg(e.kg)} kg · ${m.mg}" +
                    if (e.prog) " · 渐进" else ""
                row.tvTail.text = "✎"
                row.tvTail.setTextSize(16f)
                row.tvTail.setTextColor(colorOf(R.color.muted))
                row.tvTail.setPadding(dp(10), dp(8), dp(10), dp(8))
                row.tvTail.setOnClickListener { openSheet(i) }
                row.root.setOnClickListener { openSheet(i) }
                rows.add(row)
                binding.listEx.addView(row.root)
            }
            rows.forEachIndexed { i, r -> r.vDivider.showDivider(i < rows.size - 1) }
        }
    }

    private fun pickWd(wd: Int) {
        val d = day ?: return
        val p = plan ?: return
        if (d.wd == wd) return
        val other = p.days.firstOrNull { it.id != d.id && it.wd == wd }
        if (other != null) {
            other.wd = d.wd
            toast("和「${other.nm}」换了日子")
        }
        d.wd = wd
        persist()
        render()
    }

    // ===================== 底部弹层 =====================

    private fun openSheet(i: Int) {
        val d = day ?: return
        if (i !in d.ex.indices) return
        cur = i
        binding.sheetRoot.visibility = View.VISIBLE
        paintSheet()
    }

    private fun closeSheet() {
        if (_binding != null) binding.sheetRoot.visibility = View.GONE
        cur = -1
    }

    private fun paintSheet() {
        val d = day ?: return
        val e = d.ex.getOrNull(cur) ?: return
        val m = SlPlan.ex(e.id)
        binding.tvSheetTitle.text = "${cur + 1} · ${m.nm}（${m.eq}）"
        binding.tvSets.text = e.sets.toString()
        binding.tvReps.text = e.reps.toString()
        binding.tvKg.text = fmtKg(e.kg)

        settingProg = true
        binding.swProg.isChecked = e.prog
        settingProg = false

        val canUp = cur > 0
        val canDown = cur < d.ex.size - 1
        binding.btnUp.isEnabled = canUp
        binding.btnUp.alpha = if (canUp) 1f else 0.35f
        binding.btnDown.isEnabled = canDown
        binding.btnDown.alpha = if (canDown) 1f else 0.35f
    }

    private fun step(field: String, dir: Int) {
        val d = day ?: return
        val e = d.ex.getOrNull(cur) ?: return
        val m = SlPlan.ex(e.id)
        when (field) {
            "sets" -> e.sets = (e.sets + dir).coerceIn(1, 10)
            "reps" -> {
                val delta = if (dir > 0) (if (e.reps >= 12) 2 else 1) else (if (e.reps > 12) -2 else -1)
                e.reps = (e.reps + delta).coerceIn(1, 30)
            }
            "kg" -> {
                val unit = if (m.eq == "哑铃" || m.eq == "自重") 2.0 else 2.5
                e.kg = round1(Math.max(0.0, e.kg + dir * unit))
            }
        }
        persist()
        paintSheet()
    }

    private fun move(dir: Int) {
        val d = day ?: return
        val to = cur + dir
        if (cur !in d.ex.indices || to !in d.ex.indices) return
        val item = d.ex.removeAt(cur)
        d.ex.add(to, item)
        persist()
        closeSheet()
        render()
    }
}
