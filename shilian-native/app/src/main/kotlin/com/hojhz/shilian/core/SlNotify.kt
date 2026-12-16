package com.hojhz.shilian.core

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * 食练 · 本地提醒（AlarmManager + BroadcastReceiver + NotificationManager）。
 *
 * 设置键 sl.remind.v1（与旧版 web 的 remind 页面同一套结构）：
 *   { master, followed, quiet:{from:{h,m},to:{h,m}},
 *     items:{ lunch:{on,h,m,win,days[]}, dinner:..., train:..., weight:..., weekly:... } }
 * days 沿用 JS 约定：0=周日 … 6=周六。
 *
 * 每条提醒按「星期 + 时:分」重复：AlarmManager 没有按星期重复的 API，
 * 这里为每个 (item, weekday) 各排一个一次性精确闹钟，触发后由接收器重排下一次。
 * 静音时段内的时间按旧版 shiftOut 顺延到静音结束时刻。
 */
object SlNotify {

    const val KEY = "sl.remind.v1"
    const val KEY_SYNCED = "sl.notify.synced"
    const val CHANNEL_ID = "shilian-remind"
    const val CHANNEL_NAME = "食练提醒"
    const val CHANNEL_DESC = "饭点、训练、称重的本地提醒"

    const val ACTION_FIRE = "com.hojhz.shilian.action.REMIND_FIRE"
    const val EXTRA_ID = "id"
    const val EXTRA_ITEM = "item"
    const val EXTRA_WEEKDAY = "weekday"
    const val EXTRA_PAGE = "page"

    /** 点击通知后打开的页面标识（intent extra "page"）。 */
    const val PAGE_MEAL_ADD = "meal-add"
    const val PAGE_TRAIN_PLAN = "train-plan"
    const val PAGE_DATA_TREND = "data-trend"

    val ORDER = arrayOf("lunch", "dinner", "train", "weight", "weekly")

    private const val RESYNC_INTERVAL_MS = 6L * 60 * 60 * 1000
    private const val NOW_ID_MIN = 900
    private const val NOW_ID_MAX = 998

    private val executor = Executors.newSingleThreadExecutor()
    private val nowIdSeq = AtomicInteger(NOW_ID_MIN - 1)

    data class Quiet(val fromH: Int, val fromM: Int, val toH: Int, val toM: Int)

    data class Item(
        val key: String,
        val on: Boolean,
        val h: Int,
        val m: Int,
        val win: Int,
        val days: Set<Int>,
    )

    data class RemindSettings(
        val master: Boolean,
        val followed: Boolean,
        val quiet: Quiet,
        val items: Map<String, Item>,
    )

    private val BODY: Map<String, Pair<String, String>> = mapOf(
        "lunch" to ("该记午餐了" to "还没记午餐，点开就能填。"),
        "dinner" to ("该记晚餐了" to "今天晚餐还没记，趁记得清楚补上。"),
        "train" to ("该练了" to "今天的训练已经排好，组数和重量都在。"),
        "weight" to ("称个重" to "早上空腹称一次，看趋势不看单天。"),
        "weekly" to ("这周的一报" to "上周的热量、训练、体重变化都在数据页。"),
    )

    // ---------------------------------------------------------------- 设置

    private fun defaults(): RemindSettings {
        val quiet = Quiet(22, 0, 7, 0)
        val items = LinkedHashMap<String, Item>()
        items["lunch"] = Item("lunch", true, 12, 0, 30, setOf(1, 2, 3, 4, 5))
        items["dinner"] = Item("dinner", true, 18, 30, 30, setOf(1, 2, 3, 4, 5, 6, 0))
        items["train"] = Item("train", true, 19, 30, 0, setOf(1, 3, 5))
        items["weight"] = Item("weight", false, 7, 30, 0, setOf(1, 4))
        items["weekly"] = Item("weekly", true, 20, 0, 0, setOf(0))
        return RemindSettings(true, false, quiet, items)
    }

