package com.hojhz.shilian.ui.data

import android.app.AlertDialog
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.SwitchCompat
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import java.io.File
import kotlin.math.roundToInt

/**
 * 数据 / 我的 模块的代码构建控件工厂（分段、chip、开关、列表行、底部弹层）。
 * 图表与页面骨架仍走 XML + viewBinding，列表行和弹层在这里拼，省掉大量 item layout。
 */
object DmUi {

    fun dp(ctx: Context, v: Float): Int =
        (v * ctx.resources.displayMetrics.density + 0.5f).toInt()

    fun col(ctx: Context, id: Int): Int = ContextCompat.getColor(ctx, id)

    fun tv(
        ctx: Context,
        text: CharSequence = "",
        sizeSp: Float = 15f,
        color: Int = col(ctx, R.color.text),
        bold: Boolean = false,
    ): TextView {
        val t = TextView(ctx)
        t.text = text
        t.textSize = sizeSp
        t.setTextColor(color)
        t.includeFontPadding = false
        t.fontFeatureSettings = "tnum"
        if (bold) t.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        return t
    }

    fun lp(w: Int, h: Int, weight: Float = 0f): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(w, h, weight)

    fun lpMatch(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    fun lpWrap(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    // ===================== 分段 / chip / 开关 =====================

    /** 等宽分段控件（体重/围度/热量/训练、制式、周起始…）。 */
    class SegControl(
        context: Context,
        options: List<String>,
        initial: Int,
        private val onChange: (Int) -> Unit,
    ) : LinearLayout(context) {

        private val items = ArrayList<TextView>()
        var selected: Int = initial

        init {
            orientation = HORIZONTAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_dm_seg_track)
            setPadding(DmUi.dp(context, 2f), DmUi.dp(context, 2f), DmUi.dp(context, 2f), DmUi.dp(context, 2f))
            options.forEachIndexed { i, s ->
                val t = DmUi.tv(context, s, 13f, DmUi.col(context, R.color.muted))
                t.gravity = Gravity.CENTER
                t.isSingleLine = true
                t.minHeight = DmUi.dp(context, 40f)
                t.setOnClickListener { setSelected(i, true) }
                addView(t, LayoutParams(0, DmUi.dp(context, 40f), 1f))
                items.add(t)
            }
            setSelected(initial.coerceIn(0, (options.size - 1).coerceAtLeast(0)), false)
        }

        fun setSelected(index: Int, notify: Boolean) {
            if (index !in items.indices) return
            selected = index
            items.forEachIndexed { i, t ->
                if (i == index) {
                    t.background = ContextCompat.getDrawable(context, R.drawable.bg_dm_seg_on)
                    t.setTextColor(DmUi.col(context, R.color.text))
                    t.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                } else {
                    t.background = null
                    t.setTextColor(DmUi.col(context, R.color.muted))
                    t.typeface = Typeface.DEFAULT
                }
            }
            if (notify) onChange(index)
        }
    }

    /** 药丸 chip 单选（活动水平）。 */
    class ChipControl(
        context: Context,
        options: List<String>,
        initial: Int,
        private val onChange: (Int) -> Unit,
    ) : LinearLayout(context) {

        private val items = ArrayList<TextView>()
        var selected: Int = initial

        init {
            orientation = HORIZONTAL
            options.forEachIndexed { i, s ->
                val t = DmUi.tv(context, s, 13f, DmUi.col(context, R.color.text))
                t.gravity = Gravity.CENTER
                t.isSingleLine = true
                t.minHeight = DmUi.dp(context, 40f)
                t.setOnClickListener { setSelected(i, true) }
                val p = LayoutParams(0, DmUi.dp(context, 40f), 1f)
                p.marginStart = DmUi.dp(context, 3f)
                p.marginEnd = DmUi.dp(context, 3f)
                addView(t, p)
                items.add(t)
            }
            setSelected(initial.coerceIn(0, (options.size - 1).coerceAtLeast(0)), false)
        }

        fun setSelected(index: Int, notify: Boolean) {
            if (index !in items.indices) return
            selected = index
            items.forEachIndexed { i, t ->
                if (i == index) {
                    t.background = ContextCompat.getDrawable(context, R.drawable.bg_chip_on)
                    t.setTextColor(DmUi.col(context, R.color.primary_ink))
                } else {
                    t.background = ContextCompat.getDrawable(context, R.drawable.bg_chip)
                    t.setTextColor(DmUi.col(context, R.color.text))
                }
            }
            if (notify) onChange(index)
        }
    }

    fun switchView(ctx: Context): SwitchCompat {
        val sw = SwitchCompat(ctx)
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        sw.trackTintList = ColorStateList(
            states,
            intArrayOf(col(ctx, R.color.accent), col(ctx, R.color.line_strong))
        )
        sw.thumbTintList = ColorStateList(states, intArrayOf(Color.WHITE, Color.WHITE))
        return sw
    }

    // ===================== 列表行 =====================

    class RowSpec(
        val title: String,
        val sub: String = "",
        val time: String = "",
        val value: String = "",
        val unit: String = "",
        val valueColor: Int? = null,
        val valueSmall: Boolean = false,
        val chevron: Boolean = false,
        val boldTitle: Boolean = false,
        val valueBold: Boolean = true,
    )

    class RowRefs(
        val row: LinearLayout,
        val sub: TextView?,
        val value: TextView?,
        val unit: TextView?,
    )

    /** 往 rows 容器里追加一行（自动加分隔线）；返回可更新的子控件引用。 */
    fun addRow(container: LinearLayout, spec: RowSpec, onClick: (() -> Unit)? = null): RowRefs {
        val ctx = container.context
        if (container.childCount > 0) {
            val d = View(ctx)
            d.setBackgroundColor(col(ctx, R.color.line))
            val dlp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(ctx, 1f).coerceAtLeast(1)
            )
            dlp.marginStart = dp(ctx, 16f)
            container.addView(d, dlp)
        }

        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(ctx, 56f)
        row.setPadding(dp(ctx, 16f), dp(ctx, 10f), dp(ctx, 16f), dp(ctx, 10f))
        if (onClick != null) {
            row.background = ContextCompat.getDrawable(ctx, R.drawable.bg_ripple)
            row.isClickable = true
            row.isFocusable = true
            row.setOnClickListener { onClick() }
        }

        if (spec.time.isNotEmpty()) {
            val t = tv(ctx, spec.time, 12f, col(ctx, R.color.muted))
            row.addView(t, LinearLayout.LayoutParams(dp(ctx, 44f), ViewGroup.LayoutParams.WRAP_CONTENT))
        }

        val grow = LinearLayout(ctx)
        grow.orientation = LinearLayout.VERTICAL
        grow.addView(tv(ctx, spec.title, 15f, col(ctx, R.color.text), bold = spec.boldTitle))
        var subTv: TextView? = null
        if (spec.sub.isNotEmpty()) {
            val s = tv(ctx, spec.sub, 12f, col(ctx, R.color.muted))
            s.setPadding(0, dp(ctx, 2f), 0, 0)
            grow.addView(s)
            subTv = s
        }
        row.addView(grow, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        var valueTv: TextView? = null
        var unitTv: TextView? = null
        if (spec.value.isNotEmpty()) {
            val vbox = LinearLayout(ctx)
            vbox.orientation = LinearLayout.HORIZONTAL
            vbox.gravity = Gravity.BOTTOM or Gravity.END
            val vt = tv(
                ctx, spec.value,
                if (spec.valueSmall) 13f else 15f,
                spec.valueColor ?: col(ctx, R.color.text),
                bold = spec.valueBold,
            )
            vbox.addView(vt)
            valueTv = vt
            if (spec.unit.isNotEmpty()) {
                val ut = tv(ctx, spec.unit, 11f, col(ctx, R.color.muted))
                val ulp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                ulp.marginStart = dp(ctx, 2f)
                ulp.bottomMargin = dp(ctx, 2f)
                vbox.addView(ut, ulp)
                unitTv = ut
            }
            row.addView(vbox)
        }

        if (spec.chevron) {
            val chev = tv(ctx, "›", 20f, col(ctx, R.color.line_strong))
            val clp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            clp.marginStart = dp(ctx, 4f)
            row.addView(chev, clp)
        }

        container.addView(row, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))
        return RowRefs(row, subTv, valueTv, unitTv)
    }

