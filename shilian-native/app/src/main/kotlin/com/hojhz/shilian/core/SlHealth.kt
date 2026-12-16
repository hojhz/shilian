package com.hojhz.shilian.core

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultCallback
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * 食练 · Health Connect 只读层。
 *
 * 只读两类数据：活跃消耗（ActiveCaloriesBurned）与步数（Steps）。
 * 写入的键与旧版 sl-health.js 一致：
 *   sl.burn.hc.<YYYY-MM-DD>   折算后的运动消耗 kcal（供首页/导出抵扣）
 *   sl.steps.hc.<YYYY-MM-DD>  原始步数
 *   sl.hc.lastSync            最近同步时间戳（毫秒字符串）
 *   sl.hc.syncAt              最近同步时间（yyyy-MM-dd HH:mm）
 *   sl.hc.enabled             "1" / "0"（默认开启）
 *
 * 同步 API（runBlocking）便于 View 层直接调用；协程内请用 xxxSuspend；
 * 主线程请用 xxxAsync（回调切回主线程）。
 */
object SlHealth {

    const val KEY_ENABLED = "sl.hc.enabled"
    const val KEY_LAST_SYNC = "sl.hc.lastSync"
    const val KEY_SYNC_AT = "sl.hc.syncAt"
    const val PREFIX_BURN = "sl.burn.hc."
    const val PREFIX_STEPS = "sl.steps.hc."
    const val KEY_WEIGHT = "sl.weight.v1"

    const val MAX_DAYS = 400
    const val DEFAULT_WEIGHT_KG = 60.0
    const val KCAL_PER_KG_PER_STEP = 0.00057

    const val PERM_READ_CALORIES = "android.permission.health.READ_ACTIVE_CALORIES_BURNED"
    const val PERM_READ_STEPS = "android.permission.health.READ_STEPS"

    /** 等价于 HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS（该访问器被 @RestrictTo 隐藏）。 */
    const val ACTION_HEALTH_CONNECT_SETTINGS = "androidx.health.ACTION_HEALTH_CONNECT_SETTINGS"

    val READ_PERMS: Set<String> = setOf(
        PERM_READ_CALORIES,
        PERM_READ_STEPS,
    )

    private val main = Handler(Looper.getMainLooper())
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncing = AtomicBoolean(false)

    private val DATE_RE = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    /** sdk 状态：0 不可用 / 1 需更新 / 2 可用（同 HealthConnectClient.SDK_*）。 */
    data class Status(
        val sdk: Int,
        val available: Boolean,
        val reason: String,
        val androidSdk: Int = Build.VERSION.SDK_INT,
    )

    data class Granted(
        val readCalories: Boolean,
        val readSteps: Boolean,
        val all: Set<String> = emptySet(),
    )

    /** authorized=false 时 values 为空，表示未授权/不可用。 */
    data class ReadResult(
        val authorized: Boolean,
        val values: Map<String, Long> = emptyMap(),
    )

    /** days = 本次写入的 kcal 天数；steps = 本次写入的步数天数。 */
    data class SyncResult(
        val ok: Boolean,
        val authorized: Boolean,
        val days: Int,
        val steps: Int = 0,
        val reason: String = "",
    )

    // ---------------------------------------------------------------- 状态

    fun status(context: Context): Status {
        val app = context.applicationContext
        return try {
            val sdk = HealthConnectClient.getSdkStatus(app)
            val reason = when (sdk) {
                HealthConnectClient.SDK_AVAILABLE -> "available"
                HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> "provider_update_required"
                else -> "unavailable"
            }
            Status(sdk, sdk == HealthConnectClient.SDK_AVAILABLE, reason)
        } catch (e: Throwable) {
            Status(0, false, "error")
        }
    }

    // ---------------------------------------------------------------- 权限

    suspend fun grantedSuspend(context: Context): Granted {
        if (!status(context).available) return Granted(false, false)
        return try {
            val client = HealthConnectClient.getOrCreate(context.applicationContext)
            val set = client.permissionController.getGrantedPermissions()
            Granted(
                readCalories = set.contains(PERM_READ_CALORIES),
                readSteps = set.contains(PERM_READ_STEPS),
                all = set,
            )
        } catch (e: Throwable) {
            Granted(false, false)
        }
    }

    /** 阻塞读取已授予权限（勿在主线程调用）。 */
    fun granted(context: Context): Granted = runBlocking(Dispatchers.IO) { grantedSuspend(context) }

    fun grantedAsync(context: Context, onResult: (Granted) -> Unit) {
        val app = context.applicationContext
        ioScope.launch {
            val g = grantedSuspend(app)
            main.post { onResult(g) }
        }
    }

