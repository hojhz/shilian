package com.hojhz.shilian.ui.meal

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.FileProvider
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
import java.io.File
import java.io.FileOutputStream

/**
 * 记录一餐（tag: meal_add）—— 确认台。
 * args: date, grp, edit
 *
 * 分段（拍照 / 搜索食物 / 常吃）→ 餐照区 → 本餐内容（−/+ 步进、长按删除）
 * → 已选食物时合计行上方「＋ 再加点别的」→ 合计行 → 还能吃提示 → 「确认记录 N kcal」。
 * 餐次标题可点击切换。确认写 addMeal + 清空 basket + 返回饮食记录。
 */
class MealAddFragment : Fragment() {

    private var dateKey: String = ""
    private var grp: String = "snack"
    private var editId: String = ""

    private var basket: SlData.Basket = SlData.Basket()
    private var photoPath: String = ""   // 当前餐照文件名

    private var content: LinearLayout? = null
    private var grpRow: LinearLayout? = null

    private val REQ_CAMERA = 4101
    private val REQ_ALBUM = 4102
    private var pendingCameraFile: File? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val a = arguments
        dateKey = a?.getString("date")?.takeIf { it.isNotEmpty() } ?: SlData.today()
        grp = a?.getString("grp")?.takeIf { it.isNotEmpty() } ?: SlData.guessGrp()
        editId = a?.getString("edit") ?: ""
        loadBasket()
    }

    private fun loadBasket() {
        if (editId.isNotEmpty()) {
            val rec = SlData.mealById(editId, dateKey)
            if (rec != null) {
                basket = SlData.Basket(
                    grp = rec.grp, date = dateKey, id = rec.id, time = rec.time,
                    items = rec.items, photo = rec.photo,
                )
                grp = rec.grp
                SlData.saveBasket(basket)
            }
        }
        if (basket.items.isEmpty() && basket.date.isEmpty()) {
            basket = SlData.basket(dateKey, grp)
        }
        if (editId.isEmpty()) {
            // 新记录：以当前传入的餐次为准
            basket = basket.copy(grp = grp)
        }
        photoPath = basket.photo
    }

    private fun saveBasket() {
        SlData.saveBasket(basket)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        return build(requireContext())
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // 首次进入必须渲染一次「本餐内容 / 合计 / 提示 / CTA 状态」，
        // 否则首屏只有拍照区和空底栏（之前只在返回/加减时 repaint，首屏是空的）。
        repaint()
    }

    override fun onResume() {
        super.onResume()
        // 从搜索页回来：basket 可能变了
        if (view != null) {
            val fresh = SlData.basket(dateKey, basket.grp)
            if (fresh.items.size != basket.items.size || fresh.photo != basket.photo || fresh.grp != basket.grp) {
                basket = if (editId.isNotEmpty() && basket.id.isNotEmpty()) fresh.copy(id = basket.id, time = basket.time) else fresh
                photoPath = basket.photo
                repaint()
            }
        }
    }

    // ================= 构建界面 =================

    private fun build(ctx: Context): View {
        val root = LinearLayout(ctx)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(SlUi.col(ctx, R.color.bg))

        root.addView(SlUi.topBar(ctx, "记录一餐"))

        val scroll = ScrollView(ctx)
        scroll.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f)
        scroll.isFillViewport = true
        val page = LinearLayout(ctx)
        page.orientation = LinearLayout.VERTICAL
        page.setPadding(dp(ctx, 16), dp(ctx, 0), dp(ctx, 16), dp(ctx, 24))
        scroll.addView(page, android.widget.FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        root.addView(scroll)

        // 餐次：4 段显式选择（早餐 / 午餐 / 加餐 / 晚餐），一眼可见、直接点选
        grpRow = LinearLayout(ctx).also { it.orientation = LinearLayout.HORIZONTAL }
        page.addView(grpRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 14) })
        paintGrpSeg(ctx)

        // 分段
        val seg = LinearLayout(ctx)
        seg.orientation = LinearLayout.HORIZONTAL
        seg.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.surface2), 10f)
        seg.setPadding(dp(ctx, 3), dp(ctx, 3), dp(ctx, 3), dp(ctx, 3))
        listOf("拍照", "搜索食物", "常吃").forEach { label ->
            val t = tv(ctx, label, 13f, SlUi.col(ctx, R.color.muted))
            t.gravity = Gravity.CENTER
            t.minHeight = dp(ctx, 40)
            t.setOnClickListener {
                when (label) {
                    "拍照" -> takePhoto()
                    "搜索食物" -> openSearch(null)
                    "常吃" -> openSearch("常吃")
                }
            }
            seg.addView(t, LinearLayout.LayoutParams(0, dp(ctx, 40), 1f))
        }
        page.addView(seg, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 46)).also { it.bottomMargin = dp(ctx, 16) })

        // 餐照区
        page.addView(buildPhotoArea(ctx), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).also { it.bottomMargin = dp(ctx, 8) })

        // 动态内容（本餐内容 + 合计 + 提示）
        content = LinearLayout(ctx)
        content!!.orientation = LinearLayout.VERTICAL
        page.addView(content, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // 底部 CTA
        root.addView(buildActionBar(ctx))
        return root
    }

    private fun buildPhotoArea(ctx: Context): View {
        val box = LinearLayout(ctx)
        box.orientation = LinearLayout.VERTICAL
        // 虚线占位
        val shot = LinearLayout(ctx)
        shot.orientation = LinearLayout.VERTICAL
        shot.gravity = Gravity.CENTER
        shot.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_dashed)
        shot.minimumHeight = dp(ctx, 140)
        shot.isClickable = true
        val ic = SlUi.iconText(ctx, "◉", 24f, SlUi.col(ctx, R.color.text))
        ic.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_circle_soft)
        shot.addView(ic, LinearLayout.LayoutParams(dp(ctx, 48), dp(ctx, 48)))
        shot.addView(tv(ctx, "给这一餐留张照", 15f, SlUi.col(ctx, R.color.text), bold = true).also {
            it.gravity = Gravity.CENTER
            it.setPadding(0, dp(ctx, 10), 0, 0)
        })
        shot.addView(tv(ctx, "点这里拍照，或从相册选", 11f, SlUi.col(ctx, R.color.muted)).also {
            it.gravity = Gravity.CENTER
            it.setPadding(0, dp(ctx, 4), 0, 0)
        })
        shot.setOnClickListener { takePhoto() }
        box.addView(shot, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 150)))

        // 已选照片
        val pic = FrameLayout(ctx)
        pic.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 190)).also { it.topMargin = dp(ctx, 0) }
        pic.visibility = View.GONE
        pic.tag = "pic"
        val img = ImageView(ctx)
        img.scaleType = ImageView.ScaleType.CENTER_CROP
        img.tag = "img"
        pic.addView(img, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val del = SlUi.iconText(ctx, "✕", 14f, 0xFFFFFFFF.toInt())
        del.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_circle_dark)
        del.gravity = Gravity.CENTER
        del.setOnClickListener { clearPhoto() }
        val dlp = FrameLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32), Gravity.TOP or Gravity.END)
        dlp.topMargin = dp(ctx, 8); dlp.rightMargin = dp(ctx, 8)
        pic.addView(del, dlp)
        box.addView(pic)
        box.tag = "photoBox"

        // 相册按钮
        val albumRow = LinearLayout(ctx)
        albumRow.orientation = LinearLayout.HORIZONTAL
        albumRow.gravity = Gravity.CENTER
        albumRow.setPadding(0, dp(ctx, 10), 0, 0)
        val alb = tv(ctx, "从相册选", 13f, SlUi.col(ctx, R.color.text), bold = true)
        alb.setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 16), dp(ctx, 10))
        alb.background = SlUi.pill(ctx, 0, SlUi.col(ctx, R.color.line_strong))
        alb.setOnClickListener { pickAlbum() }
        albumRow.addView(alb)
        box.addView(albumRow)
        box.tag = "photoArea"
        return box
    }

    private fun buildActionBar(ctx: Context): View {
        val bar = LinearLayout(ctx)
        bar.orientation = LinearLayout.VERTICAL
        bar.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_actionbar)
        bar.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 16), dp(ctx, 12))
        bar.addView(SlUi.divider(ctx), LinearLayout.LayoutParams(MATCH_PARENT, 1))
        val btn = tv(ctx, "还没加食物", 15f, SlUi.col(ctx, R.color.primary_ink), bold = true)
        btn.gravity = Gravity.CENTER
        btn.background = SlUi.shape(ctx, SlUi.col(ctx, R.color.primary), 10f)
        btn.tag = "cta"
        btn.setOnClickListener { confirm() }
        bar.addView(btn, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 48)).also { it.topMargin = dp(ctx, 10) })
        bar.tag = "actionbar"
        return bar
    }

    // ================= 重绘 =================

    private fun repaint() {
        val ctx = context ?: return
        val v = view ?: return
        paintGrpSeg(ctx)
        // 餐照
        paintPhoto(v)
        // 内容
        val c = content ?: return
        c.removeAllViews()

        val goal = SlData.goal()
        val sum = SlData.daySum(dateKey)
        val editing = if (editId.isNotEmpty()) SlData.mealById(editId, dateKey) else null
        val used = sum.total.kcal - (editing?.kcal ?: 0)
        val leftToday = Math.max(0, goal.kcal - used)
        val total = SlData.itemSum(basket.items)
        val after = Math.max(0, leftToday - total.kcal)

        // 标题行：餐次 + 项数（餐次在上方分段里选）
        val head = LinearLayout(ctx)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(0, dp(ctx, 14), 0, dp(ctx, 8))
        val title = tv(ctx, "${SlData.grpName(basket.grp)} · ${basket.items.size} 项", 17f, SlUi.col(ctx, R.color.text), bold = true)
        head.addView(title, lp(0, WRAP_CONTENT, 1f))
        c.addView(head)

        val box = SlUi.rowsBox(ctx)
        if (basket.items.isEmpty()) {
            val empty = LinearLayout(ctx)
            empty.orientation = LinearLayout.HORIZONTAL
            empty.gravity = Gravity.CENTER_VERTICAL
            empty.setPadding(dp(ctx, 16), dp(ctx, 10), dp(ctx, 14), dp(ctx, 10))
            empty.minimumHeight = dp(ctx, 56)
            empty.addView(tv(ctx, "还没加食物，去搜索添加", 15f, SlUi.col(ctx, R.color.muted)), lp(0, WRAP_CONTENT, 1f))
            empty.addView(SlUi.iconText(ctx, "›", 20f, SlUi.col(ctx, R.color.muted)))
            empty.setOnClickListener { openSearch(null) }
            box.addView(empty, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        } else {
            basket.items.forEachIndexed { i, it ->
                if (i > 0) box.addView(SlUi.divider(ctx))
                box.addView(foodRow(ctx, i, it))
            }
            // 「＋ 再加点别的」：仅已选食物时出现，位于合计行上方
            val more = LinearLayout(ctx)
            more.orientation = LinearLayout.HORIZONTAL
            more.gravity = Gravity.CENTER
            more.minimumHeight = dp(ctx, 48)
            more.setBackgroundColor(SlUi.col(ctx, R.color.surface))
            more.foreground = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_ripple_row)
            more.addView(SlUi.iconText(ctx, "+", 18f, SlUi.col(ctx, R.color.muted)))
            more.addView(tv(ctx, "再加点别的", 15f, SlUi.col(ctx, R.color.muted)).also {
                it.setPadding(dp(ctx, 6), 0, 0, 0)
            })
            more.setOnClickListener { openSearch(null) }
            box.addView(SlUi.divider(ctx))
            box.addView(more, LinearLayout.LayoutParams(MATCH_PARENT, dp(ctx, 48)))
        }

        // 合计行
        box.addView(SlUi.divider(ctx))
        val totalRow = LinearLayout(ctx)
        totalRow.orientation = LinearLayout.HORIZONTAL
        totalRow.gravity = Gravity.CENTER_VERTICAL
        totalRow.setBackgroundColor(SlUi.col(ctx, R.color.surface2))
        totalRow.setPadding(dp(ctx, 16), dp(ctx, 14), dp(ctx, 16), dp(ctx, 14))
        totalRow.addView(tv(ctx, "合计", 13f, SlUi.col(ctx, R.color.muted)), lp(0, WRAP_CONTENT, 1f))
        totalRow.addView(tv(ctx, SlData.nf(total.kcal), 20f, SlUi.col(ctx, R.color.text), bold = true, num = true))
        totalRow.addView(tv(ctx, " kcal", 11f, SlUi.col(ctx, R.color.muted)).also { it.setPadding(0, 0, 0, dp(ctx, 2)) })
        box.addView(totalRow)
        c.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // 提示行
        val hint = LinearLayout(ctx)
        hint.orientation = LinearLayout.HORIZONTAL
        hint.gravity = Gravity.CENTER_VERTICAL
        hint.setPadding(dp(ctx, 2), dp(ctx, 14), dp(ctx, 2), 0)
        hint.addView(SlUi.iconText(ctx, "◷", 16f, SlUi.col(ctx, R.color.accent)))
        val hintTv = tv(ctx, "", 13f, SlUi.col(ctx, R.color.muted))
        val text = "今天还能吃 ${SlData.nf(leftToday)} kcal" + if (total.kcal > 0) "，这餐记完还剩 ${SlData.nf(after)}" else ""
        hintTv.text = text
        hintTv.setPadding(dp(ctx, 8), 0, 0, 0)
        hint.addView(hintTv, lp(0, WRAP_CONTENT, 1f))
        c.addView(hint)

        // CTA
        val cta = view?.findViewWithTag<TextView>("cta") ?: return
        if (basket.items.isNotEmpty()) {
            cta.text = (if (editId.isNotEmpty()) "保存修改 " else "确认记录 ") + "${SlData.nf(total.kcal)} kcal"
            cta.alpha = 1f
            cta.isEnabled = true
        } else {
            cta.text = "还没加食物"
            cta.alpha = 0.5f
            cta.isEnabled = false
        }
    }

    private fun foodRow(ctx: Context, index: Int, it: SlData.Item): View {
        val row = LinearLayout(ctx)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        row.minimumHeight = dp(ctx, 64)
        row.setPadding(dp(ctx, 16), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
        row.setBackgroundColor(SlUi.col(ctx, R.color.surface))

        val mid = LinearLayout(ctx)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(tv(ctx, it.nm, 15f, SlUi.col(ctx, R.color.text)).also { SlUi.ellipsize(it) })
        mid.addView(tv(ctx, "${it.g} g · ${SlData.nf(it.kcal)} kcal", 11f, SlUi.col(ctx, R.color.muted)).also {
            it.setPadding(0, dp(ctx, 2), 0, 0)
        })
        row.addView(mid, lp(0, WRAP_CONTENT, 1f).also { it.rightMargin = dp(ctx, 8) })

        // − 数量 +
        val minus = SlUi.iconText(ctx, "−", 16f, SlUi.col(ctx, R.color.text))
        minus.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_circle_line)
        minus.gravity = Gravity.CENTER
        minus.setOnClickListener { step(index, -1) }
        row.addView(minus, LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32)))

        val qty = tv(ctx, "${it.g} g", 13f, SlUi.col(ctx, R.color.text), num = true)
        qty.gravity = Gravity.CENTER
        row.addView(qty, LinearLayout.LayoutParams(dp(ctx, 58), WRAP_CONTENT))

        val plus = SlUi.iconText(ctx, "+", 16f, SlUi.col(ctx, R.color.text))
        plus.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_circle_line)
        plus.gravity = Gravity.CENTER
        plus.setOnClickListener { step(index, 1) }
        row.addView(plus, LinearLayout.LayoutParams(dp(ctx, 32), dp(ctx, 32)))

        // 长按删除：OnLongClickListener 即可，Android 默认长按时长 500ms
        mid.setOnLongClickListener {
            removeAt(index)
            true
        }
        row.setOnLongClickListener {
            removeAt(index)
            true
        }
        return row
    }

    private fun step(index: Int, dir: Int) {
        val it = basket.items.getOrNull(index) ?: return
        val f = SlData.foodOrFallback(it.fid)
        var g = Math.max(5, it.g + dir * 25)
        if (g > 3000) g = 3000
        val next = SlData.mkItem(f, g)
        val list = basket.items.toMutableList()
        list[index] = next
        basket = basket.copy(items = list)
        saveBasket()
        repaint()
    }

    private fun removeAt(index: Int) {
        val item = basket.items.getOrNull(index) ?: return
        val list = basket.items.toMutableList()
        list.removeAt(index)
        basket = basket.copy(items = list)
        saveBasket()
        repaint()
        context?.let { SlToast.show(it, "已移除 ${item.nm}") }
    }

    /** 餐次分段：4 个等宽 chip，选中项用 primary 底。 */
    private fun paintGrpSeg(ctx: Context) {
        val row = grpRow ?: return
        row.removeAllViews()
        val ids = listOf("breakfast", "lunch", "snack", "dinner")
        ids.forEachIndexed { i, id ->
            val on = basket.grp == id
            val t = tv(
                ctx, SlData.grpName(id), 14f,
                SlUi.col(ctx, if (on) R.color.primary_ink else R.color.text),
                bold = on,
            )
            t.gravity = Gravity.CENTER
            t.isSingleLine = true
            t.minHeight = dp(ctx, 42)
            t.background = if (on) {
                SlUi.shape(ctx, SlUi.col(ctx, R.color.primary), 10f)
            } else {
                SlUi.shape(ctx, SlUi.col(ctx, R.color.surface), 10f, SlUi.col(ctx, R.color.line))
            }
            t.setOnClickListener { setGrp(id) }
            row.addView(t, LinearLayout.LayoutParams(0, dp(ctx, 42), 1f).also {
                if (i > 0) it.leftMargin = dp(ctx, 8)
            })
        }
    }

    /** 切换餐次：同步 basket.grp / 标题 / 保存。 */
    private fun setGrp(id: String) {
        if (basket.grp == id) return
        basket = basket.copy(grp = id)
        grp = id
        saveBasket()
        repaint()
    }

    // ================= 餐照 =================

    private fun paintPhoto(v: View) {
        val box = v.findViewWithTag<View>("photoArea") as? LinearLayout ?: return
        val shot = box.getChildAt(0)
        val pic = box.getChildAt(1) as? FrameLayout ?: return
        if (photoPath.isEmpty()) {
            shot.visibility = View.VISIBLE
            pic.visibility = View.GONE
            return
        }
        val file = photoFile(photoPath)
        if (!file.isFile) {
            // 文件不在了（换机/清理）：回退为占位
            photoPath = ""
            basket = basket.copy(photo = "")
            saveBasket()
            shot.visibility = View.VISIBLE
            pic.visibility = View.GONE
            return
        }
        val img = pic.findViewWithTag<ImageView>("img")
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
        if (bmp != null) {
            img.setImageBitmap(bmp)
            shot.visibility = View.GONE
            pic.visibility = View.VISIBLE
        } else {
            shot.visibility = View.VISIBLE
            pic.visibility = View.GONE
        }
    }

    private fun photoDir(): File {
        val d = File(requireContext().filesDir, "photos")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun photoFile(name: String): File = File(photoDir(), name)

    private fun takePhoto() {
        try {
            val f = File(photoDir(), "m${System.currentTimeMillis()}.jpg")
            pendingCameraFile = f
            val uri: Uri = FileProvider.getUriForFile(requireContext(), requireContext().packageName + ".fileprovider", f)
            val i = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            i.putExtra(MediaStore.EXTRA_OUTPUT, uri)
            i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            startActivityForResult(i, REQ_CAMERA)
        } catch (e: Exception) {
            context?.let { SlToast.show(it, "没有可用的相机") }
        }
    }

    private fun pickAlbum() {
        try {
            val i = Intent(Intent.ACTION_GET_CONTENT)
            i.type = "image/*"
            i.addCategory(Intent.CATEGORY_OPENABLE)
            startActivityForResult(Intent.createChooser(i, "选择餐照"), REQ_ALBUM)
        } catch (e: Exception) {
            context?.let { SlToast.show(it, "打不开相册") }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != Activity.RESULT_OK) return
        try {
            when (requestCode) {
                REQ_CAMERA -> {
                    val f = pendingCameraFile ?: return
                    pendingCameraFile = null
                    if (!f.isFile) return
                    val out = File(photoDir(), "m${System.currentTimeMillis()}.jpg")
                    compressTo(f, out)
                    f.delete()
                    setPhoto(out.name)
                }
                REQ_ALBUM -> {
                    val uri = data?.data ?: return
                    val out = File(photoDir(), "p${System.currentTimeMillis()}.jpg")
                    val src = requireContext().contentResolver.openInputStream(uri)
                    if (src != null) {
                        val bmp = BitmapFactory.decodeStream(src)
                        src.close()
                        if (bmp != null) saveJpeg(bmp, out)
                    }
                    if (out.isFile) setPhoto(out.name)
                }
            }
        } catch (e: Exception) {
            context?.let { SlToast.show(it, "照片处理失败") }
        }
    }

    private fun compressTo(src: File, out: File) {
        val bmp = BitmapFactory.decodeFile(src.absolutePath) ?: return
        saveJpeg(bmp, out)
    }

    private fun saveJpeg(bmp: Bitmap, out: File) {
        val maxEdge = 1280
        val w = bmp.width.coerceAtLeast(1)
        val h = bmp.height.coerceAtLeast(1)
        val s = Math.min(1f, maxEdge.toFloat() / Math.max(w, h))
        val scaled = if (s < 1f) Bitmap.createScaledBitmap(bmp, Math.max(1, (w * s).toInt()), Math.max(1, (h * s).toInt()), true) else bmp
        FileOutputStream(out).use { fos ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 82, fos)
        }
    }

    private fun setPhoto(name: String) {
        val old = photoPath
        photoPath = name
        basket = basket.copy(photo = name)
        saveBasket()
        if (old.isNotEmpty() && old != name) photoFile(old).delete()
        view?.let { paintPhoto(it) }
    }

    private fun clearPhoto() {
        val old = photoPath
        photoPath = ""
        basket = basket.copy(photo = "")
        saveBasket()
        if (old.isNotEmpty()) photoFile(old).delete()
        view?.let { paintPhoto(it) }
        context?.let { SlToast.show(it, "照片已删除") }
    }

    // ================= 导航 / 确认 =================

    private fun openSearch(cat: String?) {
        saveBasket()
        Nav.go(Nav.Entry("meal_search") { MealSearchFragment.newInstance(dateKey, basket.grp, cat ?: "") })
    }

    private fun confirm() {
        val ctx = context ?: return
        if (basket.items.isEmpty()) {
            SlToast.show(ctx, "先加一个食物")
            return
        }
        val total = SlData.itemSum(basket.items)
        val old = if (editId.isNotEmpty()) SlData.mealById(editId, dateKey) else null
        SlData.addMeal(
            grp = basket.grp,
            time = basket.time.takeIf { it.isNotEmpty() } ?: SlData.nowHM(),
            nm = old?.nm,
            items = basket.items,
            note = old?.note ?: "",
            photo = photoPath,
            id = basket.id.takeIf { it.isNotEmpty() },
            date = dateKey,
        )
        SlData.clearBasket()
        SlToast.show(ctx, "已记录 ${SlData.nf(total.kcal)} kcal")
        // 回到饮食记录（清掉中间页）。从首页直接进来时栈里没有 meal_log：
        // 退回到上一页（首页 onResume 会刷新），不能 reset(meal_log) ——
        // 那样栈底不是 tab 页，底部栏会被隐藏、饮食记录页的返回也会失效。
        if (!Nav.backTo("meal_log")) {
            if (!Nav.back()) {
                Nav.reset(Nav.Entry("home") { com.hojhz.shilian.ui.home.HomeFragment() })
            }
        }
    }

    companion object {
        fun newInstance(date: String = "", grp: String = "", edit: String = ""): MealAddFragment {
            val f = MealAddFragment()
            f.arguments = Bundle().apply {
                putString("date", date)
                putString("grp", grp)
                putString("edit", edit)
            }
            return f
        }
    }
}