    // ===================== 底部弹层 =====================

    fun sheetRoot(ctx: Context): LinearLayout {
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.background = ContextCompat.getDrawable(ctx, R.drawable.bg_dm_sheet_top)
        root.setPadding(dp(ctx, 20f), dp(ctx, 20f), dp(ctx, 20f), dp(ctx, 22f))
        return root
    }

    fun bottomSheet(ctx: Context, content: View): Dialog {
        val d = Dialog(ctx, R.style.Sl_Dm_Sheet)
        d.setContentView(content)
        d.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        d.show()
        d.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        d.window?.setGravity(Gravity.BOTTOM)
        d.setCanceledOnTouchOutside(true)
        return d
    }

    private fun sheetButtons(ctx: Context, onCancel: () -> Unit, onSave: () -> Unit): LinearLayout {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL

        val cancel = tv(ctx, "取消", 15f, col(ctx, R.color.text))
        cancel.gravity = Gravity.CENTER
        cancel.background = ContextCompat.getDrawable(ctx, R.drawable.bg_dm_ghost_pill)
        cancel.setOnClickListener { onCancel() }
        val clp = LinearLayout.LayoutParams(0, dp(ctx, 46f), 1f)
        row.addView(cancel, clp)

        val save = tv(ctx, "保存", 15f, col(ctx, R.color.primary_ink), bold = true)
        save.gravity = Gravity.CENTER
        save.background = ContextCompat.getDrawable(ctx, R.drawable.bg_dm_primary_pill)
        save.setOnClickListener { onSave() }
        val slp = LinearLayout.LayoutParams(0, dp(ctx, 46f), 1.4f)
        slp.marginStart = dp(ctx, 10f)
        row.addView(save, slp)
        return row
    }