    /**
     * 申请读取权限。经 ActivityResultRegistry 注册一次性 launcher（不要求调用方在
     * STARTED 之前注册，也不改 MainActivity），结果在主线程回调；授权成功会自动后台同步一次。
     */
    @JvmOverloads
    fun requestPermission(activity: Activity, onResult: ((Granted) -> Unit)? = null) {
        val app = activity.applicationContext
        if (!status(app).available) {
            onResult?.invoke(Granted(false, false))
            return
        }
        val comp = activity as? ComponentActivity
        val contract = PermissionController.createRequestPermissionResultContract()
        if (comp == null) {
            // 兜底：直接拉起系统授权页，结果由页面返回后重新 granted() 查询
            try {
                activity.startActivity(contract.createIntent(activity, READ_PERMS))
            } catch (e: Throwable) {
                // ignore
            }
            onResult?.invoke(Granted(false, false))
            return
        }
        val reg = comp.activityResultRegistry
        val key = "sl.hc.perm." + System.currentTimeMillis()
        try {
            val launcher = reg.register(
                key,
                contract,
                ActivityResultCallback<Set<String>> { set ->
                    val grantedSet: Set<String> = set ?: emptySet()
                    val g = Granted(
                        readCalories = grantedSet.contains(PERM_READ_CALORIES),
                        readSteps = grantedSet.contains(PERM_READ_STEPS),
                        all = grantedSet,
                    )
                    onResult?.invoke(g)
                    if (g.readCalories || g.readSteps) {
                        syncAsync(app, 30, null) {}
                    }
                },
            )
            launcher.launch(READ_PERMS)
        } catch (e: Throwable) {
            try {
                activity.startActivity(contract.createIntent(activity, READ_PERMS))
            } catch (e2: Throwable) {
                // ignore
            }
            onResult?.invoke(Granted(false, false))
        }
    }

    fun openSettings(context: Context): Boolean {
        return try {
            // 与 androidx HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS 同值；
            // 该库的 Kotlin 访问器被 @RestrictTo 隐藏，无法直接引用，这里按官方常量字面量打开设置页。
            val intent = Intent(ACTION_HEALTH_CONNECT_SETTINGS)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.applicationContext.startActivity(intent)
            true
        } catch (e: Throwable) {
            false
        }
    }

    // ---------------------------------------------------------------- 读取

    /** 读指定日期的活跃消耗（kcal），授权后写入 sl.burn.hc.<date>。阻塞版（勿在主线程调用）。 */
    fun readCalories(context: Context, dates: List<String>): ReadResult =
        runBlocking(Dispatchers.IO) { readCaloriesInternal(context.applicationContext, dates) }

    suspend fun readCaloriesSuspend(context: Context, dates: List<String>): ReadResult =
        readCaloriesInternal(context.applicationContext, dates)

    fun readCaloriesAsync(context: Context, dates: List<String>, onResult: (ReadResult) -> Unit) {
        val app = context.applicationContext
        ioScope.launch {
            val r = readCaloriesInternal(app, dates)
            main.post { onResult(r) }
        }
    }

    /** 读指定日期的步数，授权后写入 sl.steps.hc.<date>。阻塞版（勿在主线程调用）。 */
    fun readSteps(context: Context, dates: List<String>): ReadResult =
        runBlocking(Dispatchers.IO) { readStepsInternal(context.applicationContext, dates) }

    suspend fun readStepsSuspend(context: Context, dates: List<String>): ReadResult =
        readStepsInternal(context.applicationContext, dates)

    fun readStepsAsync(context: Context, dates: List<String>, onResult: (ReadResult) -> Unit) {
        val app = context.applicationContext
        ioScope.launch {
            val r = readStepsInternal(app, dates)
            main.post { onResult(r) }
        }
    }

    private suspend fun readCaloriesInternal(context: Context, dates: List<String>): ReadResult {
        if (!status(context).available) return ReadResult(false)
        val clean = sanitizeDates(dates)
        if (clean.isEmpty()) return ReadResult(false)
        val client = try {
            HealthConnectClient.getOrCreate(context)
        } catch (e: Throwable) {
            return ReadResult(false)
        }
        val grantedSet = try {
            client.permissionController.getGrantedPermissions()
        } catch (e: Throwable) {
            emptySet()
        }
        if (!grantedSet.contains(PERM_READ_CALORIES)) return ReadResult(false)
        val zone = ZoneId.systemDefault()
        val out = LinkedHashMap<String, Long>()
        for (day in clean) {
            val local = try {
                LocalDate.parse(day)
            } catch (e: Throwable) {
                continue
            }
            val start = local.atStartOfDay(zone).toInstant()
            val end = local.plusDays(1).atStartOfDay(zone).toInstant()
            val kcal = sumCalories(client, start, end)
            out[day] = kcal
            if (kcal > 0) SlStore.putString(PREFIX_BURN + day, kcal.toString())
        }
        markSynced()
        return ReadResult(true, out)
    }

