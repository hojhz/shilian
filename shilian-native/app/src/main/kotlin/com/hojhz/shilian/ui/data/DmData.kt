package com.hojhz.shilian.ui.data

import android.content.Context
import com.hojhz.shilian.core.SlHealth
import com.hojhz.shilian.core.SlNotify
import com.hojhz.shilian.core.SlStore
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.data.SlPlan
import com.hojhz.shilian.data.SlTrain
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 数据 / 我的 两个 tab 及其子页的读写门面。
 *
 * 数据层直接复用并行的饮食/训练模块（SlData / SlTrain / SlPlan / SlHealth / SlNotify），
 * 这里只补三件事：
 *   1. 单位偏好 sl.pref.v1 的显示换算（存储永远是 kg / kcal）；
 *   2. 旧版 profile 字段（kg0 / target / weekly / tpl）的兼容读写；
 *   3. 导出 CSV / JSON 备份恢复 / 清空记录。
 */
object DmData {

    const val K_MEAL = SlData.K_MEAL
    const val K_WT = SlData.K_WT
    const val K_GOAL = SlData.K_GOAL
    const val K_PROF = SlData.K_PROF
    const val K_GIRTH = SlData.K_GIRTH
    const val K_SESS = SlTrain.K
    const val K_PREF = "sl.pref.v1"
    const val K_REMIND = SlNotify.KEY
    const val K_CUSTOM_FOOD = SlData.K_CUSTOM_FOOD
    const val K_SEARCH_CACHE = SlData.K_SEARCH_CACHE
    const val K_BASKET = SlData.K_BASKET
    const val K_SEED = SlData.K_SEED
    const val K_MIG = SlData.K_MIG
    const val K_HC_ENABLED = SlHealth.KEY_ENABLED
    const val K_BACKUP_AT = "sl.backup.at"

    // ===================== 日期 / 数字小工具 =====================

    fun today(): String = SlData.today()

    fun addDays(k: String, n: Int): String = SlData.addDays(k, n)

    /** "2026-12-15" → "12/15" */
    fun d2(k: String): String = if (k.length >= 10) k.substring(5, 10).replace('-', '/') else k

    /** "2026-12-15" → "12 月 15 日" */
    fun md(k: String): String {
        if (k.length < 10) return k
        val m = k.substring(5, 7).toIntOrNull() ?: return k
        val d = k.substring(8, 10).toIntOrNull() ?: return k
        return "$m 月 $d 日"
    }

    /** "2026-12-15" → "2026 年 12 月 15 日" */
    fun cn(k: String): String {
        if (k.length < 10) return k
        val y = k.substring(0, 4).toIntOrNull() ?: return k
        val m = k.substring(5, 7).toIntOrNull() ?: return k
        val d = k.substring(8, 10).toIntOrNull() ?: return k
        return "$y 年 $m 月 $d 日"
    }

    /** 星期几：周一=0 … 周日=6。 */
    fun weekdayMon0(k: String): Int {
        val cal = Calendar.getInstance()
        cal.time = SlData.parseKey(k)
        return (cal.get(Calendar.DAY_OF_WEEK) + 5) % 7
    }

    fun nf(n: Number): String = SlData.nf(n)

    fun fmt1(v: Double): String = String.format(Locale.US, "%.1f", v)
    fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    fun hhmm(ts: Long): String = SimpleDateFormat("HH:mm", Locale.US).format(Date(ts))

    fun dateTime(ts: Long): String =
        SimpleDateFormat("M 月 d 日 HH:mm", Locale.CHINA).format(Date(ts))

    // ===================== 单位偏好 =====================

    data class Pref(
        val system: String = "metric",
        val weight: String = "kg",
        val energy: String = "kcal",
        val week: String = "mon",
    )

    fun pref(): Pref {
        val d = Pref()
        val raw = SlStore.getJson(K_PREF) ?: return d
        return Pref(
            system = raw.optString("system", d.system).ifEmpty { d.system },
            weight = raw.optString("weight", d.weight).ifEmpty { d.weight },
            energy = raw.optString("energy", d.energy).ifEmpty { d.energy },
            week = raw.optString("week", d.week).ifEmpty { d.week },
        )
    }

    fun savePref(p: Pref) {
        SlStore.putJson(
            K_PREF,
            JSONObject()
                .put("system", p.system)
                .put("weight", p.weight)
                .put("energy", p.energy)
                .put("week", p.week)
        )
    }

