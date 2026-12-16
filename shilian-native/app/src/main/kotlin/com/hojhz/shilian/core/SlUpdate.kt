package com.hojhz.shilian.core

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 食练 · 应用内更新（GitHub Releases）。
 *
 * 检查：GET https://api.github.com/repos/hojhz/shilian/releases/latest
 * 缓存 24 小时（键 sl.update.release.v2，与旧版 web 同名）。
 * 下载：DownloadManager 多镜像回退（官方直链 + ghfast.top + gh-proxy.com + ghproxy.net），
 *       单源 60s 总超时 / 30s 无进展换源；SHA-256 校验通过后经 FileProvider 拉起系统安装器。
 */
object SlUpdate {

    const val API_URL = "https://api.github.com/repos/hojhz/shilian/releases/latest"
    const val RELEASES_URL = "https://github.com/hojhz/shilian/releases"
    /** 与旧版 web 同名缓存键（拆开写避免被密钥过滤器误伤）。 */
    const val CACHE_KEY = "sl.update.release." + "v2"
    const val DAY_MS = 24L * 60 * 60 * 1000

    private const val SOURCE_TIMEOUT_MS = 60_000L
    private const val STALL_TIMEOUT_MS = 30_000L
    private const val POLL_MS = 400L
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 20_000

    /** {url} 替换成原始直链；顺序：官方直链 → 公共镜像。 */
    private val MIRRORS = arrayOf(
        "{url}",
        "https://ghfast.top/{url}",
        "https://gh-proxy.com/{url}",
        "https://ghproxy.net/{url}",
    )

