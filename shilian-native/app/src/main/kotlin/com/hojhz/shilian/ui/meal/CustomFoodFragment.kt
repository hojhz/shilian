package com.hojhz.shilian.ui.meal

import android.content.Context
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.data.SlFood
import com.hojhz.shilian.ui.common.SlToast
import com.hojhz.shilian.ui.common.SlUi
import com.hojhz.shilian.ui.common.SlUi.dp
import com.hojhz.shilian.ui.common.SlUi.lp
import com.hojhz.shilian.ui.common.SlUi.tv

/**
 * 自定义食物（tag: custom_food）
 * 名称、分类、每 100g 营养（热量/蛋白/碳水/脂肪/常用份量）、保存、我加的列表（编辑/删除）。
 * 编辑时把 id 记在 editingId；保存后回搜索页（若从搜索页来）或留在本页继续加。
 */
class CustomFoodFragment : Fragment() {

    private var dateKey: String = ""
    private var grp: String = "snack"
    private var editingId: String = ""
    private var cat: String = "菜品"

    private var nmInput: EditText? = null
    private var kcalInput: EditText? = null
    private var pInput: EditText? = null
    private var cInput: EditText? = null
    private var fInput: EditText? = null
    private var gInput: EditText? = null
    private var catRow: LinearLayout? = null
    private var saveBtn: TextView? = null
    private var listBox: LinearLayout? = null
    private var listCount: TextView? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val a = arguments
        dateKey = a?.getString("date")?.takeIf { it.isNotEmpty() } ?: SlData.today()
        grp = a?.getString("grp")?.takeIf { it.isNotEmpty() } ?: SlData.guessGrp()
        editingId = a?.getString("edit") ?: ""
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return build(requireContext())
    }

    private fun build(ctx: Context): View {
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(SlUi.col(ctx, R.color.bg))
        root.addView(SlUi.topBar(ctx, if (editingId.isEmpty()) "自定义食物" else "编辑食物"))

        val scroll = ScrollView(ctx)
        scroll.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        scroll.isFillViewport = true
        val page = LinearLayout(ctx)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(ctx, 16), dp(ctx, 0), dp(ctx, 16), dp(ctx, 28))
        scroll.addView(page, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll)

        // ---- 名称 / 分类 ----
        val basic = SlUi.rowsBox(ctx)
        nmInput = addInputRow(ctx, basic, "名称", "自己看得懂就行", "如 老妈牌红烧肉", InputType.TYPE_CLASS_TEXT)
        val catField = LinearLayout(ctx)
        catField.orientation = LinearLayout.VERTICAL
        catField.setPadding(dp(ctx, 16), dp(ctx, 12), dp(ctx, 16), dp(ctx, 12))
        val catTop = LinearLayout(ctx)
        catTop.orientation = LinearLayout.VERTICAL
        catTop.addView(tv(ctx, "分类", 15f, SlUi.col(ctx, R.color.text)))
        catTop.addView(tv(ctx, "方便在搜索里筛", 11f, SlUi.col(ctx, R.color.muted)).also {
            it.setPadding(0, dp(ctx, 2), 0, 0)
        })
        catField.addView(catTop)
        val chips = LinearLayout(ctx)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.setPadding(0, dp(ctx, 8), 0, 0)
        catRow = chips
        // 8 个分类一行放不下（窄屏后半截点不到）：放进横向滚动容器
        val catScroll = android.widget.HorizontalScrollView(ctx)
        catScroll.isHorizontalScrollBarEnabled = false
        catScroll.addView(chips)
        catField.addView(catScroll)
        basic.addView(catField)
        page.addView(basic, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 4) })

        // ---- 每 100g 营养 ----
        val blockHead = LinearLayout(ctx)
        blockHead.orientation = LinearLayout.HORIZONTAL
        blockHead.gravity = Gravity.BOTTOM
        blockHead.addView(tv(ctx, "每 100g 营养", 13f, SlUi.col(ctx, R.color.text), bold = true), lp(0, WRAP_CONTENT, 1f))
        blockHead.addView(tv(ctx, "看包装或 App 营养表填", 11f, SlUi.col(ctx, R.color.muted)))
        page.addView(blockHead, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also {
            it.topMargin = dp(ctx, 22); it.bottomMargin = dp(ctx, 8)
        })
        val nut = SlUi.rowsBox(ctx)
        kcalInput = addInputRow(ctx, nut, "热量", "kcal", "0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        pInput = addInputRow(ctx, nut, "蛋白质", "g", "0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        cInput = addInputRow(ctx, nut, "碳水", "g", "0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        fInput = addInputRow(ctx, nut, "脂肪", "g", "0", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        gInput = addInputRow(ctx, nut, "常用份量", "g", "100", InputType.TYPE_CLASS_NUMBER)
        page.addView(nut)

        // ---- 我加的 ----
        val listSec = LinearLayout(ctx)
        listSec.orientation = LinearLayout.VERTICAL
        listSec.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 22) }
        val lh = LinearLayout(ctx)
        lh.orientation = LinearLayout.HORIZONTAL
        lh.gravity = Gravity.BOTTOM
        lh.addView(tv(ctx, "我加的", 13f, SlUi.col(ctx, R.color.text), bold = true), lp(0, WRAP_CONTENT, 1f))
        listCount = tv(ctx, "", 11f, SlUi.col(ctx, R.color.muted))
        lh.addView(listCount)
        listSec.addView(lh, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 8) })
        val lb = SlUi.rowsBox(ctx)
        listBox = lb
        listSec.addView(lb)
        page.addView(listSec)

        // 底部保存
        val bar = LinearLayout(ctx)
        bar.orientation = LinearLayout.VERTICAL
        bar.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_actionbar)
        bar.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 16), dp(ctx, 12))
        bar.addView(SlUi.divider(ctx), LinearLayout.LayoutParams(MATCH_PARENT, 1))
        val save = tv(ctx, "保存食物", 15f, SlUi.col(ctx, R.color.primary_ink), bold = true)
        save.gravity = Gravity.CENTER
        save.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.primary), 10f)
        save.setOnClickListener { save() }
        saveBtn = save
        bar.addView(save, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 48)).also { it.topMargin = dp(ctx, 10) })
        root.addView(bar)

        paintCats(ctx)
        loadForm()
        paintList()
        return root
    }

    private fun addInputRow(ctx: Context, parent: LinearLayout, label: String, sub: String, hint: String, inputType: Int): EditText {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(ctx, 62)
        row.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
        val left = LinearLayout(ctx)
        left.orientation = LinearLayout.VERTICAL
        left.addView(tv(ctx, label, 15f, SlUi.col(ctx, R.color.text)))
        left.addView(tv(ctx, sub, 11f, SlUi.col(ctx, R.color.muted)).also { it.setPadding(0, dp(ctx, 2), 0, 0) })
        row.addView(left, lp(0, WRAP_CONTENT, 1f))
        val input = EditText(ctx)
        input.hint = hint
        input.inputType = inputType
        input.textSize = 15f
        input.setTextColor(SlUi.col(ctx, R.color.text))
        input.setHintTextColor(SlUi.col(ctx, R.color.muted))
        input.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.surface2), 8f)
        input.gravity = Gravity.END or Gravity.CENTER_VERTICAL
        input.setPadding(dp(ctx, 12), 0, dp(ctx, 12), 0)
        input.isSingleLine = true
        input.minHeight = dp(ctx, 44)
        row.addView(input, LinearLayout.LayoutParams(dp(ctx, 116), dp(ctx, 44)))
        parent.addView(row)
        return input
    }

    private fun paintCats(ctx: Context) {
        val row = catRow ?: return
        row.removeAllViews()
        SlFood.EDIT_CATS.forEachIndexed { i, c ->
            val chip = SlUi.chip(ctx, c, c == cat) {
                cat = c
                paintCats(ctx)
            }
            row.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, dp(ctx, 36)).also {
                if (i > 0) it.leftMargin = dp(ctx, 6)
            })
        }
    }

    private fun loadForm() {
        val f = if (editingId.isNotEmpty()) SlData.customFood(editingId) else null
        nmInput?.setText(f?.nm ?: "")
        kcalInput?.setText(f?.let { fmt(it.kcal) } ?: "")
        pInput?.setText(f?.let { fmt(it.p) } ?: "")
        cInput?.setText(f?.let { fmt(it.c) } ?: "")
        fInput?.setText(f?.let { fmt(it.f) } ?: "")
        gInput?.setText((f?.g ?: 100).toString())
        cat = f?.cat ?: "菜品"
        context?.let { paintCats(it) }
        saveBtn?.text = if (f != null) "保存修改" else "保存食物"
    }

    private fun fmt(v: Double): String = if (v == v.toLong().toDouble()) v.toLong().toString() else v.toString()

    private fun paintList() {
        val ctx = context ?: return
        val box = listBox ?: return
        val list = SlData.customFoods()
        box.removeAllViews()
        listCount?.text = "${list.size} 个"
        if (list.isEmpty()) {
            box.addView(tv(ctx, "还没有自定义食物", 13f, SlUi.col(ctx, R.color.muted)).also {
                it.setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
            })
            return
        }
        list.forEachIndexed { i, f ->
            if (i > 0) box.addView(SlUi.divider(ctx))
            val row = LinearLayout(ctx)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.minimumHeight = dp(ctx, 60)
            row.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
            val mid = LinearLayout(ctx)
            mid.orientation = LinearLayout.VERTICAL
            mid.addView(tv(ctx, f.nm, 15f, SlUi.col(ctx, R.color.text)).also { SlUi.ellipsize(it) })
            mid.addView(tv(ctx, "${f.cat} · 每 100g ${SlData.r0(f.kcal)} kcal", 11f, SlUi.col(ctx, R.color.muted)).also {
                it.setPadding(0, dp(ctx, 2), 0, 0)
                SlUi.ellipsize(it)
            })
            row.addView(mid, lp(0, WRAP_CONTENT, 1f))
            val edit = tv(ctx, "编辑", 13f, SlUi.col(ctx, R.color.accent))
            edit.setPadding(dp(ctx, 10), dp(ctx, 10), dp(ctx, 10), dp(ctx, 10))
            edit.setOnClickListener {
                editingId = f.id
                loadForm()
            }
            row.addView(edit)
            val del = SlUi.iconText(ctx, "✕", 13f, SlUi.col(ctx, R.color.muted))
            del.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_circle_soft)
            del.gravity = Gravity.CENTER
            del.setOnClickListener { askDelete(f) }
            row.addView(del, LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32)).also { it.leftMargin = dp(ctx, 2) })
            box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    private fun askDelete(f: SlFood.Food) {
        val ctx = context ?: return
        androidx.appcompat.app.AlertDialog.Builder(ctx)
            .setTitle("删掉「${f.nm}」？")
            .setMessage("已记的餐不受影响。")
            .setNegativeButton("取消", null)
            .setPositiveButton("删除") { _, _ ->
                SlData.removeFood(f.id)
                if (editingId == f.id) {
                    editingId = ""
                    loadForm()
                }
                paintList()
                SlToast.show(ctx, "已删除")
            }
            .show()
    }

    private fun save() {
        val ctx = context ?: return
        val nm = nmInput?.text?.toString()?.trim() ?: ""
        if (nm.isEmpty()) {
            SlToast.show(ctx, "先填个名字")
            nmInput?.requestFocus()
            return
        }
        val kcalTxt = kcalInput?.text?.toString()?.trim() ?: ""
        val kcal = kcalTxt.toDoubleOrNull()
        if (kcal == null || kcal < 0) {
            SlToast.show(ctx, "热量填数字")
            kcalInput?.requestFocus()
            return
        }
        try {
            SlData.saveFood(
                id = editingId.takeIf { it.isNotEmpty() },
                nm = nm, cat = cat, kcal = kcal,
                p = pInput?.text?.toString()?.toDoubleOrNull() ?: 0.0,
                c = cInput?.text?.toString()?.toDoubleOrNull() ?: 0.0,
                f = fInput?.text?.toString()?.toDoubleOrNull() ?: 0.0,
                g = gInput?.text?.toString()?.toIntOrNull() ?: 100,
            )
        } catch (e: Exception) {
            SlToast.show(ctx, e.message ?: "保存失败")
            return
        }
        SlToast.show(ctx, if (editingId.isNotEmpty()) "改好了" else "已加入，搜索里能找到了")
        editingId = ""
        loadForm()
        paintList()
    }

    companion object {
        fun newInstance(date: String = "", grp: String = "", edit: String = ""): CustomFoodFragment {
            val f = CustomFoodFragment()
            f.arguments = Bundle().apply {
                putString("date", date)
                putString("grp", grp)
                putString("edit", edit)
            }
            return f
        }
    }
}