    fun wu(p: Pref = pref()): String = when (p.weight) {
        "lb" -> "lb"
        "jin" -> "斤"
        else -> "kg"
    }

    fun w(kg: Double, p: Pref = pref()): String = when (p.weight) {
        "lb" -> fmt2(kg * 2.20462)
        "jin" -> fmt2(kg * 2.0)
        else -> fmt2(kg)
    }

    fun wf(kg: Double, p: Pref = pref()): String = w(kg, p) + " " + wu(p)

    fun toKg(v: Double, p: Pref = pref()): Double = when (p.weight) {
        "lb" -> v / 2.20462
        "jin" -> v / 2.0
        else -> v
    }

    fun gu(p: Pref = pref()): String = if (p.system == "imperial") "in" else "cm"

    fun g(cm: Double, p: Pref = pref()): String =
        if (p.system == "imperial") fmt1(cm / 2.54) else fmt1(cm)

    fun gf(cm: Double, p: Pref = pref()): String = g(cm, p) + " " + gu(p)

    fun toCm(v: Double, p: Pref = pref()): Double = if (p.system == "imperial") v * 2.54 else v

    fun ku(p: Pref = pref()): String = if (p.energy == "kj") "kJ" else "kcal"

    fun k(kcal: Number, p: Pref = pref()): String {
        val v = kcal.toDouble()
        return if (p.energy == "kj") nf((v * 4.184).roundToLong()) else nf(v.roundToInt())
    }

    fun kf(kcal: Number, p: Pref = pref()): String = k(kcal, p) + " " + ku(p)

    fun kcalFactor(p: Pref): Double = if (p.energy == "kj") 4.184 else 1.0

    fun systemLabel(p: Pref): String = if (p.system == "imperial") "英制" else "公制"
    fun energyLabel(p: Pref): String = if (p.energy == "kj") "千焦" else "千卡"
    fun weekLabel(p: Pref): String = if (p.week == "sun") "周日起" else "周一开头"
    fun prefSummary(p: Pref = pref()): String = "${systemLabel(p)} · ${energyLabel(p)} · ${weekLabel(p)}"

    // ===================== 档案 =====================

    data class Profile(
        val name: String = "",
        val sex: String = "m",
        val age: Int = 20,
        val h: Double = 175.0,
        val kg0: Double = 0.0,
        val target: Double = 0.0,
        val weekly: Double = 0.5,
        val act: Int = 1,
        val tpl: String = "ppl3",
        val start: String = "",
        val done: Int = 0,
    )

    fun profile(): Profile {
        val p = SlData.profile()
        val raw = SlStore.getJson(K_PROF)
        val kg0 = raw?.optDouble("kg0", 0.0)?.takeIf { it > 0 } ?: p.w
        val target = raw?.optDouble("target", 0.0)?.takeIf { it > 0 } ?: p.goalW
        val weekly = raw?.optDouble("weekly", 0.5) ?: 0.5
        val act = raw?.optInt("act", p.act.toInt()) ?: p.act.toInt()
        val tpl = raw?.optString("tpl", "ppl3")?.ifEmpty { "ppl3" } ?: "ppl3"
        return Profile(
            name = p.name,
            sex = p.sex,
            age = p.age,
            h = p.h,
            kg0 = kg0,
            target = target,
            weekly = weekly,
            act = act.coerceIn(0, 3),
            tpl = tpl,
            start = p.start,
            done = p.done,
        )
    }

    /** 合并式更新档案；同时写旧版字段（kg0/target/weekly/tpl）和新版字段（w/goalW）。 */
    fun updateProfile(
        name: String? = null,
        sex: String? = null,
        age: Int? = null,
        h: Double? = null,
        kg0: Double? = null,
        target: Double? = null,
        weekly: Double? = null,
        act: Int? = null,
        tpl: String? = null,
        start: String? = null,
        done: Boolean? = null,
    ) {
        val o = SlStore.getJson(K_PROF) ?: JSONObject()
        if (name != null) o.put("name", name)
        if (sex != null) o.put("sex", sex)
        if (age != null) o.put("age", age)
        if (h != null) o.put("h", h)
        if (kg0 != null) {
            o.put("kg0", kg0)
            o.put("w", kg0)
        }
        if (target != null) {
            o.put("target", target)
            o.put("goalW", target)
        }
        if (weekly != null) o.put("weekly", weekly)
        if (act != null) o.put("act", act)
        if (tpl != null) o.put("tpl", tpl)
        if (start != null) o.put("start", start)
        if (done != null) o.put("done", if (done) 1 else 0)
        SlStore.putJson(K_PROF, o)
    }

