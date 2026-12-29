package com.hojhz.shilian.ui.onboard

import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlCalc
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.ui.common.SlUi
import com.hojhz.shilian.ui.home.HomeFragment
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 首次启动引导：填身体数据 → 用 Mifflin-St Jeor 算出每日建议摄入与三大宏 → 写档案 + 目标。
 *
 * 只在 SlData.needOnboard()（profile.done == 0）时由 MainActivity 作为根页面展示；
 * 完成后 switchTab 回首页，之后不再出现。
 */
class OnboardingFragment : Fragment() {

    private val actNames = listOf("久坐", "轻度", "中度", "高强度")
    private val actFactors = listOf(1.2, 1.375, 1.55, 1.725)
    private val weeklyOptions = listOf(0.25, 0.5, 0.75)

    private var sex = "m"
    private var act = 1
    private var weekly = 0.5

    private var etName: EditText? = null
    private var etAge: EditText? = null
    private var etH: EditText? = null
    private var etW: EditText? = null
    private var etTarget: EditText? = null
    private var tvPreview: TextView? = null
    private var previewBox: LinearLayout? = null
    private var sexRow: LinearLayout? = null
    private var weeklyRow: LinearLayout? = null
    private var actRow: LinearLayout? = null

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val ctx = requireContext()
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(SlUi.col(ctx, R.color.bg))