    private fun pillField(
        ctx: Context,
        hint: String,
        unit: String,
        initial: String,
    ): Pair<LinearLayout, EditText> {
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.HORIZONTAL
        box.gravity = Gravity.CENTER_VERTICAL
        box.background = ContextCompat.getDrawable(ctx, R.drawable.bg_dm_pill)
        box.setPadding(dp(ctx, 16f), dp(ctx, 4f), dp(ctx, 20f), dp(ctx, 4f))
        box.minimumHeight = dp(ctx, 60f)

        val et = EditText(ctx)
        et.background = null
        et.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        et.textSize = 26f
        et.typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        et.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        et.setTextColor(col(ctx, R.color.text))
        et.setHintTextColor(col(ctx, R.color.muted2))
        et.hint = hint
        et.setPadding(0, 0, 0, 0)
        et.includeFontPadding = false
        et.isSingleLine = true
        et.maxLines = 1
        et.fontFeatureSettings = "tnum"
        et.setText(initial)
        et.setSelection(et.text.length)
        box.addView(et, LinearLayout.LayoutParams(0, dp(ctx, 52f), 1f))

        val u = tv(ctx, unit, 13f, col(ctx, R.color.muted))
        val ulp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        ulp.marginStart = dp(ctx, 8f)
        box.addView(u, ulp)
        return box to et
    }

    /** 体重录入底部弹层：按偏好单位输入，落库统一 kg，校验 20–300 kg。 */
    fun showWeightSheet(ctx: Context, onSaved: () -> Unit) {
        val p = DmData.pref()
        val unit = DmData.wu(p)
        val last = DmData.lastWeight()

        val root = sheetRoot(ctx)
        root.addView(tv(ctx, "记录体重", 17f, col(ctx, R.color.text), bold = true))
        val sub = tv(ctx, "早上空腹称最准，同一天再记会覆盖", 13f, col(ctx, R.color.muted))
        sub.setPadding(0, dp(ctx, 4f), 0, 0)
        root.addView(sub)

        val placeholder = when (unit) {
            "lb" -> "168"
            "斤" -> "150"
            else -> "76.4"
        }
        val initial = if (last != null) DmData.w(last.kg, p) else ""
        val (box, et) = pillField(ctx, placeholder, unit, initial)
        val blp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        blp.topMargin = dp(ctx, 16f)
        root.addView(box, blp)

        lateinit var dlg: Dialog
        fun save() {
            val v = et.text.toString().trim().toDoubleOrNull()
            val kg = if (v == null) null else DmData.toKg(v, p)
            if (kg == null || kg < 20.0 || kg > 300.0) {
                et.setTextColor(col(ctx, R.color.danger))
                et.setText("")
                et.hint = when (unit) {
                    "lb" -> "44–661"
                    "斤" -> "40–600"
                    else -> "20–300"
                }
                return
            }
            DmData.addWeight((kg * 10).roundToInt() / 10.0)
            dlg.dismiss()
            onSaved()
        }

        val buttons = sheetButtons(ctx, { dlg.dismiss() }, { save() })
        val blp2 = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        blp2.topMargin = dp(ctx, 18f)
        root.addView(buttons, blp2)
        dlg = bottomSheet(ctx, root)
    }

    /** 围度录入底部弹层：四部位切换 + 同部位同日覆盖，落库统一 cm。 */
    fun showGirthSheet(ctx: Context, partId: String, onSaved: () -> Unit) {
        val p = DmData.pref()
        val parts = com.hojhz.shilian.data.SlData.GIRTH_PARTS
        var cur = DmData.girthPart(partId) ?: parts[0]

        val root = sheetRoot(ctx)
        val title = tv(ctx, "", 17f, col(ctx, R.color.text), bold = true)
        root.addView(title)
        val sub = tv(ctx, "", 13f, col(ctx, R.color.muted))
        sub.setPadding(0, dp(ctx, 4f), 0, 0)
        root.addView(sub)

        val chips = LinearLayout(ctx)
        chips.orientation = LinearLayout.HORIZONTAL
        val chipViews = ArrayList<TextView>()
        parts.forEach { part ->
            val c = tv(ctx, part.nm, 13f, col(ctx, R.color.text))
            c.gravity = Gravity.CENTER
            c.minHeight = dp(ctx, 40f)
            c.setPadding(dp(ctx, 14f), 0, dp(ctx, 14f), 0)
            val clp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                dp(ctx, 40f)
            )
            clp.marginEnd = dp(ctx, 8f)
            chips.addView(c, clp)
            chipViews.add(c)
        }
        val chipsLp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        chipsLp.topMargin = dp(ctx, 14f)
        root.addView(chips, chipsLp)