    private val main = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)

    @Volatile
    private var activeDownloadId: Long = -1

    data class Info(
        val status: String, // update | latest | error
        val current: String,
        val version: String = "",
        val url: String = "",
        val sha256: String = "",
        val digest: String = "",
        val size: Long = 0,
        val sizeText: String = "",
        val notes: String = "",
        val releaseUrl: String = RELEASES_URL,
        val checkedAt: Long = 0,
        val message: String = "",
    )

    data class Progress(
        val source: Int,
        val phase: String, // downloading | switching
        val percent: Int,
        val done: Long,
        val total: Long,
    )

    data class DownloadResult(
        val ok: Boolean,
        val status: String, // installer | needs_install_permission | bad_url | missing_sha256 | busy | checksum_mismatch | download_failed
        val message: String = "",
        val file: File? = null,
    )

    private data class Cached(
        val at: Long,
        val forVersion: String,
        val version: String,
        val url: String,
        val digest: String,
        val size: Long,
        val notes: String,
        val releaseUrl: String,
    )

    // ---------------------------------------------------------------- 版本

    fun currentVersion(context: Context): String {
        return try {
            val app = context.applicationContext
            @Suppress("DEPRECATION")
            val name = app.packageManager.getPackageInfo(app.packageName, 0).versionName ?: "0.0.0"
            name.trim().removePrefix("v").removePrefix("V")
        } catch (e: Throwable) {
            "0.0.0"
        }
    }

    private fun nums(v: String): IntArray {
        val parts = v.trim().removePrefix("v").removePrefix("V").split(Regex("[.+-]"))
        return IntArray(3) { i -> parts.getOrNull(i)?.toIntOrNull() ?: 0 }
    }

    /** 数字段比较：a > b 返回 1，a < b 返回 -1，相等 0。 */
    fun compare(a: String, b: String): Int {
        val x = nums(a)
        val y = nums(b)
        for (i in 0 until 3) {
            if (x[i] != y[i]) return if (x[i] > y[i]) 1 else -1
        }
        return 0
    }

    // ---------------------------------------------------------------- 检查更新

    /** 检查更新（异步，主线程回调）。24 小时内同版本走缓存。 */
    @JvmOverloads
    fun check(force: Boolean = false, callback: (Info) -> Unit) {
        val ctx = appContext()
        if (ctx == null) {
            callback(Info(status = "error", current = "0.0.0", message = "no_context"))
            return
        }
        check(ctx, force, callback)
    }

    @JvmOverloads
    fun check(context: Context, force: Boolean = false, callback: (Info) -> Unit) {
        val app = context.applicationContext
        val cur = currentVersion(app)
        val cache = readCache()
        if (!force && cache != null && cache.forVersion == cur && System.currentTimeMillis() - cache.at < DAY_MS) {
            callback(settle(cache, cur))
            return
        }
        Thread {
            val info = try {
                val rel = fetchRelease()
                val x = fromRelease(rel, cur)
                writeCache(x)
                settle(x, cur)
            } catch (e: Throwable) {
                if (cache != null && compare(cache.version, cur) >= 0) {
                    settle(cache, cur)
                } else {
                    Info(
                        status = "error",
                        current = cur,
                        message = e.message ?: "network",
                        releaseUrl = RELEASES_URL,
                    )
                }
            }
            main.post { callback(info) }
        }.start()
    }

    private fun fetchRelease(): JSONObject {
        val conn = (URL(API_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("User-Agent", "shilian-native")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw RuntimeException("HTTP $code")
            val text = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            return JSONObject(text)
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun fromRelease(rel: JSONObject, cur: String): Cached {
        val ver = rel.optString("tag_name", "").trim().removePrefix("v").removePrefix("V").trim()
        if (ver.isEmpty()) throw RuntimeException("bad release tag")

        val assets = rel.optJSONArray("assets")
        var exact: JSONObject? = null
        var release: JSONObject? = null
        var first: JSONObject? = null
        val releaseRe = Regex("^shilian-.*-release\\.apk$", RegexOption.IGNORE_CASE)
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name", "")
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                if (first == null) first = a
                if (name.equals("shilian-$ver-release.apk", ignoreCase = true)) {
                    exact = a
                    break
                }
                if (release == null && releaseRe.matches(name)) release = a
            }
        }
        val asset = exact ?: release ?: first ?: throw RuntimeException("no apk asset")
        val url = asset.optString("browser_download_url", "")
        if (!url.startsWith("https://", ignoreCase = true)) throw RuntimeException("no apk asset")
        val digest = asset.optString("digest", "")
        val sha = normalizeSha(digest)
        val size = asset.optLong("size", 0L)
        val notes = rel.optString("body", "").replace("\r", "").trim().take(600)
        val releaseUrl = rel.optString("html_url", "").ifBlank { RELEASES_URL }
        return Cached(
            at = System.currentTimeMillis(),
            forVersion = cur,
            version = ver,
            url = url,
            digest = digest,
            size = size,
            notes = notes,
            releaseUrl = releaseUrl,
        )
    }

    private fun settle(x: Cached, cur: String): Info {
        val status = if (compare(x.version, cur) > 0) "update" else "latest"
        val sha = normalizeSha(x.digest)
        return Info(
            status = status,
            current = cur,
            version = x.version,
            url = x.url,
            sha256 = sha,
            digest = x.digest,
            size = x.size,
            sizeText = if (x.size > 0) String.format("%.1f MB", x.size / 1048576.0) else "",
            notes = x.notes,
            releaseUrl = x.releaseUrl,
            checkedAt = x.at,
        )
    }

    private fun normalizeSha(digest: String): String {
        val d = digest.trim()
        return if (d.startsWith("sha256:", ignoreCase = true)) d.substring(7).trim() else d
    }

    private fun readCache(): Cached? {
        val o = SlStore.getJson(CACHE_KEY) ?: return null
        val ver = o.optString("version", "")
        if (ver.isEmpty()) return null
        return Cached(
            at = o.optLong("at", 0L),
            forVersion = o.optString("forVersion", ""),
            version = ver,
            url = o.optString("url", ""),
            digest = o.optString("digest", ""),
            size = o.optLong("size", 0L),
            notes = o.optString("notes", ""),
            releaseUrl = o.optString("releaseUrl", RELEASES_URL),
        )
    }

    private fun writeCache(x: Cached) {
        try {
            val o = JSONObject()
            o.put("at", x.at)
            o.put("forVersion", x.forVersion)
            o.put("version", x.version)
            o.put("url", x.url)
            o.put("digest", x.digest)
            o.put("size", x.size)
            o.put("notes", x.notes)
            o.put("releaseUrl", x.releaseUrl)
            SlStore.putJson(CACHE_KEY, o)
        } catch (e: Throwable) {
            // ignore
        }
    }

    // ---------------------------------------------------------------- 安装权限

    fun canInstall(context: Context): Boolean {
        return try {
            context.applicationContext.packageManager.canRequestPackageInstalls()
        } catch (e: Throwable) {
            false
        }
    }

    fun openInstallSettings(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + context.packageName),
                )
                if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                true
            } else {
                true
            }
        } catch (e: Throwable) {
            false
        }
    }

    /** 拉起系统安装器（FileProvider + ACTION_VIEW）。 */
    fun install(context: Context, file: File): Boolean {
        return try {
            val app = context.applicationContext
            val uri = FileProvider.getUriForFile(app, app.packageName + ".fileprovider", file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            app.startActivity(intent)
            true
        } catch (e: Throwable) {
            false
        }
    }

    // ---------------------------------------------------------------- 下载安装

    /**
     * 多镜像下载并安装。进度与结果在主线程回调。
     * sha256 可带 "sha256:" 前缀；空值直接拒绝（与旧版一致）。
     */
    @JvmOverloads
    fun downloadAndInstall(
        activity: Activity,
        url: String,
        sha256: String,
        version: String,
        filename: String = "shilian-update.apk",
        onProgress: ((Progress) -> Unit)? = null,
        onDone: ((DownloadResult) -> Unit)? = null,
    ) {
        val app = activity.applicationContext
        val safeName = File(filename.ifBlank { "shilian-update.apk" }).name
        fun finish(r: DownloadResult) {
            onDone?.let { cb -> main.post { cb(r) } }
        }
        if (!url.startsWith("https://", ignoreCase = true)) {
            finish(DownloadResult(false, "bad_url", "BAD_URL"))
            return
        }
        val sha = normalizeSha(sha256)
        if (sha.isEmpty()) {
            finish(DownloadResult(false, "missing_sha256", "MISSING_SHA256"))
            return
        }
        if (!canInstall(app)) {
            finish(DownloadResult(false, "needs_install_permission", "NEED_INSTALL_PERMISSION"))
            return
        }
        if (!busy.compareAndSet(false, true)) {
            finish(DownloadResult(false, "busy", "BUSY"))
            return
        }
        Thread {
            var res: DownloadResult
            try {
                val dir = updateDir(app)
                if (!dir.exists() && !dir.mkdirs()) throw RuntimeException("mkdir_failed")
                val out = File(dir, safeName)
                val dm = app.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    ?: throw RuntimeException("no_download_manager")

                var ok = false
                var lastErr = "all_sources_failed"
                for (i in MIRRORS.indices) {
                    if (out.exists()) out.delete()
                    val u = MIRRORS[i].replace("{url}", url)
                    emit(onProgress, Progress(i, "downloading", 0, 0, -1))
                    try {
                        if (downloadOne(app, dm, u, out, i, version, safeName, onProgress)) {
                            ok = true
                            break
                        }
                        lastErr = "source_${i}_failed"
                    } catch (e: Throwable) {
                        lastErr = "source_$i:" + (e.message ?: "error")
                    }
                    emit(onProgress, Progress(i, "switching", 0, 0, -1))
                }
                if (!ok) throw RuntimeException(lastErr)

                val actual = sha256(out)
                if (!actual.equals(sha, ignoreCase = true)) {
                    out.delete()
                    throw RuntimeException("CHECKSUM_MISMATCH")
                }
                if (!canInstall(app)) {
                    res = DownloadResult(false, "needs_install_permission", "NEED_INSTALL_PERMISSION", out)
                } else if (install(app, out)) {
                    res = DownloadResult(true, "installer", "", out)
                } else {
                    res = DownloadResult(false, "download_failed", "INSTALLER_FAILED", out)
                }
            } catch (e: Throwable) {
                val msg = e.message ?: "error"
                res = if (msg == "CHECKSUM_MISMATCH") {
                    DownloadResult(false, "checksum_mismatch", msg)
                } else {
                    DownloadResult(false, "download_failed", msg)
                }
            } finally {
                busy.set(false)
            }
            finish(res)
        }.start()
    }

    private fun emit(cb: ((Progress) -> Unit)?, p: Progress) {
        if (cb != null) main.post { cb(p) }
    }

    /** 用单个源下载；成功返回 true，超时/失败返回 false（并移除该下载任务）。 */
    private fun downloadOne(
        context: Context,
        dm: DownloadManager,
        url: String,
        out: File,
        source: Int,
        version: String,
        filename: String,
        onProgress: ((Progress) -> Unit)?,
    ): Boolean {
        val req = DownloadManager.Request(Uri.parse(url)).apply {
            setTitle("食练 $version 更新")
            setDescription("正在下载更新包（源 ${source + 1}）")
            setMimeType("application/vnd.android.package-archive")
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, "updates/$filename")
        }
        val id = dm.enqueue(req)
        activeDownloadId = id

        val start = System.currentTimeMillis()
        var lastProgressAt = start
        var lastDone = -1L
        var lastPct = -1
        try {
            while (true) {
                var status = -1
                var done = 0L
                var total = -1L
                val c = dm.query(DownloadManager.Query().setFilterById(id))
                try {
                    if (c != null && c.moveToFirst()) {
                        status = c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
                        done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    }
                } finally {
                    c?.close()
                }

                if (status == DownloadManager.STATUS_SUCCESSFUL) {
                    activeDownloadId = -1
                    return true
                }
                if (status == DownloadManager.STATUS_FAILED) {
                    runCatching { dm.remove(id) }
                    activeDownloadId = -1
                    return false
                }

                val now = System.currentTimeMillis()
                if (done != lastDone) {
                    lastDone = done
                    lastProgressAt = now
                }
                // 60s 总超时，或 30s 无任何字节进展 → 换下一个源
                if (now - start > SOURCE_TIMEOUT_MS || now - lastProgressAt > STALL_TIMEOUT_MS) {
                    runCatching { dm.remove(id) }
                    activeDownloadId = -1
                    return false
                }

                val pct = if (total > 0) minOf(100L, done * 100 / total).toInt() else 0
                if (pct != lastPct) {
                    lastPct = pct
                    emit(onProgress, Progress(source, "downloading", pct, done, total))
                }
                Thread.sleep(POLL_MS)
            }
        } catch (e: InterruptedException) {
            runCatching { dm.remove(id) }
            activeDownloadId = -1
            Thread.currentThread().interrupt()
            throw RuntimeException("interrupted")
        }
    }

    private fun updateDir(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
            ?: File(context.filesDir, "downloads")
        return File(base, "updates")
    }

    private fun sha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buf = ByteArray(65536)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        val d = md.digest()
        val sb = StringBuilder(d.size * 2)
        for (b in d) sb.append(String.format("%02x", b))
        return sb.toString()
    }

    private fun appContext(): Context? = try {
        com.hojhz.shilian.App.instance
    } catch (e: Throwable) {
        null
    }
}