    /** 读取设置并按旧版 DEF 合并缺省字段。 */
    fun read(): RemindSettings {
        val def = defaults()
        val raw: JSONObject = SlStore.getJson(KEY) ?: return def

        val master = if (raw.has("master")) raw.optBoolean("master", true) else def.master
        val followed = raw.optBoolean("followed", false)

        var quiet = def.quiet
        val q = raw.optJSONObject("quiet")
        if (q != null) {
            val f = q.optJSONObject("from")
            val t = q.optJSONObject("to")
            if (f != null && t != null) {
                quiet = Quiet(
                    fromH = f.optInt("h", 22).coerceIn(0, 23),
                    fromM = f.optInt("m", 0).coerceIn(0, 59),
                    toH = t.optInt("h", 7).coerceIn(0, 23),
                    toM = t.optInt("m", 0).coerceIn(0, 59),
                )
            }
        }

        val items = LinkedHashMap<String, Item>()
        val rItems = raw.optJSONObject("items")
        for (k in ORDER) {
            val d = def.items[k]!!
            val r = rItems?.optJSONObject(k)
            if (r == null) {
                items[k] = d
                continue
            }
            val days = HashSet<Int>()
            val arr = r.optJSONArray("days")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val wd = arr.optInt(i, -1)
                    if (wd in 0..6) days.add(wd)
                }
            } else {
                days.addAll(d.days)
            }
            items[k] = Item(
                key = k,
                on = r.optBoolean("on", d.on),
                h = r.optInt("h", d.h).coerceIn(0, 23),
                m = r.optInt("m", d.m).coerceIn(0, 59),
                win = r.optInt("win", d.win),
                days = days,
            )
        }
        return RemindSettings(master, followed, quiet, items)
    }

    /** 静音时段内 → 顺延到结束时刻（与旧版 sl-notify.js 的 shiftOut 完全一致）。 */
    fun shiftOut(h: Int, m: Int, q: Quiet): Pair<Int, Int> {
        val t = h * 60 + m
        val a = q.fromH * 60 + q.fromM
        val b = q.toH * 60 + q.toM
        val inside = if (a <= b) (t >= a && t < b) else (t >= a || t < b)
        return if (inside) (q.toH to q.toM) else (h to m)
    }

    fun bodyFor(item: String): Pair<String, String> =
        BODY[item] ?: ("食练提醒" to "")

    fun pageFor(item: String): String = when (item) {
        "train" -> PAGE_TRAIN_PLAN
        "weekly", "weight" -> PAGE_DATA_TREND
        else -> PAGE_MEAL_ADD
    }

    /** 与旧版一致的提醒 id：(idx + 1) * 10 + (weekday + 1)，范围 11..57。 */
    fun idFor(item: String, weekday: Int): Int {
        val idx = ORDER.indexOf(item)
        if (idx < 0) return 0
        return (idx + 1) * 10 + (weekday + 1)
    }

    // ---------------------------------------------------------------- 通知渠道 / 权限

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val ch = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
            description = CHANNEL_DESC
            enableVibration(true)
            enableLights(false)
            lockscreenVisibility = android.app.Notification.VISIBILITY_PRIVATE
        }
        nm.createNotificationChannel(ch)
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context.applicationContext,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    /** 申请通知权限（Android 13+）；已授权或低版本直接回调 true。 */
    fun requestPermission(activity: Activity, onResult: ((Boolean) -> Unit)? = null) {
        if (hasPermission(activity)) {
            onResult?.invoke(true)
            return
        }
        val comp = activity as? ComponentActivity
        if (comp == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            onResult?.invoke(false)
            return
        }
        val reg = comp.activityResultRegistry
        val key = "sl.notify.perm." + System.currentTimeMillis()
        try {
            val launcher = reg.register(
                key,
                ActivityResultContracts.RequestPermission(),
                ActivityResultCallback<Boolean> { granted ->
                    onResult?.invoke(granted)
                },
            )
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } catch (e: Throwable) {
            onResult?.invoke(false)
        }
    }

    // ---------------------------------------------------------------- 精确闹钟

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        return try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
            am.canScheduleExactAlarms()
        } catch (e: Throwable) {
            false
        }
    }

    /** 打开「闹钟和提醒」精确闹钟授权页（Android 12+）。 */
    fun openExactAlarmSettings(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return false
        return try {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + context.packageName))
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (e: Throwable) {
            false
        }
    }

    private fun alarmIntent(context: Context, id: Int, item: String, weekday: Int): Intent =
        Intent(context, SlNotifyReceiver::class.java).apply {
            action = ACTION_FIRE
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_ITEM, item)
            putExtra(EXTRA_WEEKDAY, weekday)
        }

    private fun setAlarm(context: Context, id: Int, triggerAt: Long, item: String, weekday: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            context,
            id,
            alarmIntent(context, id, item, weekday),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val exact = canScheduleExact(context)
        try {
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            }
        } catch (e: SecurityException) {
            try {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
            } catch (e2: Throwable) {
                // ignore
            }
        } catch (e: Throwable) {
            // ignore
        }
    }

    /** 下一次匹配「星期 + 时:分」的绝对时间（毫秒）；若今天该时刻已过则顺延到下周。 */
    fun nextOccurrence(weekday: Int, h: Int, m: Int, now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = now
        cal.set(Calendar.HOUR_OF_DAY, h)
        cal.set(Calendar.MINUTE, m)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        // Calendar.DAY_OF_WEEK: 1=周日 … 7=周六；JS weekday: 0=周日 … 6=周六
        val calWeekday = cal.get(Calendar.DAY_OF_WEEK) - 1
        val delta = (weekday - calWeekday + 7) % 7
        if (delta > 0) cal.add(Calendar.DAY_OF_YEAR, delta)
        if (cal.timeInMillis <= now) cal.add(Calendar.DAY_OF_YEAR, 7)
        return cal.timeInMillis
    }

    // ---------------------------------------------------------------- 排程

    /**
     * 按当前设置重排全部提醒（先撤后排，幂等）。
     * @return 排入的闹钟条数
     */
    fun sync(context: Context): Int {
        val app = context.applicationContext
        ensureChannel(app)
        val n = scheduleNext(app)
        SlStore.putString(KEY_SYNCED, System.currentTimeMillis().toString())
        return n
    }

    /** 排下一次的全部提醒；master 关闭时只撤不排。返回条数。 */
    fun scheduleNext(context: Context): Int {
        val app = context.applicationContext
        ensureChannel(app)
        cancelAll(app)
        val s = read()
        if (!s.master) return 0
        var n = 0
        ORDER.forEachIndexed { idx, key ->
            val it = s.items[key] ?: return@forEachIndexed
            if (!it.on || it.days.isEmpty()) return@forEachIndexed
            val (h, m) = shiftOut(it.h, it.m, s.quiet)
            for (wd in it.days) {
                val id = (idx + 1) * 10 + (wd + 1)
                val at = nextOccurrence(wd, h, m)
                setAlarm(app, id, at, key, wd)
                n++
            }
        }
        return n
    }

    /** 撤销全部已排闹钟。 */
    fun cancelAll(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (idx in ORDER.indices) {
            for (wd in 0..6) {
                val id = (idx + 1) * 10 + (wd + 1)
                val intent = Intent(app, SlNotifyReceiver::class.java).apply { action = ACTION_FIRE }
                val pi = PendingIntent.getBroadcast(
                    app,
                    id,
                    intent,
                    PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
                )
                if (pi != null) {
                    try {
                        am.cancel(pi)
                    } catch (e: Throwable) {
                        // ignore
                    }
                    pi.cancel()
                }
            }
        }
    }

    /** App 启动时调用：建渠道；距上次同步超过 6 小时则后台重排一次（同旧版行为）。 */
    fun init(context: Context) {
        val app = context.applicationContext
        ensureChannel(app)
        val last = SlStore.getString(KEY_SYNCED, "0").toLongOrNull() ?: 0L
        if (System.currentTimeMillis() - last < RESYNC_INTERVAL_MS) return
        try {
            executor.execute {
                try {
                    sync(app)
                } catch (e: Throwable) {
                    // ignore
                }
            }
        } catch (e: Throwable) {
            // ignore
        }
    }

    // ---------------------------------------------------------------- 立即通知

    private fun nextNowId(): Int {
        while (true) {
            val cur = nowIdSeq.get()
            val next = if (cur >= NOW_ID_MAX) NOW_ID_MIN else cur + 1
            if (nowIdSeq.compareAndSet(cur, next)) return next
        }
    }

    /** 立刻响一条通知（组间休息倒计时等）。id 走 900..998 独立段，不跟周期提醒撞号。 */
    @JvmOverloads
    fun notifyNow(title: String, body: String, page: String? = null): Boolean {
        val ctx = appContext() ?: return false
        return notifyNow(ctx, title, body, page)
    }

    @JvmOverloads
    fun notifyNow(context: Context, title: String, body: String, page: String? = null): Boolean {
        return post(context.applicationContext, nextNowId(), title, body, page)
    }

    /** 发一条通知；无权限或失败返回 false。 */
    internal fun post(context: Context, id: Int, title: String, body: String, page: String?): Boolean {
        val app = context.applicationContext
        ensureChannel(app)
        if (!hasPermission(app)) return false
        val intent = Intent(app, com.hojhz.shilian.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (!page.isNullOrEmpty()) putExtra(EXTRA_PAGE, page)
        }
        val pi = PendingIntent.getActivity(
            app,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(app, CHANNEL_ID)
            .setSmallIcon(com.hojhz.shilian.R.drawable.ic_stat_remind)
            .setContentTitle(title.ifBlank { "食练" })
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setColor(0xFF18181B.toInt())
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        return try {
            NotificationManagerCompat.from(app).notify(id, n)
            true
        } catch (e: Throwable) {
            false
        }
    }

    private fun appContext(): Context? = try {
        com.hojhz.shilian.App.instance
    } catch (e: Throwable) {
        null
    }
}