        val (box, et) = pillField(ctx, "", DmData.gu(p), "")
        val blp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        blp.topMargin = dp(ctx, 14f)
        root.addView(box, blp)

        fun hintOf(part: com.hojhz.shilian.data.SlData.GirthPart): String {
            val cm = when (part.id) {
                "waist" -> 82.0
                "chest" -> 98.0
                "hip" -> 96.0
                else -> 32.0
            }
            return if (DmData.gu(p) == "in") DmData.fmt1(cm / 2.54) else DmData.fmt1(cm)
        }

        fun bind() {
            title.text = "记录" + cur.nm
            sub.text = cur.hint + "，同一天再记会覆盖"
            val last = DmData.girths(cur.id).lastOrNull()
            et.setTextColor(col(ctx, R.color.text))
            et.hint = hintOf(cur)
            et.setText(if (last != null) DmData.g(last.cm, p) else "")
            et.setSelection(et.text.length)
            parts.forEachIndexed { i, part ->
                val c = chipViews[i]
                if (part.id == cur.id) {
                    c.background = ContextCompat.getDrawable(ctx, R.drawable.bg_chip_on)
                    c.setTextColor(col(ctx, R.color.primary_ink))
                } else {
                    c.background = ContextCompat.getDrawable(ctx, R.drawable.bg_chip)
                    c.setTextColor(col(ctx, R.color.text))
                }
            }
        }

        chipViews.forEachIndexed { i, c ->
            c.setOnClickListener {
                cur = parts[i]
                bind()
            }
        }

        lateinit var dlg: Dialog
        fun save() {
            val v = et.text.toString().trim().toDoubleOrNull()
            val cm = if (v == null) null else DmData.toCm(v, p)
            if (cm == null || cm < 10.0 || cm > 250.0) {
                et.setTextColor(col(ctx, R.color.danger))
                et.setText("")
                et.hint = if (DmData.gu(p) == "in") "4–98" else "10–250"
                return
            }
            DmData.addGirth(cur.id, (cm * 10).roundToInt() / 10.0)
            dlg.dismiss()
            onSaved()
        }

        val buttons = sheetButtons(ctx, { dlg.dismiss() }, { save() })
        val blp2 = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        blp2.topMargin = dp(ctx, 18f)
        root.addView(buttons, blp2)

        bind()
        dlg = bottomSheet(ctx, root)
    }

    // ===================== 通用交互 =====================

    fun toast(ctx: Context, msg: String) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
    }

    fun confirm(ctx: Context, title: String, message: String, positive: String, onOk: () -> Unit) {
        AlertDialog.Builder(ctx)
            .setTitle(title)
            .setMessage(message)
            .setPositiveButton(positive) { _, _ -> onOk() }
            .setNegativeButton("取消", null)
            .show()
    }

    /** 打开外部模块页面（饮食/训练），找不到就提示，不阻塞编译。 */
    fun openExternal(tag: String, vararg classNames: String): Boolean {
        for (cn in classNames) {
            try {
                val cls = Class.forName(cn)
                val frag = cls.getDeclaredConstructor().newInstance() as? Fragment ?: continue
                Nav.go(Nav.Entry(tag) { frag })
                return true
            } catch (_: Throwable) {
            }
        }
        return false
    }

    /** 打开训练会话页（TrainSessionFragment.newInstance(dayId, date)）。 */
    fun openTrainSession(dayId: String, date: String): Boolean {
        try {
            // 直接调用，别用反射：newInstance 在 companion 内且非 @JvmStatic，
            // getMethod("newInstance", …) 会抛 NoSuchMethodException，结果永远跳不到会话页
            val frag = com.hojhz.shilian.ui.train.TrainSessionFragment.newInstance(dayId, date)
            Nav.go(Nav.Entry("train_session") { frag })
            return true
        } catch (_: Throwable) {
            return false
        }
    }

    fun shareFile(ctx: Context, file: File, mime: String, title: String): Boolean {
        return try {
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", file)
            val i = Intent(Intent.ACTION_SEND).apply {
                type = mime
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            ctx.startActivity(Intent.createChooser(i, title))
            true
        } catch (_: Throwable) {
            false
        }
    }
}
