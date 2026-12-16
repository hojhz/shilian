package com.hojhz.shilian.ui.me

import android.content.res.ColorStateList
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.databinding.FragmentDataExportBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 数据导出：范围分段 / 勾选类别 / 导出 CSV / JSON 备份 / 从备份恢复。 */
class DataExportFragment : Fragment() {

    private var _binding: FragmentDataExportBinding? = null
    private val binding get() = _binding!!

    private var range = 90
    private var lastTotal = 0
    private val selected = HashSet<DmData.ExportCat>().apply {
        addAll(DmData.ExportCat.values())
    }

    private data class RowRef(
        val cat: DmData.ExportCat,
        val row: LinearLayout,
        val check: CheckBox,
        val count: TextView,
    )

    private val rows = ArrayList<RowRef>()

    private val openDoc = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) onPicked(uri)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentDataExportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "数据导出"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        val ctx = requireContext()

        val seg = DmUi.SegControl(ctx, listOf("近 90 天", "全部", "近 30 天"), 0) { idx ->
            range = listOf(90, 0, 30)[idx]
            render()
        }
        binding.segRangeHost.addView(seg, DmUi.lpMatch())

        buildRows()
        buildActions()

        binding.btnExport.setOnClickListener { doExport() }
        render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun buildRows() {
        val ctx = requireContext()
        val container = binding.listExport
        container.removeAllViews()
        rows.clear()

        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        val tint = ColorStateList(
            states,
            intArrayOf(DmUi.col(ctx, R.color.accent), DmUi.col(ctx, R.color.line_strong))
        )

        DmData.ExportCat.values().forEach { cat ->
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
            row.minimumHeight = DmUi.dp(ctx, 60f)
            row.setPadding(DmUi.dp(ctx, 12f), DmUi.dp(ctx, 10f), DmUi.dp(ctx, 16f), DmUi.dp(ctx, 10f))

            val cb = CheckBox(ctx)
            cb.buttonTintList = tint
            cb.isChecked = cat in selected
            row.addView(cb, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))

            val grow = LinearLayout(ctx)
            grow.orientation = LinearLayout.VERTICAL
            grow.addView(DmUi.tv(ctx, cat.title, 15f, DmUi.col(ctx, R.color.text)))
            val sub = DmUi.tv(ctx, cat.sub, 12f, DmUi.col(ctx, R.color.muted))
            sub.setPadding(0, DmUi.dp(ctx, 2f), 0, 0)
            grow.addView(sub)
            val glp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            glp.marginStart = DmUi.dp(ctx, 4f)
            row.addView(grow, glp)

            val count = DmUi.tv(ctx, "0 行", 11f, DmUi.col(ctx, R.color.muted))
            val clp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            clp.marginStart = DmUi.dp(ctx, 8f)
            row.addView(count, clp)

            row.setOnClickListener {
                cb.isChecked = !cb.isChecked
            }
            cb.setOnCheckedChangeListener { _, checked ->
                if (checked) selected.add(cat) else selected.remove(cat)
                render()
            }

            container.addView(row, LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ))
            rows.add(RowRef(cat, row, cb, count))
        }
    }

    private fun buildActions() {
        val ctx = requireContext()
        binding.rowsActions.removeAllViews()
        DmUi.addRow(
            binding.rowsActions,
            DmUi.RowSpec(
                title = "从备份恢复",
                sub = "选一份之前导出的 JSON，覆盖当前所有记录",
                value = "选择文件",
                valueSmall = true,
                chevron = true,
            )
        ) {
            try {
                openDoc.launch(arrayOf("*/*"))
            } catch (_: Throwable) {
                DmUi.toast(ctx, "没有可用的文件选择器")
            }
        }
        DmUi.addRow(
            binding.rowsActions,
            DmUi.RowSpec(
                title = "备份全部数据",
                sub = "导出 JSON 快照（含饮食、训练、体重、偏好）",
                value = "备份",
                valueSmall = true,
                chevron = true,
            )
        ) { doBackup() }
    }

    private fun render() {
        val b = _binding ?: return
        val counts = DmData.exportCounts(range)
        var total = 0
        var files = 0
        for (r in rows) {
            val n = counts.of(r.cat)
            r.count.text = if (n > 0) DmData.nf(n) + " 行" else "没记录"
            r.row.alpha = if (n == 0) 0.55f else 1f
            if (r.cat in selected) {
                total += n
                if (n > 0) files++
            }
        }
        lastTotal = total
        b.tvRows.text = DmData.nf(total)
        b.tvRowsUnit.text = "行 · $files 个文件"

        val today = DmData.today()
        val earliest = run {
            val cands = ArrayList<String>()
            DmData.weights().firstOrNull()?.d?.let { if (it.isNotEmpty()) cands.add(it) }
            DmData.allMeals().keys.minOrNull()?.let { if (it.isNotEmpty()) cands.add(it) }
            cands.minOrNull() ?: today
        }
        b.tvRangeSub.text = if (range <= 0) {
            DmData.cn(earliest) + " – " + DmData.cn(today) + "（全部）"
        } else {
            DmData.cn(DmData.fromKey(range)) + " – " + DmData.cn(today)
        }

        b.btnExport.text = if (total > 0) "导出 ${DmData.nf(total)} 行" else "还没有可导出的记录"
        b.btnExport.isEnabled = total > 0
        b.btnExport.alpha = if (total > 0) 1f else 0.4f
    }

    private fun doExport() {
        val b = _binding ?: return
        if (lastTotal <= 0) return
        val ctx = requireContext()
        try {
            val csv = DmData.buildCSV(range, selected.toSet())
            val stamp = DmData.today().replace("-", "")
            val file = File(ctx.filesDir, "食练导出-$stamp.csv")
            file.writeText(csv, Charsets.UTF_8)
            val shared = DmUi.shareFile(ctx, file, "text/csv", "保存或发送")
            DmData.markBackup()
            b.btnExport.text = if (shared) "已导出，去「文件」里看看" else "已保存到应用文件"
            b.btnExport.postDelayed({ if (_binding != null) render() }, 2600)
        } catch (_: Throwable) {
            DmUi.toast(ctx, "导出失败，再试一次")
        }
    }

    private fun doBackup() {
        val ctx = requireContext()
        try {
            val json = DmData.backupJSON()
            val now = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())
            val file = File(ctx.filesDir, "食练备份-$now.json")
            file.writeText(json, Charsets.UTF_8)
            DmUi.shareFile(ctx, file, "application/json", "保存或发送备份")
            DmData.markBackup()
            DmUi.toast(ctx, "已生成备份")
            render()
        } catch (_: Throwable) {
            DmUi.toast(ctx, "备份失败，再试一次")
        }
    }

    private fun onPicked(uri: Uri) {
        val ctx = requireContext()
        val text = try {
            ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (_: Throwable) {
            null
        }
        if (text.isNullOrBlank()) {
            DmUi.toast(ctx, "读取文件失败")
            return
        }
        DmUi.confirm(ctx, "从备份恢复", "用这份备份覆盖当前所有记录？", "恢复") {
            try {
                val n = DmData.restoreBackup(text)
                DmUi.toast(ctx, "已恢复 $n 个数据键")
                render()
            } catch (_: Throwable) {
                DmUi.toast(ctx, "恢复失败：不是合法的备份文件")
            }
        }
    }
}
