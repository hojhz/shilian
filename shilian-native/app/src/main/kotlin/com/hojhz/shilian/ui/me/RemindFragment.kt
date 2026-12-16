package com.hojhz.shilian.ui.me

import android.app.TimePickerDialog
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.widget.SwitchCompat
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlNotify
import com.hojhz.shilian.databinding.FragmentRemindBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi
import java.util.Locale

/** 提醒设置：总开关 / 5 个提醒项（时间 + 开关 + 星期）/ 静音时段 / 保存。 */
class RemindFragment : Fragment() {

    private var _binding: FragmentRemindBinding? = null
    private val binding get() = _binding!!

    private var state = DmData.remind()

    private data class RowUi(
        val id: String,
        val row: LinearLayout,
        val sub: TextView,
        val time: TextView,
        val sw: SwitchCompat,
    )

    private val rows = ArrayList<RowUi>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentRemindBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "提醒"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        state = DmData.remind()
        rows.clear()

        binding.swMaster.setOnCheckedChangeListener { _, checked ->
            if (state.master != checked) {
                state.master = checked
                paint()
            }
        }

        val ctx = requireContext()
        val container = binding.rowsRemind
        for ((id, name) in DmData.REMIND_NAMES) {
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
            row.gravity = Gravity.CENTER_VERTICAL
            row.minimumHeight = DmUi.dp(ctx, 64f)
            row.setPadding(DmUi.dp(ctx, 16f), DmUi.dp(ctx, 8f), DmUi.dp(ctx, 12f), DmUi.dp(ctx, 8f))

            val grow = LinearLayout(ctx)
            grow.orientation = LinearLayout.VERTICAL
            grow.addView(DmUi.tv(ctx, name, 15f, DmUi.col(ctx, R.color.text)))
            val sub = DmUi.tv(ctx, "", 12f, DmUi.col(ctx, R.color.muted))
            sub.setPadding(0, DmUi.dp(ctx, 2f), 0, 0)
            grow.addView(sub)
            row.addView(grow, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val time = DmUi.tv(ctx, "", 13f, DmUi.col(ctx, R.color.accent))
            time.gravity = Gravity.CENTER
            time.minWidth = DmUi.dp(ctx, 54f)
            time.minimumHeight = DmUi.dp(ctx, 44f)
            time.setPadding(DmUi.dp(ctx, 6f), 0, DmUi.dp(ctx, 6f), 0)
            row.addView(time, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                DmUi.dp(ctx, 44f)
            ))

            val sw = DmUi.switchView(ctx)
            val slp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            slp.marginStart = DmUi.dp(ctx, 4f)
            row.addView(sw, slp)

            container.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))

            time.setOnClickListener { if (state.master) showTimePicker(id) }
            sub.setOnClickListener { if (state.master) showDaysDialog(id) }
            sw.setOnCheckedChangeListener { _, checked ->
                val it = state.items[id] ?: return@setOnCheckedChangeListener
                if (it.on != checked) {
                    if (!state.master) state.master = true
                    it.on = checked
                    paint()
                }
            }
            rows.add(RowUi(id, row, sub, time, sw))
        }

        binding.rowQuiet.setOnClickListener { pickQuiet() }
        binding.btnSave.setOnClickListener { save() }

        paint()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun subFor(id: String, it: DmData.RemindItem): String {
        val days = DmData.dayLabel(it.days)
        return when (id) {
            "lunch", "dinner" -> "$days · 没记才提醒"
            "train" -> "$days · 提前 30 分"
            "weight" -> "$days 早上"
            else -> "上周的热量、训练、体重变化"
        }
    }

    private fun paint() {
        val b = _binding ?: return
        val ctx = requireContext()
        b.swMaster.isChecked = state.master

        for (ui in rows) {
            val it = state.items[ui.id] ?: continue
            ui.sw.isChecked = it.on
            ui.row.alpha = if (state.master) 1f else 0.5f
            ui.time.isEnabled = state.master
            ui.sub.isEnabled = state.master
            ui.time.setTextColor(DmUi.col(ctx, if (state.master) R.color.accent else R.color.muted))
            ui.time.text = if (ui.id == "weekly") {
                DmData.dayLabel(it.days) + " " + String.format(Locale.US, "%02d:%02d", it.h, it.m)
            } else {
                String.format(Locale.US, "%02d:%02d", it.h, it.m)
            }
            ui.sub.text = subFor(ui.id, it)
        }

        b.tvQuietVal.text = DmData.quietLabel(state.quiet)
        val count = DmData.remindCount(state)
        b.tvStatusSub.text = when {
            !state.master -> "提醒总开关关着，一条都不会响"
            count == 0 -> "没有开启的提醒项，保存后不会排任何提醒"
            else -> "按当前设置将排 $count 条提醒 · 到点由系统通知栏弹出"
        }
    }

    private fun showTimePicker(id: String) {
        val it = state.items[id] ?: return
        TimePickerDialog(
            requireContext(),
            { _, h, m ->
                it.h = h
                it.m = m
                paint()
            },
            it.h, it.m, true,
        ).show()
    }

    private fun showDaysDialog(id: String) {
        val item = state.items[id] ?: return
        val order = listOf(1, 2, 3, 4, 5, 6, 0)
        val labels = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
        val checked = BooleanArray(7) { order[it] in item.days }

        AlertDialog.Builder(requireContext())
            .setTitle("哪些天提醒")
            .setMultiChoiceItems(labels, checked) { _, which, isChecked ->
                checked[which] = isChecked
            }
            .setPositiveButton("确定") { _, _ ->
                item.days = order.filterIndexed { i, _ -> checked[i] }.toMutableList()
                paint()
            }
            .setNeutralButton("每天") { _, _ ->
                item.days = mutableListOf(0, 1, 2, 3, 4, 5, 6)
                paint()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun pickQuiet() {
        val q = state.quiet
        TimePickerDialog(
            requireContext(),
            { _, h, m ->
                q.fromH = h
                q.fromM = m
                TimePickerDialog(
                    requireContext(),
                    { _, h2, m2 ->
                        q.toH = h2
                        q.toM = m2
                        paint()
                    },
                    q.toH, q.toM, true,
                ).show()
            },
            q.fromH, q.fromM, true,
        ).show()
    }

    private fun save() {
        DmData.saveRemind(state)
        try {
            SlNotify.sync(requireContext())
        } catch (_: Throwable) {
        }
        DmUi.toast(requireContext(), "已保存")
        Nav.back()
    }
}
