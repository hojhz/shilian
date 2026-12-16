package com.hojhz.shilian.data

import com.hojhz.shilian.core.SlCalc
import com.hojhz.shilian.core.SlStore
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 食练 · 训练会话数据层（1:1 对齐旧版 shilian-app/web/sl-train.js 的 SLT）。
 *
 * 存储：
 *   sl.sess.v1 = { "YYYY-MM-DD": { d, nm, start, end, ex:[ { id, target:{sets,reps,kg}, log:[{kg,reps,at}] } ] } }
 *   sl.burn.<日期> = 当天训练消耗（kcal，字符串）
 *
 * 只有「真练了的组」才计入消耗：一组按 130 秒算，系数与 SlPlan.kcal 一致。
 */
object SlTrain {

    const val K = "sl.sess.v1"

    private const val K_PROF = "sl.profile.v1"
    private const val SECONDS_PER_SET = 130

    data class WeekStat(val n: Int, val sets: Int, val burn: Int, val minutes: Int)

    data class Last(val k: String, val kg: Double, val reps: Int)

    // ===================== 日期小工具（周一=0） =====================

    fun today(): String = LocalDate.now().toString()

    fun parseKey(k: String): LocalDate? = try {
        LocalDate.parse(k)
    } catch (_: Exception) {
        null
    }

    fun addDays(k: String, n: Long): String = (parseKey(k) ?: LocalDate.now()).plusDays(n).toString()

    /** 星期几：周一=0 … 周日=6。 */
    fun wdOf(k: String): Int = (parseKey(k) ?: LocalDate.now()).dayOfWeek.value - 1

    /** 该日期所在周的周一。 */
    fun weekStart(k: String): String {
        val d = parseKey(k) ?: LocalDate.now()
        return d.minusDays((d.dayOfWeek.value - 1).toLong()).toString()
    }

    /** 从档案 start（首次打开 App 那天）起第几周，第 1 周 = 前 7 天。 */
    fun weekIndex(): Int {
        val start = SlStore.getJson(K_PROF)?.optString("start", "").orEmpty()
        val s = parseKey(start) ?: return 1
        val t = parseKey(today()) ?: return 1
        val dayIdx = max(1, java.time.temporal.ChronoUnit.DAYS.between(s, t).toInt() + 1)
        return max(1, (dayIdx - 1) / 7 + 1)
    }

    // ===================== 会话读写 =====================

    fun all(): JSONObject = SlStore.getJson(K) ?: JSONObject()

    private fun saveAll(o: JSONObject) {
        SlStore.putJson(K, o)
    }

    fun get(k: String = today()): JSONObject? = all().optJSONObject(k)

    fun put(k: String, s: JSONObject) {
        val o = all()
        o.put(k, s)
        saveAll(o)
    }

    fun drop(k: String) {
        val o = all()
        o.remove(k)
        saveAll(o)
    }

    fun exArr(s: JSONObject): JSONArray = s.optJSONArray("ex") ?: JSONArray()

    /** 开一次训练；同一天同一个训练日已存在就返回已有会话。 */
    fun start(dayId: String, k: String = today()): JSONObject? {
        val cur = get(k)
        if (cur != null && cur.optString("d") == dayId) return cur
        // 同一天已经练过别的训练日（有真实组数）：不覆盖，避免把当天已记录的组清掉
        if (cur != null && cur.optString("d") != dayId && totalDone(cur) > 0) return null

        val plan = SlPlan.load()
        val day = plan.days.firstOrNull { it.id == dayId } ?: return null

        val s = JSONObject()
        s.put("d", day.id)
        s.put("nm", day.nm)
        s.put("start", System.currentTimeMillis())
        s.put("end", JSONObject.NULL)
        val arr = JSONArray()
        day.ex.forEach { e ->
            val o = JSONObject()
            o.put("id", e.id)
            o.put("target", JSONObject().put("sets", e.sets).put("reps", e.reps).put("kg", e.kg))
            o.put("log", JSONArray())
            arr.put(o)
        }
        s.put("ex", arr)
        put(k, s)
        return s
    }

    // ===================== 组 =====================

    fun totalTarget(s: JSONObject): Int {
        val arr = exArr(s)
        var n = 0
        for (i in 0 until arr.length()) {
            n += arr.optJSONObject(i)?.optJSONObject("target")?.optInt("sets", 0) ?: 0
        }
        return n
    }