    fun dayIndex(): Int = SlData.dayIndex()

    fun weekIndex(): Int = SlData.weekIndex()

    // ===================== 体重 / 围度 =====================

    fun weights(): List<SlData.Weight> = SlData.weights()

    fun lastWeight(): SlData.Weight? = SlData.lastWeight()

    fun weightSeries(n: Int = 30): List<SlData.Weight> = SlData.weightSeries(n)

    fun addWeight(kg: Double, d: String = today()): SlData.Weight? = SlData.addWeight(kg, d)

    fun girthLatest(): List<SlData.GirthRow> = SlData.girthLatest()

    fun girths(part: String): List<SlData.Girth> = SlData.girths(part)

    fun addGirth(part: String, cm: Double, d: String = today()): SlData.Girth? = SlData.addGirth(part, cm, d)

    fun girthPart(id: String): SlData.GirthPart? = SlData.girthPart(id)

    /** 目标（委托 SlData.goal）；其他模块若需要 setGoal 也用 SlData.setGoal */
    fun goal(): SlData.Goal = SlData.goal()

    // ===================== 饮食 =====================

    fun allMeals(): Map<String, List<SlData.Meal>> = SlData.allMeals()

    fun dayKcalMap(): Map<String, Int> =
        SlData.allMeals().mapValues { (_, list) -> list.sumOf { it.kcal } }

    fun mealCountMap(): Map<String, Int> =
        SlData.allMeals().mapValues { (_, list) -> list.size }

    // ===================== 训练 =====================

    data class TrainStat(
        val n: Int = 0,
        val sets: Int = 0,
        val vol: Long = 0L,
        val burn: Int = 0,
        val minutes: Int = 0,
    )

    fun sessions(): JSONObject = SlTrain.all()

    fun sessionDone(s: JSONObject): Int = SlTrain.totalDone(s)

    fun sessionBurn(s: JSONObject): Int = SlTrain.burn(s)

