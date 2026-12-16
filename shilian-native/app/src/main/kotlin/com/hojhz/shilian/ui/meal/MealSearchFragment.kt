package com.hojhz.shilian.ui.meal

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.Window
import android.view.WindowManager
import android.widget.EditText
import android.widget.HorizontalScrollView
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
 * 搜索食物（tag: meal_search）
 * args: date, grp, cat（可选初始分类，如「常吃」）
 *
 * 搜索框（本地 5050 条，支持拼音/别名）→ 分类 chip → 最近记录（点一下直接加）
 * → 结果列表（点一条弹份量底部弹层）→「自己加一个食物」入口。
 */
class MealSearchFragment : Fragment() {

    private var dateKey: String = ""
    private var grp: String = "snack"
    private var curCat: String = "常吃"
    private var query: String = ""
    private var shown: Int = 40          // 结果分页：当前已显示条数

    private var resultsBox: LinearLayout? = null
    private var resultTitle: TextView? = null
    private var resultCount: TextView? = null
    private var recentBox: LinearLayout? = null
    private var chipsRow: LinearLayout? = null
    private var searchInput: EditText? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val a = arguments
        dateKey = a?.getString("date")?.takeIf { it.isNotEmpty() } ?: SlData.today()
        grp = a?.getString("grp")?.takeIf { it.isNotEmpty() } ?: SlData.guessGrp()
        curCat = a?.getString("cat")?.takeIf { it.isNotEmpty() && it != "常吃" } ?: "全部"
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return build(requireContext())
    }

    override fun onResume() {
        super.onResume()
        val ctx = context ?: return
        // 从「自己加一个食物」返回后，最近记录 / 结果（自定义食物）要能刷新
        paintRecent(ctx)
        paintResults()
    }

    private fun build(ctx: Context): View {
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(SlUi.col(ctx, R.color.bg))
        root.addView(SlUi.topBar(ctx, "搜索食物"))

        val scroll = ScrollView(ctx)
        scroll.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        scroll.isFillViewport = true
        val page = LinearLayout(ctx)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(ctx, 16), dp(ctx, 0), dp(ctx, 16), dp(ctx, 32))
        scroll.addView(page, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll)

        // 搜索框
        val field = LinearLayout(ctx)
        field.orientation = LinearLayout.HORIZONTAL
        field.gravity = Gravity.CENTER_VERTICAL
        field.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.surface), 10f, SlUi.col(ctx, R.color.line_subtle))
        field.setPadding(dp(ctx, 12), 0, dp(ctx, 12), 0)
        field.addView(SlUi.iconText(ctx, "⌕", 18f, SlUi.col(ctx, R.color.muted)))
        val input = EditText(ctx)
        input.hint = "搜食物，如 鸡胸肉"
        input.textSize = 15f
        input.setTextColor(SlUi.col(ctx, R.color.text))
        input.setHintTextColor(SlUi.col(ctx, R.color.muted))
        input.background = null
        input.isSingleLine = true
        input.imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH
        input.inputType = InputType.TYPE_CLASS_TEXT
        input.setPadding(dp(ctx, 10), 0, dp(ctx, 6), 0)
        input.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                query = s?.toString() ?: ""
                shown = 40
                paintResults()
            }
        })
        searchInput = input
        field.addView(input, LinearLayout.LayoutParams(0, dp(ctx, 44), 1f))
        page.addView(field, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 44)).also { it.topMargin = dp(ctx, 4) })

        // 自己加一个
        val custom = LinearLayout(ctx)
        custom.orientation = LinearLayout.HORIZONTAL
        custom.gravity = Gravity.CENTER_VERTICAL
        custom.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.surface2), 10f)
        custom.setPadding(dp(ctx, 14), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
        custom.addView(SlUi.iconText(ctx, "+", 16f, SlUi.col(ctx, R.color.muted)))
        custom.addView(tv(ctx, "没找到？自己加一个食物", 13f, SlUi.col(ctx, R.color.text)).also {
            it.setPadding(dp(ctx, 8), 0, 0, 0)
        }, lp(0, WRAP_CONTENT, 1f))
        custom.addView(SlUi.iconText(ctx, "›", 18f, SlUi.col(ctx, R.color.muted)))
        custom.setOnClickListener {
            Nav.go(Nav.Entry("custom_food") { CustomFoodFragment.newInstance(dateKey, grp) })
        }
        page.addView(custom, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 10) })

        // 分类 chips
        val hs = HorizontalScrollView(ctx)
        hs.isHorizontalScrollBarEnabled = false
        hs.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 14) }
        val chips = LinearLayout(ctx)
        chips.orientation = LinearLayout.HORIZONTAL
        chipsRow = chips
        hs.addView(chips, android.widget.FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        page.addView(hs)
        paintChips(ctx)

        // 最近记录
        val recSec = LinearLayout(ctx)
        recSec.orientation = LinearLayout.VERTICAL
        recSec.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 22) }
        val recHead = LinearLayout(ctx)
        recHead.orientation = LinearLayout.HORIZONTAL
        recHead.gravity = Gravity.CENTER_VERTICAL
        recHead.addView(tv(ctx, "最近记录", 13f, SlUi.col(ctx, R.color.muted), bold = true), lp(0, WRAP_CONTENT, 1f))
        recHead.addView(tv(ctx, "点一下直接添加", 11f, SlUi.col(ctx, R.color.muted)))
        recSec.addView(recHead, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 8) })
        val recBox = SlUi.rowsBox(ctx)
        recentBox = recBox
        recSec.addView(recBox)
        page.addView(recSec)

        // 结果区
        val resSec = LinearLayout(ctx)
        resSec.orientation = LinearLayout.VERTICAL
        resSec.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.topMargin = dp(ctx, 22) }
        val resHead = LinearLayout(ctx)
        resHead.orientation = LinearLayout.HORIZONTAL
        resHead.gravity = Gravity.CENTER_VERTICAL
        resultTitle = tv(ctx, "常吃与推荐", 13f, SlUi.col(ctx, R.color.muted), bold = true)
        resHead.addView(resultTitle, lp(0, WRAP_CONTENT, 1f))
        resultCount = tv(ctx, "", 11f, SlUi.col(ctx, R.color.muted))
        resHead.addView(resultCount)
        resSec.addView(resHead, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 8) })
        val resBox = SlUi.rowsBox(ctx)
        resultsBox = resBox
        resSec.addView(resBox)
        page.addView(resSec)

        paintRecent(ctx)
        paintResults()
        return root
    }

    private fun paintChips(ctx: Context) {
        val row = chipsRow ?: return
        row.removeAllViews()
        // 「全部」= 不筛分类（5050 条本地库全部可浏览），其余为分类
        val cats = listOf("全部") + SlFood.CATS.drop(1)
        cats.forEachIndexed { i, c ->
            val chip = SlUi.chip(ctx, c, c == curCat) {
                curCat = c
                shown = 40
                paintChips(ctx)
                paintResults()
            }
            row.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, dp(ctx, 40)).also {
                if (i > 0) it.leftMargin = dp(ctx, 8)
            })
        }
    }

    private fun paintRecent(ctx: Context) {
        val box = recentBox ?: return
        box.removeAllViews()
        val rec = SlData.recent(4)
        if (rec.isEmpty()) {
            box.addView(tv(ctx, "还没有记录，搜一个食物开始", 13f, SlUi.col(ctx, R.color.muted)).also {
                it.setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
            })
            return
        }
        val today = SlData.today()
        rec.forEachIndexed { i, r ->
            if (i > 0) box.addView(SlUi.divider(ctx))
            val row = LinearLayout(ctx)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.minimumHeight = dp(ctx, 56)
            row.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
            row.foreground = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_ripple_row)
            val whenTxt = when (r.last) {
                today -> "今天"
                SlData.addDays(today, -1) -> "昨天"
                else -> r.last.takeLast(5)
            }
            val mid = LinearLayout(ctx)
            mid.orientation = LinearLayout.VERTICAL
            mid.addView(tv(ctx, r.nm, 15f, SlUi.col(ctx, R.color.text)).also { SlUi.ellipsize(it) })
            mid.addView(tv(ctx, "$whenTxt ${r.time} · ${SlData.nf(r.kcal)} kcal", 11f, SlUi.col(ctx, R.color.muted)).also {
                it.setPadding(0, dp(ctx, 2), 0, 0)
                SlUi.ellipsize(it)
            })
            row.addView(mid, lp(0, WRAP_CONTENT, 1f))
            val plus = SlUi.iconText(ctx, "+", 16f, SlUi.col(ctx, R.color.text))
            plus.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_circle_plus)
            plus.gravity = Gravity.CENTER
            row.addView(plus, LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32)))
            row.setOnClickListener {
                val f = SlData.foodOrFallback(r.food.id)
                val g = if (r.g > 0) r.g else f.g
                pushBasket(SlData.mkItem(f, g))
            }
            // 高度必须 WRAP_CONTENT：两行文字 + 上下 padding 在系统字号放大时会超过 56dp，写死会裁掉副标题
            box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    private fun paintResults() {
        val ctx = context ?: return
        val box = resultsBox ?: return
        box.removeAllViews()
        val list = SlData.search(query, if (curCat == "全部") "" else curCat)
        resultTitle?.text = when {
            query.isNotBlank() -> "搜索结果"
            curCat == "全部" -> "全部食物"
            else -> curCat
        }
        resultCount?.text = "${list.size} 条"
        if (list.isEmpty()) {
            box.addView(tv(ctx, if (query.isBlank()) "这个分类下还没有食物" else "没找到「$query」", 13f, SlUi.col(ctx, R.color.muted)).also {
                it.setPadding(dp(ctx, 16), dp(ctx, 16), dp(ctx, 16), dp(ctx, 16))
            })
            return
        }
        list.take(shown).forEachIndexed { i, f ->
            if (i > 0) box.addView(SlUi.divider(ctx))
            val row = LinearLayout(ctx)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.minimumHeight = dp(ctx, 56)
            row.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 12), dp(ctx, 8))
            row.foreground = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_ripple_row)
            val mid = LinearLayout(ctx)
            mid.orientation = LinearLayout.VERTICAL
            mid.addView(tv(ctx, f.nm, 15f, SlUi.col(ctx, R.color.text)).also { SlUi.ellipsize(it) })
            mid.addView(tv(ctx, "每 100g · ${SlData.nf(f.kcal)} kcal" + if (f.source == "自定义") " · 自定义" else "", 11f, SlUi.col(ctx, R.color.muted)).also {
                it.setPadding(0, dp(ctx, 2), 0, 0)
                SlUi.ellipsize(it)
            })
            row.addView(mid, lp(0, WRAP_CONTENT, 1f))
            val plus = SlUi.iconText(ctx, "+", 16f, SlUi.col(ctx, R.color.text))
            plus.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_circle_plus)
            plus.gravity = Gravity.CENTER
            row.addView(plus, LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32)))
            row.setOnClickListener { showPortion(f) }
            box.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        // 分页：一次渲染太多行会卡，点「显示更多」再追加
        if (list.size > shown) {
            val more = tv(ctx, "显示更多（还有 ${list.size - shown} 条）", 13f, SlUi.col(ctx, R.color.accent))
            more.gravity = Gravity.CENTER
            more.minHeight = dp(ctx, 48)
            more.setOnClickListener {
                shown += 40
                paintResults()
            }
            box.addView(more, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
    }

    /** 加入暂存篮并回到记录一餐页。 */
    private fun pushBasket(item: SlData.Item) {
        val ctx = context ?: return
        val b = SlData.basket(dateKey, grp)
        SlData.saveBasket(b.copy(grp = grp, items = b.items + item))
        SlToast.show(ctx, "已加入 ${item.nm}")
        // 搜索页 → 记录一餐：直接把 basket 带回上一页
        if (!Nav.backTo("meal_add")) {
            Nav.go(Nav.Entry("meal_add") { MealAddFragment.newInstance(dateKey, grp, "") })
        }
    }

    // ================= 份量底部弹层 =================

    private fun showPortion(f: SlFood.Food) {
        val ctx = context ?: return
        val d = Dialog(ctx)
        d.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val panel = LinearLayout(ctx)
        panel.orientation = LinearLayout.VERTICAL
        panel.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_sheet_top)
        panel.setPadding(dp(ctx, 20), dp(ctx, 20), dp(ctx, 20), dp(ctx, 16))

        // 头部
        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.BOTTOM
        head.addView(tv(ctx, f.nm, 17f, SlUi.col(ctx, R.color.text), bold = true), lp(0, WRAP_CONTENT, 1f))
        head.addView(tv(ctx, "每 100g · ${SlData.nf(f.kcal)} kcal", 11f, SlUi.col(ctx, R.color.muted)))
        panel.addView(head, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 12) })

        var grams = f.g.takeIf { it > 0 } ?: 100
        val preset = LinkedHashSet<Int>()
        preset.add(100); preset.add(150); preset.add(200); preset.add(grams)

        val chipRow = LinearLayout(ctx)
        chipRow.orientation = LinearLayout.HORIZONTAL
        // 份量 chip 可能 5 个（100/150/200/常用份量/当前克数），窄屏放不下 → 横向滚动
        val chipScroll = android.widget.HorizontalScrollView(ctx)
        chipScroll.isHorizontalScrollBarEnabled = false
        chipScroll.addView(chipRow)
        panel.addView(chipScroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 12) })

        // 宏量三格
        val macroGrid = LinearLayout(ctx)
        macroGrid.orientation = LinearLayout.HORIZONTAL
        macroGrid.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.line), 10f)
        val pTv = macroCell(ctx, "蛋白质", macroGrid)
        val cTv = macroCell(ctx, "碳水", macroGrid)
        val fTv = macroCell(ctx, "脂肪", macroGrid)
        panel.addView(macroGrid, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 14) })

        // 自定义输入
        val customInput = EditText(ctx)
        customInput.inputType = InputType.TYPE_CLASS_NUMBER
        customInput.hint = "输入克数"
        customInput.textSize = 15f
        customInput.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_input)
        customInput.setPadding(dp(ctx, 12), 0, dp(ctx, 12), 0)
        customInput.minHeight = dp(ctx, 44)
        customInput.visibility = View.GONE
        panel.addView(customInput, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 44)).also { it.bottomMargin = dp(ctx, 12) })

        val cta = tv(ctx, "", 15f, SlUi.col(ctx, R.color.primary_ink), bold = true)
        cta.gravity = Gravity.CENTER
        cta.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.primary), 10f)
        panel.addView(cta, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 48)))

        val cancel = tv(ctx, "取消", 15f, SlUi.col(ctx, R.color.muted))
        cancel.gravity = Gravity.CENTER
        cancel.setPadding(0, dp(ctx, 10), 0, dp(ctx, 6))
        cancel.setOnClickListener { d.dismiss() }
        panel.addView(cancel, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val repaint = Runnable {
            val it = SlData.mkItem(f, grams)
            pTv.text = "${SlData.r0(it.p)} g"
            cTv.text = "${SlData.r0(it.c)} g"
            fTv.text = "${SlData.r0(it.f)} g"
            cta.text = "加入 · ${SlData.nf(it.kcal)} kcal"
        }
        lateinit var rebuildChips: Runnable
        rebuildChips = Runnable {
            chipRow.removeAllViews()
            val opts = ArrayList<Int>()
            opts.addAll(preset)
            opts.add(grams)
            val uniq = LinkedHashSet(opts)
            uniq.forEach { g0 ->
                val chip = SlUi.chip(ctx, "$g0 g", g0 == grams) {
                    grams = g0
                    customInput.visibility = View.GONE
                    rebuildChips.run()
                    repaint.run()
                }
                chipRow.addView(chip, LinearLayout.LayoutParams(WRAP_CONTENT, dp(ctx, 40)).also {
                    it.rightMargin = dp(ctx, 8)
                })
            }
            val customChip = SlUi.chip(ctx, "自定义", false) {
                customInput.visibility = View.VISIBLE
                customInput.setText(grams.toString())
                customInput.requestFocus()
            }
            chipRow.addView(customChip, LinearLayout.LayoutParams(WRAP_CONTENT, dp(ctx, 40)))
        }
        customInput.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val n = s?.toString()?.toIntOrNull() ?: 0
                if (n in 1..3000) {
                    grams = n
                    repaint.run()
                }
            }
        })
        cta.setOnClickListener {
            d.dismiss()
            pushBasket(SlData.mkItem(f, grams))
        }
        rebuildChips.run()
        repaint.run()

        d.setContentView(panel)
        d.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(MATCH_PARENT, WRAP_CONTENT)
            setGravity(Gravity.BOTTOM)
            attributes = attributes.apply { width = MATCH_PARENT }
        }
        d.setOnShowListener {
            d.window?.setLayout(MATCH_PARENT, WRAP_CONTENT)
        }
        d.show()
    }

    private fun macroCell(ctx: Context, label: String, parent: LinearLayout): TextView {
        val cell = LinearLayout(ctx)
        cell.orientation = LinearLayout.VERTICAL
        cell.setBackgroundColor(SlUi.col(ctx, R.color.surface))
        cell.setPadding(dp(ctx, 12), dp(ctx, 12), dp(ctx, 12), dp(ctx, 12))
        cell.addView(tv(ctx, label, 11f, SlUi.col(ctx, R.color.muted)))
        val v = tv(ctx, "0 g", 17f, SlUi.col(ctx, R.color.text), bold = true, num = true)
        v.setPadding(0, dp(ctx, 4), 0, 0)
        cell.addView(v)
        parent.addView(cell, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).also {
            if (parent.childCount > 0) it.leftMargin = dp(ctx, 1)
        })
        return v
    }

    companion object {
        fun newInstance(date: String = "", grp: String = "", cat: String = ""): MealSearchFragment {
            val f = MealSearchFragment()
            f.arguments = Bundle().apply {
                putString("date", date)
                putString("grp", grp)
                putString("cat", cat)
            }
            return f
        }
    }
}