        val scroll = ScrollView(ctx)
        val page = LinearLayout(ctx)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(ctx, 20), dp(ctx, 32), dp(ctx, 20), dp(ctx, 24))
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        // ---- 标题 ----
        page.addView(SlUi.tv(ctx, "欢迎使用食练", 28f, SlUi.col(ctx, R.color.text), bold = true))
        page.addView(SlUi.tv(ctx, "先填几个数，帮你算出每天该吃多少。", 15f, SlUi.col(ctx, R.color.muted))
            .also { it.setPadding(0, dp(ctx, 8), 0, 0) })

        // ---- 称呼 ----
        val nameCard = SlUi.card(ctx)
        etName = input(ctx, "", "怎么称呼你（可不填）", numeric = false)
        nameCard.addView(etName)
        page.addView(nameCard, topMargin(ctx, 20))

        // ---- 身体数据 ----
        val body = SlUi.card(ctx)
        body.addView(label(ctx, "性别"))
        sexRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        body.addView(sexRow, topMargin(ctx, 8))
        paintSex()

        body.addView(label(ctx, "年龄（岁）"), topMargin(ctx, 14))
        etAge = input(ctx, "20", "如 25", numeric = true)
        body.addView(etAge, topMargin(ctx, 8))

        body.addView(label(ctx, "身高（cm）"), topMargin(ctx, 14))
        etH = input(ctx, "175", "如 172", numeric = true)
        body.addView(etH, topMargin(ctx, 8))

        body.addView(label(ctx, "当前体重（kg）"), topMargin(ctx, 14))
        etW = input(ctx, "70", "如 68.5", numeric = true)
        body.addView(etW, topMargin(ctx, 8))

        body.addView(label(ctx, "目标体重（kg）"), topMargin(ctx, 14))
        etTarget = input(ctx, "65", "如 62", numeric = true)
        body.addView(etTarget, topMargin(ctx, 8))
        page.addView(body, topMargin(ctx, 12))

        // ---- 计划参数 ----
        val plan = SlUi.card(ctx)
        plan.addView(label(ctx, "每周减重目标"))
        weeklyRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        plan.addView(weeklyRow, topMargin(ctx, 8))
        paintWeekly()

        plan.addView(label(ctx, "日常活动水平"), topMargin(ctx, 14))
        actRow = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
        plan.addView(actRow, topMargin(ctx, 8))
        paintAct()
        page.addView(plan, topMargin(ctx, 12))

        // ---- 预览 ----
        val pv = SlUi.card(ctx)
        pv.addView(label(ctx, "每日建议"))
        tvPreview = SlUi.tv(ctx, "—", 30f, SlUi.col(ctx, R.color.text), bold = true, num = true)
        tvPreview!!.setPadding(0, dp(ctx, 6), 0, 0)
        pv.addView(tvPreview)
        previewBox = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        pv.addView(previewBox, topMargin(ctx, 10))
        page.addView(pv, topMargin(ctx, 12))

        root.addView(SlUi.actionBar(ctx, "开始") { save() })

        val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) { paint() }
        }
        etAge?.addTextChangedListener(watcher)
        etH?.addTextChangedListener(watcher)
        etW?.addTextChangedListener(watcher)
        etTarget?.addTextChangedListener(watcher)

        paint()
        return root
    }

    // ---------------- 取值 ----------------

    private fun numOr(et: EditText?, def: Double): Double =
        et?.text?.toString()?.trim()?.toDoubleOrNull() ?: def

    private fun age(): Int = numOr(etAge, 20.0).toInt().coerceIn(10, 100)
    private fun height(): Double = numOr(etH, 175.0).coerceIn(100.0, 250.0)
    private fun curW(): Double = numOr(etW, 70.0).coerceIn(30.0, 300.0)
    private fun targetW(): Double = numOr(etTarget, 65.0).coerceIn(30.0, 300.0)

    /** 目标不低于当前体重时不做缺口（按维持算）。 */
    private fun effWeekly(): Double = if (targetW() < curW()) weekly else 0.0

    private fun calcKcal(): Int {
        val bmr = SlCalc.bmr(sex, age(), height(), curW())
        val tdee = SlCalc.tdee(bmr, actFactors[act.coerceIn(0, 3)])
        return SlCalc.dailyKcal(tdee, effWeekly())
    }

    // ---------------- 绘制 ----------------

    private fun paint() {
        val ctx = context ?: return
        val kcal = calcKcal()
        val target = targetW()
        val m = SlCalc.macros(kcal, target)
        tvPreview?.text = "$kcal kcal"
        val box = previewBox ?: return
        box.removeAllViews()
        val p = m.protein.roundToInt()
        val f = m.fat.roundToInt()
        val c = max(0, ((kcal - p * 4 - f * 9) / 4.0).roundToInt())
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        listOf("蛋白 $p g" to "p", "碳水 $c g" to "c", "脂肪 $f g" to "f").forEach { (txt, _) ->
            val cell = SlUi.tv(ctx, txt, 14f, SlUi.col(ctx, R.color.text), bold = true, num = true)
            cell.gravity = Gravity.CENTER
            row.addView(cell, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        }
        box.addView(row)
        val note = if (effWeekly() == 0.0) {
            "目标体重不低于当前体重，按维持体重算。"
        } else {
            "目标 ${String.format(java.util.Locale.US, "%.2f", target)} kg，每周减 ${String.format(java.util.Locale.US, "%.2f", weekly)} kg，比维持少约 ${(weekly * 7700 / 7).toInt()} kcal/天。"
        }
        box.addView(SlUi.tv(ctx, note, 12f, SlUi.col(ctx, R.color.muted))
            .also { it.setPadding(0, dp(ctx, 8), 0, 0) })
    }

    /**
     * 等宽分段 chip 行：单行不换行、12.5sp、窄内边距，保证「久坐/轻度/中度/高强度」「0.25 kg」等在窄屏一行完整显示。
     * 不能用 SlUi.chip（左右各 14dp padding），4 个字在窄屏会换行、被行高裁掉。
     */
    private fun segRow(ctx: Context, row: LinearLayout, labels: List<String>, selected: Int, onPick: (Int) -> Unit) {
        row.removeAllViews()
        labels.forEachIndexed { i, label ->
            val on = i == selected
            val t = SlUi.tv(
                ctx, label, 12.5f,
                SlUi.col(ctx, if (on) R.color.primary_ink else R.color.text),
                bold = on,
            )
            t.gravity = Gravity.CENTER
            t.isSingleLine = true
            t.setPadding(dp(ctx, 2), 0, dp(ctx, 2), 0)
            t.minHeight = dp(ctx, 44)
            t.background = if (on) {
                SlUi.shape(ctx, SlUi.col(ctx, R.color.primary), 10f)
            } else {
                SlUi.shape(ctx, SlUi.col(ctx, R.color.surface2), 10f, SlUi.col(ctx, R.color.line))
            }
            t.setOnClickListener { onPick(i) }
            row.addView(t, LinearLayout.LayoutParams(0, dp(ctx, 44), 1f).also {
                if (i > 0) it.leftMargin = dp(ctx, 6)
            })
        }
    }

    private fun paintSex() {
        val ctx = context ?: return
        val row = sexRow ?: return
        segRow(ctx, row, listOf("男", "女"), if (sex == "m") 0 else 1) { idx ->
            sex = if (idx == 0) "m" else "f"
            paintSex()
            paint()
        }
    }

    private fun paintWeekly() {
        val ctx = context ?: return
        val row = weeklyRow ?: return
        segRow(ctx, row, weeklyOptions.map { String.format(java.util.Locale.US, "%.2f", it) + " kg" }, weeklyOptions.indexOf(weekly)) { idx ->
            weekly = weeklyOptions[idx]
            paintWeekly()
            paint()
        }
    }

    private fun paintAct() {
        val ctx = context ?: return
        val row = actRow ?: return
        segRow(ctx, row, actNames, act) { idx ->
            act = idx
            paintAct()
            paint()
        }
    }

    // ---------------- 保存 ----------------

    private fun save() {
        val ctx = context ?: return
        val a = etAge?.text?.toString()?.trim()?.toIntOrNull()
        val h = etH?.text?.toString()?.trim()?.toDoubleOrNull()
        val w = etW?.text?.toString()?.trim()?.toDoubleOrNull()
        val t = etTarget?.text?.toString()?.trim()?.toDoubleOrNull()
        if (a == null || a !in 10..100) { toast(ctx, "年龄需在 10–100 岁"); return }
        if (h == null || h !in 100.0..250.0) { toast(ctx, "身高需在 100–250 cm"); return }
        if (w == null || w !in 30.0..300.0) { toast(ctx, "当前体重需在 30–300 kg"); return }
        if (t == null || t !in 30.0..300.0) { toast(ctx, "目标体重需在 30–300 kg"); return }

        val kcal = calcKcal()
        val m = SlCalc.macros(kcal, t)
        val p = m.protein.roundToInt().toDouble()
        val f = m.fat.roundToInt().toDouble()
        val c = max(0.0, ((kcal - p * 4 - f * 9) / 4.0).roundToInt().toDouble())

        SlData.setProfile(
            name = etName?.text?.toString()?.trim() ?: "",
            sex = sex,
            age = a,
            h = h,
            w = w,
            act = actFactors[act],
            goalW = t,
            start = SlData.today(),
            done = true,
        )
        SlData.setGoal(
            kcal = kcal,
            p = p,
            c = c,
            f = f,
            weight = t,
            weekly = effWeekly(),
            start = w,
            act = act.toDouble(),
            bodySex = sex,
            bodyAge = a,
            bodyH = h,
        )
        SlData.addWeight(w)

        Nav.switchTab(Nav.Entry("home") { HomeFragment() })
    }

    // ---------------- 小件 ----------------

    private fun dp(ctx: Context, v: Int): Int = SlUi.dp(ctx, v)

    private fun topMargin(ctx: Context, v: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).also {
            it.topMargin = dp(ctx, v)
        }

    private fun label(ctx: Context, text: String): TextView =
        SlUi.tv(ctx, text, 13f, SlUi.col(ctx, R.color.muted))

    private fun input(ctx: Context, value: String, hint: String, numeric: Boolean): EditText {
        val et = EditText(ctx)
        et.setText(value)
        et.hint = hint
        et.textSize = 15f
        et.setTextColor(SlUi.col(ctx, R.color.text))
        et.setHintTextColor(SlUi.col(ctx, R.color.muted2))
        et.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.surface2), 10f, SlUi.col(ctx, R.color.line))
        et.setPadding(dp(ctx, 12), dp(ctx, 10), dp(ctx, 12), dp(ctx, 10))
        et.isSingleLine = true
        if (numeric) et.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        return et
    }

    private fun toast(ctx: Context, msg: String) {
        try {
            android.widget.Toast.makeText(ctx, msg, android.widget.Toast.LENGTH_SHORT).show()
        } catch (_: Throwable) {
        }
    }
}