    private suspend fun readStepsInternal(context: Context, dates: List<String>): ReadResult {
        if (!status(context).available) return ReadResult(false)
        val clean = sanitizeDates(dates)
        if (clean.isEmpty()) return ReadResult(false)
        val client = try {
            HealthConnectClient.getOrCreate(context)
        } catch (e: Throwable) {
            return ReadResult(false)
        }
        val grantedSet = try {
            client.permissionController.getGrantedPermissions()
        } catch (e: Throwable) {
            emptySet()
        }
        if (!grantedSet.contains(PERM_READ_STEPS)) return ReadResult(false)
        val zone = ZoneId.systemDefault()
        val out = LinkedHashMap<String, Long>()
        for (day in clean) {
            val local = try {
                LocalDate.parse(day)
            } catch (e: Throwable) {
                continue
            }
            val start = local.atStartOfDay(zone).toInstant()
            val end = local.plusDays(1).atStartOfDay(zone).toInstant()
            val steps = sumSteps(client, start, end)
            out[day] = steps
            if (steps > 0) SlStore.putString(PREFIX_STEPS + day, steps.toString())
        }
        markSynced()
        return ReadResult(true, out)
    }

    private suspend fun sumCalories(client: HealthConnectClient, start: Instant, end: Instant): Long {
        var total = 0.0
        var token: String? = null
        var pages = 0
        while (pages < 50) {
            val req = ReadRecordsRequest(
                recordType = ActiveCaloriesBurnedRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                ascendingOrder = true,
                pageSize = 1000,
                pageToken = token,
            )
            val resp = try {
                client.readRecords(req)
            } catch (e: Throwable) {
                break
            }
            for (rec in resp.records) {
                val v = try {
                    rec.energy.inKilocalories
                } catch (e: Throwable) {
                    0.0
                }
                if (v > 0) total += v
            }
            token = resp.pageToken
            pages++
            if (token.isNullOrEmpty()) break
        }
        return total.roundToLong()
    }

    private suspend fun sumSteps(client: HealthConnectClient, start: Instant, end: Instant): Long {
        var total = 0L
        var token: String? = null
        var pages = 0
        while (pages < 50) {
            val req = ReadRecordsRequest(
                recordType = StepsRecord::class,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                ascendingOrder = true,
                pageSize = 1000,
                pageToken = token,
            )
            val resp = try {
                client.readRecords(req)
            } catch (e: Throwable) {
                break
            }
            for (rec in resp.records) {
                if (rec.count > 0) total += rec.count
            }
            token = resp.pageToken
            pages++
            if (token.isNullOrEmpty()) break
        }
        return total
    }

    // ---------------------------------------------------------------- 同步

    /**
     * 同步最近 days 天：先读活跃消耗，消耗为空的天再读步数并用体重折算。
     * 阻塞版（勿在主线程调用）。
     */
    @JvmOverloads
    fun sync(context: Context, days: Int = 30, weightKg: Double? = null): SyncResult {
        if (!syncing.compareAndSet(false, true)) return SyncResult(false, false, 0, reason = "busy")
        return try {
            runBlocking(Dispatchers.IO) { syncInternal(context.applicationContext, days, weightKg) }
        } catch (e: Throwable) {
            SyncResult(false, false, 0, reason = e.message ?: "error")
        } finally {
            syncing.set(false)
        }
    }

    @JvmOverloads
    fun syncAsync(
        context: Context,
        days: Int = 30,
        weightKg: Double? = null,
        callback: ((SyncResult) -> Unit)? = null,
    ) {
        val app = context.applicationContext
        if (!syncing.compareAndSet(false, true)) {
            callback?.let { cb -> main.post { cb(SyncResult(false, false, 0, reason = "busy")) } }
            return
        }
        ioScope.launch {
            val r = try {
                syncInternal(app, days, weightKg)
            } catch (e: Throwable) {
                SyncResult(false, false, 0, reason = e.message ?: "error")
            } finally {
                syncing.set(false)
            }
            callback?.let { cb -> main.post { cb(r) } }
        }
    }

