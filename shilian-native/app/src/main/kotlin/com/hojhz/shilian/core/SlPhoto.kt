package com.hojhz.shilian.core

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 食练 · 餐照。
 *
 * 照片落在 context.filesDir/photos/<name>.jpg（应用私有，卸载即清），
 * 记录里只存文件名。长边压到 1280、JPEG 质量 82（与旧版 sl-photo.js 一致）。
 * 拍照用 ActivityResultContracts.TakePicture + FileProvider，相册用 PickVisualMedia。
 */
object SlPhoto {

    const val DIR = "photos"
    const val MAX_EDGE = 1280
    const val QUALITY = 82
    const val AUTHORITY_SUFFIX = ".fileprovider"

    private val STAMP_FMT = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)

    @Volatile
    private var pendingCapture: File? = null

    @Volatile
    private var pendingName: String? = null

    // ---------------------------------------------------------------- 路径

    fun dir(context: Context): File {
        val d = File(context.applicationContext.filesDir, DIR)
        if (!d.exists()) d.mkdirs()
        return d
    }

    /** 照片文件；name 只取文件名部分，防止路径穿越。 */
    fun file(context: Context, name: String): File {
        val safe = File(name).name
        return File(dir(context), safe)
    }

    /** 用进程级 App 上下文取照片文件。 */
    fun file(name: String): File? {
        val ctx = appContext() ?: return null
        return file(ctx, name)
    }

    fun exists(context: Context, name: String): Boolean =
        name.isNotBlank() && file(context, name).isFile

    /** 给 ImageView.setImageURI 用的 content:// 地址；文件不存在返回 null。 */
    fun url(name: String): Uri? {
        val ctx = appContext() ?: return null
        return uri(ctx, name)
    }

    fun uri(context: Context, name: String): Uri? {
        if (name.isBlank()) return null
        val app = context.applicationContext
        val f = file(app, name)
        if (!f.isFile) return null
        return try {
            FileProvider.getUriForFile(app, app.packageName + AUTHORITY_SUFFIX, f)
        } catch (e: Throwable) {
            Uri.fromFile(f)
        }
    }

    // ---------------------------------------------------------------- 拍照

    /**
     * 准备一次拍照：在 cache/capture 建临时文件并返回 FileProvider Uri。
     * 调用方用自己注册的 TakePicture launcher 发起，结果回来调 [finishShot]。
     */
    fun prepareShot(context: Context): Uri? {
        val app = context.applicationContext
        val tmpDir = File(app.cacheDir, "capture")
        if (!tmpDir.exists()) tmpDir.mkdirs()
        val tmp = File(tmpDir, "cap_" + System.currentTimeMillis() + ".jpg")
        return try {
            if (!tmp.exists()) tmp.createNewFile()
            pendingCapture = tmp
            pendingName = "m" + stamp() + ".jpg"
            FileProvider.getUriForFile(app, app.packageName + AUTHORITY_SUFFIX, tmp)
        } catch (e: Throwable) {
            pendingCapture = null
            pendingName = null
            null
        }
    }

    /** 用调用方已注册的 TakePicture launcher 拍照。 */
    fun shot(activity: Activity, launcher: ActivityResultLauncher<Uri>): Boolean {
        val uri = prepareShot(activity) ?: return false
        return try {
            launcher.launch(uri)
            true
        } catch (e: Throwable) {
            discardShot()
            false
        }
    }

    /**
     * 拍照结果回传：ok=true 时把临时文件压缩落盘并返回文件名（失败返回 null）。
     * 取消或失败会清掉临时文件。
     */
    fun finishShot(context: Context, ok: Boolean): String? {
        val tmp = pendingCapture
        val name = pendingName
        pendingCapture = null
        pendingName = null
        if (!ok || tmp == null || !tmp.isFile || tmp.length() <= 0L) {
            runCatching { tmp?.delete() }
            return null
        }
        return try {
            saveFromFile(context.applicationContext, tmp, name ?: ("m" + stamp() + ".jpg"))
        } catch (e: Throwable) {
            null
        } finally {
            runCatching { tmp.delete() }
        }
    }

    /** 自包含拍照：内部注册 TakePicture launcher，结果在主线程回调文件名。 */
    fun shot(activity: Activity, onDone: (String?) -> Unit) {
        val comp = activity as? ComponentActivity
        if (comp == null) {
            onDone(null)
            return
        }
        val uri = prepareShot(activity)
        if (uri == null) {
            onDone(null)
            return
        }
        val reg = comp.activityResultRegistry
        val key = "sl.photo.shot." + System.currentTimeMillis()
        val launcher = try {
            reg.register(
                key,
                ActivityResultContracts.TakePicture(),
                ActivityResultCallback<Boolean> { ok ->
                    onDone(finishShot(activity.applicationContext, ok))
                },
            )
        } catch (e: Throwable) {
            discardShot()
            onDone(null)
            return
        }
        try {
            launcher.launch(uri)
        } catch (e: Throwable) {
            discardShot()
            onDone(null)
        }
    }

    /** 清掉未完成的拍照临时文件。 */
    fun discardShot() {
        val tmp = pendingCapture
        pendingCapture = null
        pendingName = null
        runCatching { tmp?.delete() }
    }

    // ---------------------------------------------------------------- 相册

    /** 用调用方已注册的 GetContent launcher（MIME 传 image 通配）选图。 */
    fun album(activity: Activity, launcher: ActivityResultLauncher<String>): Boolean {
        return try {
            launcher.launch("image/*")
            true
        } catch (e: Throwable) {
            false
        }
    }

    /** 相册结果回传：把选中的 Uri 压缩落盘，返回文件名。 */
    fun finishAlbum(context: Context, uri: Uri?): String? {
        if (uri == null) return null
        return saveFromUri(context.applicationContext, uri, "p")
    }

    /** 自包含选图：内部注册 PickVisualMedia launcher，结果在主线程回调文件名。 */
    fun album(activity: Activity, onDone: (String?) -> Unit) {
        val comp = activity as? ComponentActivity
        if (comp == null) {
            onDone(null)
            return
        }
        val reg = comp.activityResultRegistry
        val key = "sl.photo.album." + System.currentTimeMillis()
        val launcher = try {
            reg.register(
                key,
                ActivityResultContracts.PickVisualMedia(),
                ActivityResultCallback<Uri?> { uri ->
                    onDone(finishAlbum(activity.applicationContext, uri))
                },
            )
        } catch (e: Throwable) {
            onDone(null)
            return
        }
        try {
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        } catch (e: Throwable) {
            onDone(null)
        }
    }

    // ---------------------------------------------------------------- 保存 / 压缩

    /** 把 Bitmap 压成长边 1280 的 JPEG（质量 82）写入 photos/<name>；返回文件名。 */
    @JvmOverloads
    fun save(context: Context, bitmap: Bitmap, name: String? = null): String? {
        val app = context.applicationContext
        val nm = name?.takeIf { it.isNotBlank() }?.let { File(it).name } ?: ("p" + stamp() + ".jpg")
        val scaled = scaleDown(bitmap, MAX_EDGE)
        return try {
            val out = file(app, nm)
            FileOutputStream(out).use { fos ->
                scaled.compress(Bitmap.CompressFormat.JPEG, QUALITY, fos)
            }
            nm
        } catch (e: Throwable) {
            null
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    /** 从 content:// Uri 读图 → 按 EXIF 摆正 → 压缩落盘；prefix "p"（相册）或 "m"（拍照）。 */
    @JvmOverloads
    fun saveFromUri(context: Context, uri: Uri, prefix: String = "p"): String? {
        val app = context.applicationContext
        val cr = app.contentResolver
        return try {
            val bmp = decodeStream { cr.openInputStream(uri) } ?: return null
            val ori = readOrientation { cr.openInputStream(uri) }
            val fixed = applyOrientation(bmp, ori)
            if (fixed !== bmp) bmp.recycle()
            val nm = uniqueName(app, prefix + stamp() + ".jpg")
            val saved = save(app, fixed, nm)
            fixed.recycle()
            saved
        } catch (e: Throwable) {
            null
        }
    }

    /** 从本地文件读图 → 摆正 → 压缩落盘。 */
    @JvmOverloads
    fun saveFromFile(context: Context, src: File, name: String? = null): String? {
        val app = context.applicationContext
        if (!src.isFile) return null
        return try {
            val bmp = decodeStream { FileInputStream(src) } ?: return null
            val ori = readOrientation { FileInputStream(src) }
            val fixed = applyOrientation(bmp, ori)
            if (fixed !== bmp) bmp.recycle()
            val nm = uniqueName(app, name?.takeIf { it.isNotBlank() }?.let { File(it).name }
                ?: ("m" + stamp() + ".jpg"))
            val saved = save(app, fixed, nm)
            fixed.recycle()
            saved
        } catch (e: Throwable) {
            null
        }
    }

    /** 删除照片文件。 */
    fun remove(name: String): Boolean {
        val ctx = appContext() ?: return false
        return remove(ctx, name)
    }

    fun remove(context: Context, name: String): Boolean {
        if (name.isBlank()) return false
        return try {
            val f = file(context.applicationContext, name)
            if (f.isFile) f.delete() else false
        } catch (e: Throwable) {
            false
        }
    }

    // ---------------------------------------------------------------- 内部

    private fun stamp(): String = synchronized(STAMP_FMT) { STAMP_FMT.format(Date()) }

    private fun uniqueName(context: Context, name: String): String {
        val safe = File(name).name
        val dot = safe.lastIndexOf('.')
        val base = if (dot > 0) safe.substring(0, dot) else safe
        val ext = if (dot > 0) safe.substring(dot) else ".jpg"
        var candidate = safe
        var i = 1
        while (file(context, candidate).exists() && i < 100) {
            candidate = "$base-$i$ext"
            i++
        }
        return candidate
    }

    private fun decodeStream(open: () -> InputStream?): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        try {
            open()?.use { BitmapFactory.decodeStream(it, null, bounds) }
        } catch (e: Throwable) {
            return null
        }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longEdge = max(bounds.outWidth, bounds.outHeight)
        while (longEdge / sample > MAX_EDGE * 2) sample *= 2
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return try {
            open()?.use { BitmapFactory.decodeStream(it, null, opts) }
        } catch (e: Throwable) {
            null
        }
    }

    private fun readOrientation(open: () -> InputStream?): Int {
        return try {
            open()?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (e: Throwable) {
            ExifInterface.ORIENTATION_NORMAL
        }
    }

    private fun applyOrientation(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.postRotate(90f)
                m.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.postRotate(270f)
                m.postScale(-1f, 1f)
            }
            else -> return src
        }
        return try {
            val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
            if (out === src) src else out
        } catch (e: Throwable) {
            src
        }
    }

    private fun scaleDown(src: Bitmap, maxEdge: Int): Bitmap {
        val w = src.width
        val h = src.height
        val longEdge = max(w, h)
        if (longEdge <= maxEdge) return src
        val s = maxEdge.toFloat() / longEdge
        val nw = max(1, (w * s).roundToInt())
        val nh = max(1, (h * s).roundToInt())
        return try {
            Bitmap.createScaledBitmap(src, nw, nh, true)
        } catch (e: Throwable) {
            src
        }
    }

    private fun appContext(): Context? = try {
        com.hojhz.shilian.App.instance
    } catch (e: Throwable) {
        null
    }
}