    fun trainStat(fromKey: String, sessions: JSONObject = SlTrain.all()): TrainStat {
        var n = 0
        var sets = 0
        var vol = 0.0
        var burn = 0
        var minutes = 0
        val keys = sessions.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k < fromKey) continue
            val s = sessions.optJSONObject(k) ?: continue
            val done = SlTrain.totalDone(s)
            if (done <= 0) continue
            n++
            sets += done
            val ex = s.optJSONArray("ex")
            if (ex != null) {
                for (i in 0 until ex.length()) {
                    val e = ex.optJSONObject(i) ?: continue
                    val log = e.optJSONArray("log") ?: continue
                    for (j in 0 until log.length()) {
                        val lg = log.optJSONObject(j) ?: continue
                        vol += lg.optDouble("kg", 0.0) * lg.optInt("reps", 0)
                    }
                }
            }
            burn += SlTrain.burn(s)
            val start = s.optLong("start", 0L)
            if (start > 0) {
                val end = if (s.isNull("end")) System.currentTimeMillis() else s.optLong("end", 0L)
                if (end > start) minutes += Math.round((end - start) / 60000.0).toInt()
            }
        }
        return TrainStat(n, sets, vol.roundToLong(), burn, minutes)
    }

    fun planName(): String = SlPlan.load().nm.ifEmpty { "训练计划" }

    fun planDayCount(): Int = SlPlan.load().days.size.coerceAtLeast(1)

    fun planDayName(wd: Int): String? = SlPlan.load().days.firstOrNull { it.wd == wd }?.nm

    // ===================== 提醒 =====================

    data class RemindItem(
        var on: Boolean,
        var h: Int,
        var m: Int,
        var win: Int,
        var days: MutableList<Int>,
    )

    data class RemindQuiet(var fromH: Int, var fromM: Int, var toH: Int, var toM: Int)

    data class Remind(
        var master: Boolean,
        var followed: Boolean,
        var quiet: RemindQuiet,
        val items: LinkedHashMap<String, RemindItem>,
    )

    val REMIND_NAMES: LinkedHashMap<String, String> = linkedMapOf(
        "lunch" to "午餐记录",
        "dinner" to "晚餐记录",
        "train" to "训练开始",
        "weight" to "称重打卡",
        "weekly" to "每周一报",
    )

    private val REMIND_SHORT: Map<String, String> = mapOf(
        "lunch" to "午餐", "dinner" to "晚餐", "train" to "训练", "weight" to "称重", "weekly" to "周报",
    )

    fun remind(): Remind {
        val s = SlNotify.read()
        val items = LinkedHashMap<String, RemindItem>()
        for (k in SlNotify.ORDER) {
            val it = s.items[k] ?: continue
            items[k] = RemindItem(
                on = it.on, h = it.h, m = it.m, win = it.win,
                days = it.days.sorted().toMutableList(),
            )
        }
        return Remind(
            master = s.master,
            followed = s.followed,
            quiet = RemindQuiet(s.quiet.fromH, s.quiet.fromM, s.quiet.toH, s.quiet.toM),
            items = items,
        )
    }

    fun saveRemind(r: Remind) {
        val root = JSONObject()
        root.put("master", r.master)
        root.put("followed", r.followed)
        root.put(
            "quiet",
            JSONObject()
                .put("from", JSONObject().put("h", r.quiet.fromH).put("m", r.quiet.fromM))
                .put("to", JSONObject().put("h", r.quiet.toH).put("m", r.quiet.toM))
        )
        val items = JSONObject()
        for ((k, it) in r.items) {
            val arr = JSONArray()
            it.days.forEach { d -> arr.put(d) }
            items.put(
                k,
                JSONObject()
                    .put("on", it.on)
                    .put("h", it.h)
                    .put("m", it.m)
                    .put("win", it.win)
                    .put("days", arr)
            )
        }
        root.put("items", items)
        SlStore.putJson(K_REMIND, root)
    }

    fun remindCount(r: Remind): Int =
        if (!r.master) 0 else r.items.values.filter { it.on }.sumOf { it.days.size }

    fun remindSummary(r: Remind): String {
        if (!r.master) return "已关闭"
        val on = ArrayList<String>()
        for (k in SlNotify.ORDER) {
            val it = r.items[k] ?: continue
            if (!it.on) continue
            on.add((REMIND_SHORT[k] ?: k) + " " + String.format(Locale.US, "%02d:%02d", it.h, it.m))
        }
        return if (on.isEmpty()) "都关着" else on.take(3).joinToString(" · ")
    }

    fun dayLabel(days: List<Int>): String {
        val d = days.distinct().sorted()
        if (d.isEmpty()) return "未选"
        if (d.size == 7) return "每天"
        if (d == listOf(1, 2, 3, 4, 5)) return "工作日"
        if (d == listOf(0, 6)) return "周末"
        val names = arrayOf("日", "一", "二", "三", "四", "五", "六")
        return "周" + d.joinToString("") { names[it.coerceIn(0, 6)] }
    }

    fun quietLabel(q: RemindQuiet): String = String.format(
        Locale.US, "%02d:%02d – %02d:%02d", q.fromH, q.fromM, q.toH, q.toM
    )

    // ===================== 备份 / 清空 =====================

    fun backupAgeDays(): Long? {
        val t = SlStore.getString(K_BACKUP_AT, "0").toLongOrNull() ?: 0L
        if (t <= 0L) return null
        return ((System.currentTimeMillis() - t) / 86400000L).coerceAtLeast(0L)
    }

    fun markBackup() {
        SlStore.putString(K_BACKUP_AT, System.currentTimeMillis().toString())
    }

    fun legacyWiped(): Int = SlStore.getJson(K_MIG)?.optInt("wiped", 0) ?: 0

    // ===================== 健康数据（Health Connect） =====================

    fun hcEnabled(): Boolean = SlHealth.enabled()

    fun setHcEnabled(on: Boolean) = SlHealth.setEnabled(on)

    fun hcLastSync(): Long = SlHealth.lastSync()

    fun hcBurnFor(day: String): Int = SlHealth.burnFor(day)

    fun hcStepsFor(day: String): Long = SlHealth.stepsFor(day)

    fun hcLastDays(n: Int): List<String> = SlHealth.lastDays(n)

    fun clearAllRecords() {
        SlData.clearAll()
        SlStore.remove(K_SESS)
        val keys = SlStore.all().keys.toList()
        for (k in keys) {
            if (k.startsWith("sl.burn.") || k.startsWith("sl.steps.hc.") ||
                k == "sl.hc.lastSync" || k == "sl.hc.syncAt" ||
                k == K_BACKUP_AT || k == "sl.notify.synced"
            ) {
                SlStore.remove(k)
            }
        }
    }

    fun backupJSON(): String {
        val data = JSONObject()
        val all = SlStore.all()
        for ((k, v) in all) {
            if (v !is String) continue
            if (k == K_SEARCH_CACHE || k == "sl.food.remote.v1" || k == "sl.exercise.remote.v1") continue
            data.put(k, v)
        }
        return JSONObject()
            .put("app", "食练")
            .put("ver", 4)
            .put("at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date()))
            .put("data", data)
            .toString(2)
    }

    /** 恢复备份（原生 ver 4 整库快照 + 旧版 web 导出 JSON 两种格式）；返回写入的键数。 */
    fun restoreBackup(text: String): Int {
        val o = JSONObject(text)
        val data = o.optJSONObject("data")
        if (data != null) {
            SlStore.all().keys.toList().forEach { SlStore.remove(it) }
            val keys = data.keys()
            var n = 0
            while (keys.hasNext()) {
                val k = keys.next()
                val v = data.opt(k)
                if (v == null || v == JSONObject.NULL) continue
                SlStore.putString(k, if (v is String) v else v.toString())
                n++
            }
            return n
        }

        // 旧版 web 备份：{ profile, goal, meals, weights, girth, customFoods }
        var n = 0
        o.optJSONObject("meals")?.let { SlStore.putString(K_MEAL, it.toString()); n++ }
        o.optJSONArray("weights")?.let { SlStore.putString(K_WT, it.toString()); n++ }
        o.optJSONObject("goal")?.let { SlStore.putString(K_GOAL, it.toString()); n++ }
        o.optJSONObject("girth")?.let { SlStore.putString(K_GIRTH, it.toString()); n++ }
        o.optJSONArray("customFoods")?.let { SlStore.putString(K_CUSTOM_FOOD, it.toString()); n++ }
        val prof = o.optJSONObject("profile")
        if (prof != null) {
            SlStore.putString(K_PROF, prof.toString())
            n++
        } else {
            var st = today()
            val ws = o.optJSONArray("weights")
            if (ws != null && ws.length() > 0) {
                val ds = (0 until ws.length()).mapNotNull { ws.optJSONObject(it)?.optString("d") }
                    .filter { it.isNotEmpty() }
                if (ds.isNotEmpty()) st = ds.minOrNull() ?: st
            }
            updateProfile(start = st, done = true)
            n++
        }
        return n
    }

    // ===================== 导出 =====================

    enum class ExportCat(val title: String, val sub: String) {
        MEAL("饮食记录", "时间 · 餐次 · 食物 · 份量 · 热量 · 三大宏量"),
        TRAIN("训练记录", "日期 · 部位 · 动作 · 组数 · 次数 · 重量"),
        WEIGHT("体重与围度", "日期 · 体重kg · 围度长表（部位/cm）"),
        DAILY("每日汇总", "每天一行：摄入 · 消耗 · 净差 · 达标情况"),
    }

    data class ExportCounts(val meal: Int, val train: Int, val weight: Int, val daily: Int) {
        fun of(cat: ExportCat): Int = when (cat) {
            ExportCat.MEAL -> meal
            ExportCat.TRAIN -> train
            ExportCat.WEIGHT -> weight
            ExportCat.DAILY -> daily
        }
    }

    /** range: 90 / 30 / 0(全部) */
    fun fromKey(range: Int): String =
        if (range <= 0) "0000-00-00" else SlData.addDays(today(), -range + 1)

    fun exportCounts(range: Int): ExportCounts {
        val from = fromKey(range)
        val meals = SlData.allMeals()
        var mealRows = 0
        var dailyRows = 0
        for ((k, list) in meals) {
            if (k < from) continue
            dailyRows++
            for (m in list) mealRows += if (m.items.isNotEmpty()) m.items.size else 1
        }
        var weightRows = SlData.weights().count { it.d >= from }
        for ((_, list) in SlData.girthAll()) weightRows += list.count { it.d >= from }
        var trainRows = 0
        val sess = SlTrain.all()
        val keys = sess.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            if (k < from) continue
            val s = sess.optJSONObject(k) ?: continue
            trainRows += SlTrain.totalDone(s)
        }
        return ExportCounts(mealRows, trainRows, weightRows, dailyRows)
    }

    private fun csvCell(v: Any?): String {
        val s = v?.toString() ?: ""
        return if (s.contains(',') || s.contains('"') || s.contains('\n')) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else s
    }

    private fun csvLine(cols: List<Any?>): String = cols.joinToString(",") { csvCell(it) }

    fun buildCSV(range: Int, cats: Set<ExportCat>): String {
        val from = fromKey(range)
        val out = ArrayList<String>()

        if (ExportCat.MEAL in cats) {
            out.add(csvLine(listOf("日期", "时间", "餐次", "记录", "食物", "份量g", "热量kcal", "蛋白g", "碳水g", "脂肪g")))
            val meals = SlData.allMeals()
            meals.keys.sorted().forEach { k ->
                if (k < from) return@forEach
                (meals[k] ?: emptyList()).sortedBy { it.time }.forEach { m ->
                    val items: List<SlData.Item?> = if (m.items.isNotEmpty()) m.items else listOf(null)
                    items.forEach { it ->
                        out.add(
                            csvLine(
                                listOf(
                                    k, m.time, SlData.grpName(m.grp), m.nm,
                                    it?.nm ?: "", it?.g ?: "",
                                    it?.kcal ?: m.kcal, it?.p ?: m.p, it?.c ?: m.c, it?.f ?: m.f
                                )
                            )
                        )
                    }
                }
            }
            out.add("")
        }

        if (ExportCat.WEIGHT in cats) {
            out.add(csvLine(listOf("日期", "体重kg")))
            SlData.weights().forEach { w -> if (w.d >= from) out.add(csvLine(listOf(w.d, w.kg))) }
            out.add("")
            val rows = ArrayList<List<Any>>()
            for (p in SlData.GIRTH_PARTS) {
                for (x in SlData.girths(p.id)) {
                    if (x.d >= from) rows.add(listOf(x.d, p.nm, x.cm))
                }
            }
            if (rows.isNotEmpty()) {
                out.add(csvLine(listOf("日期", "部位", "围度cm")))
                rows.forEach { out.add(csvLine(it)) }
                out.add("")
            }
        }

        if (ExportCat.TRAIN in cats) {
            out.add(csvLine(listOf("日期", "训练日", "动作", "组号", "重量kg", "次数", "目标组数", "目标次数", "目标kg", "完成时间")))
            val sess = SlTrain.all()
            sess.keys().asSequence().toList().sorted().forEach { k ->
                if (k < from) return@forEach
                val s = sess.optJSONObject(k) ?: return@forEach
                val exArr = s.optJSONArray("ex") ?: return@forEach
                for (i in 0 until exArr.length()) {
                    val ex = exArr.optJSONObject(i) ?: continue
                    val nm = SlPlan.ex(ex.optString("id")).nm
                    val target = ex.optJSONObject("target")
                    val log = ex.optJSONArray("log") ?: continue
                    for (j in 0 until log.length()) {
                        val lg = log.optJSONObject(j) ?: continue
                        val at = if (lg.optLong("at", 0L) > 0) hhmm(lg.optLong("at", 0L)) else ""
                        out.add(
                            csvLine(
                                listOf(
                                    k, s.optString("nm"), nm, j + 1,
                                    lg.optDouble("kg", 0.0), lg.optInt("reps", 0),
                                    target?.optInt("sets", 0) ?: "",
                                    target?.optInt("reps", 0) ?: "",
                                    target?.optDouble("kg", 0.0) ?: "",
                                    at,
                                )
                            )
                        )
                    }
                }
            }
            out.add("")
        }

        if (ExportCat.DAILY in cats) {
            out.add(csvLine(listOf("日期", "摄入kcal", "蛋白g", "碳水g", "脂肪g", "目标kcal", "差额", "运动消耗kcal")))
            val g = SlData.goal()
            val meals = SlData.allMeals()
            meals.keys.sorted().forEach { k ->
                if (k < from) return@forEach
                val s = SlData.daySum(k)
                if (s.total.kcal <= 0) return@forEach
                out.add(
                    csvLine(
                        listOf(
                            k, s.total.kcal, s.total.p, s.total.c, s.total.f,
                            g.kcal, s.total.kcal - g.kcal, SlHealth.burnFor(k)
                        )
                    )
                )
            }
            out.add("")
        }

        return "\ufeff" + out.joinToString("\r\n")
    }

    fun appVersion(context: Context): String = try {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0.6.0"
    } catch (_: Exception) {
        "0.6.0"
    }
}