    private suspend fun syncInternal(context: Context, days: Int, weightKg: Double?): SyncResult {
        if (!enabled()) return SyncResult(false, false, 0, reason = "disabled")
        val st = status(context)
        if (!st.available) return SyncResult(false, false, 0, reason = st.reason)
        val dates = lastDays(days)
        if (dates.isEmpty()) return SyncResult(false, false, 0, reason = "no_dates")

        val kcalRes = readCaloriesInternal(context, dates)
        if (!kcalRes.authorized) return SyncResult(false, false, 0, reason = "unauthorized")

        val needSteps = dates.filter { (kcalRes.values[it] ?: 0L) <= 0L }
        val stepsMap = HashMap<String, Long>()
        if (needSteps.isNotEmpty()) {
            val sr = readStepsInternal(context, needSteps)
            if (sr.authorized) stepsMap.putAll(sr.values)
        }

        val kg = weightKg ?: curWeight()
        var nKcal = 0
        var nSteps = 0
        for (day in dates) {
            var k = kcalRes.values[day] ?: 0L
            val s = stepsMap[day] ?: 0L
            if (s > 0) {
                SlStore.putString(PREFIX_STEPS + day, s.toString())
                nSteps++
            }
            if (k <= 0 && s > 0) {
                k = SlCalc.stepsToKcal(s, kg).roundToLong()
            }
            if (k > 0) {
                SlStore.putString(PREFIX_BURN + day, k.toString())
                nKcal++
            }
        }
        markSynced()
        SlStore.putString(KEY_ENABLED, "1")
        return SyncResult(true, true, nKcal, nSteps)
    }

    private fun markSynced() {
        val now = System.currentTimeMillis()
        SlStore.putString(KEY_LAST_SYNC, now.toString())
        SlStore.putString(KEY_SYNC_AT, TIME_FMT.format(java.time.LocalDateTime.now()))
    }

    // ---------------------------------------------------------------- 读取辅助

    fun enabled(): Boolean = SlStore.getString(KEY_ENABLED, "1") != "0"

    fun setEnabled(value: Boolean) {
        SlStore.putString(KEY_ENABLED, if (value) "1" else "0")
    }

    fun lastSync(): Long = SlStore.getString(KEY_LAST_SYNC, "0").toLongOrNull() ?: 0L

    fun syncAt(): String = SlStore.getString(KEY_SYNC_AT, "")

    /** 某天最终用于抵扣的热量：本地训练估算 vs Health Connect，取较大者。 */
    fun burnFor(day: String): Int {
        val local = SlStore.getString("sl.burn.$day", "0").toDoubleOrNull() ?: 0.0
        val hc = if (enabled()) {
            SlStore.getString(PREFIX_BURN + day, "0").toDoubleOrNull() ?: 0.0
        } else 0.0
        return max(local, hc).roundToLong().toInt()
    }

    fun stepsFor(day: String): Long =
        SlStore.getString(PREFIX_STEPS + day, "0").toLongOrNull() ?: 0L

    /** 最近 n 天的日期键（本地时区，升序）。 */
    fun lastDays(n: Int): List<String> {
        val count = n.coerceIn(1, MAX_DAYS)
        val today = LocalDate.now()
        return (count - 1 downTo 0).map { today.minusDays(it.toLong()).toString() }
    }

    /** 当前体重（kg）：取 sl.weight.v1 最近一条，没有则 60。 */
    fun curWeight(): Double {
        return try {
            val arr = JSONArray(SlStore.getString(KEY_WEIGHT, "[]"))
            var bestDay = ""
            var bestKg = 0.0
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val d = o.optString("d", "")
                val kg = o.optDouble("kg", 0.0)
                if (d.isNotEmpty() && kg > 0 && d >= bestDay) {
                    bestDay = d
                    bestKg = kg
                }
            }
            if (bestKg > 0) bestKg else DEFAULT_WEIGHT_KG
        } catch (e: Throwable) {
            DEFAULT_WEIGHT_KG
        }
    }

    /** 步数 → 消耗 kcal：0.00057 × 体重(kg) × 步数，四舍五入。 */
    fun kcalFromSteps(steps: Long, weightKg: Double = curWeight()): Long =
        SlCalc.stepsToKcal(steps, weightKg).roundToLong()

    private fun sanitizeDates(dates: List<String>): List<String> {
        val out = ArrayList<String>(dates.size)
        for (d in dates) {
            val s = d.trim()
            if (!DATE_RE.matches(s)) continue
            if (!out.contains(s)) out.add(s)
            if (out.size >= MAX_DAYS) break
        }
        return out
    }
}