    fun totalDone(s: JSONObject): Int {
        val arr = exArr(s)
        var n = 0
        for (i in 0 until arr.length()) {
            n += arr.optJSONObject(i)?.optJSONArray("log")?.length() ?: 0
        }
        return n
    }

    /** 当前该练第几个动作：第一个没练满的；都练满了就停在最后一个。 */
    fun cursor(s: JSONObject): Int {
        val arr = exArr(s)
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val target = e.optJSONObject("target")?.optInt("sets", 0) ?: 0
            val log = e.optJSONArray("log")?.length() ?: 0
            if (log < target) return i
        }
        return max(0, arr.length() - 1)
    }

    fun addSet(s: JSONObject, i: Int, kg: Double, reps: Int, k: String = today()): JSONObject {
        val arr = exArr(s)
        val e = arr.optJSONObject(i) ?: return s
        val log = e.optJSONArray("log") ?: JSONArray().also { e.put("log", it) }
        log.put(JSONObject().put("kg", kg).put("reps", reps).put("at", System.currentTimeMillis()))
        put(k, s)
        syncBurn(k, s)
        return s
    }

    fun undoSet(s: JSONObject, i: Int, k: String = today()): JSONObject {
        val arr = exArr(s)
        val e = arr.optJSONObject(i) ?: return s
        val log = e.optJSONArray("log") ?: return s
        if (log.length() > 0) log.remove(log.length() - 1)
        put(k, s)
        syncBurn(k, s)
        return s
    }

    // ===================== 消耗 =====================

    /** 和 SlPlan.kcal 同一套系数：一组按 130 秒算，只有真练了的组才计入。 */
    fun burn(s: JSONObject): Int {
        var k = 0.0
        val arr = exArr(s)
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val per = SlPlan.ex(e.optString("id", "")).kcal
            val n = e.optJSONArray("log")?.length() ?: 0
            if (n > 0) k += SlCalc.trainBurn(SECONDS_PER_SET, per) * n
        }
        return k.roundToInt()
    }

    fun syncBurn(k: String = today(), s: JSONObject? = get(k)) {
        if (s != null) {
            SlStore.putString("sl.burn.$k", burn(s).toString())
        } else {
            SlStore.remove("sl.burn.$k")
        }
    }

    // ===================== 结束 / 统计 =====================

    fun finish(s: JSONObject, k: String = today()): JSONObject {
        s.put("end", System.currentTimeMillis())
        put(k, s)
        syncBurn(k, s)
        return s
    }

    /** 统计：from..to（含）之间练了几次、几组、多少消耗、多少分钟。 */
    fun week(fromKey: String, toKey: String): WeekStat {
        val o = all()
        var n = 0
        var sets = 0
        var burnSum = 0
        var minutes = 0
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k < fromKey || k > toKey) continue
            val s = o.optJSONObject(k) ?: continue
            if (!s.has("ex")) continue
            val done = totalDone(s)
            if (done <= 0) continue
            n++
            sets += done
            burnSum += burn(s)
            val start = s.optLong("start", 0L)
            if (start > 0) {
                val end = if (s.isNull("end")) System.currentTimeMillis() else s.optLong("end", 0L)
                minutes += Math.round((end - start) / 60000.0).toInt()
            }
        }
        return WeekStat(n, sets, burnSum, minutes)
    }

    /** 上次练同一个训练日里的同一个动作是什么时候、练到多重 —— 给「上次 / 渐进」提示用。 */
    fun lastOf(dayId: String, exId: String): Last? {
        val o = all()
        val keys = o.keys().asSequence().toList().sortedDescending()
        for (k in keys) {
            val s = o.optJSONObject(k) ?: continue
            if (s.optString("d") != dayId) continue
            val arr = exArr(s)
            for (j in 0 until arr.length()) {
                val e = arr.optJSONObject(j) ?: continue
                if (e.optString("id") != exId) continue
                val log = e.optJSONArray("log") ?: continue
                if (log.length() == 0) continue
                val lg = log.optJSONObject(log.length() - 1) ?: continue
                return Last(k, lg.optDouble("kg", 0.0), lg.optInt("reps", 0))
            }
        }
        return null
    }
}
