package com.hojhz.shilian.data

import android.content.Context
import com.hojhz.shilian.core.SlStore
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * 食练 · 数据层（1:1 迁移旧版 web/sl-data.js 的 SLD 语义）。
 *
 * 存储：全部走 SlStore，键名与旧版 localStorage 完全一致，便于旧版 store.json 迁移与备份互通。
 *   sl.meal.v1          { "YYYY-MM-DD": [ meal ] }
 *   sl.goal.v1          { kcal,p,c,f,weight,weekly,start,act,body:{sex,age,h} }
 *   sl.profile.v1       { name,sex,age,h,w,act,goalW,start,done }
 *   sl.weight.v1        [ {d, kg} ]
 *   sl.girth.v1         { waist:[{d,cm}], chest:[], hip:[], arm:[] }
 *   sl.food.custom.v1   [ {id,nm,cat,kcal,p,c,f,g,source} ]
 *   sl.basket.v1        { grp, date, id, time, items:[item], photo }
 *   sl.seed.v1          "1"
 *   sl.migr.v1          { at, wiped }
 *
 * meal = { id, grp, time, nm, items:[{fid,nm,g,kcal,p,c,f}], kcal, p, c, f, g, note, photo }
 */
object SlData {

    const val K_MEAL = "sl.meal.v1"
    const val K_WT = "sl.weight.v1"
    const val K_GOAL = "sl.goal.v1"
    const val K_SEED = "sl.seed.v1"
    const val K_PROF = "sl.profile.v1"
    const val K_CUSTOM_FOOD = "sl.food.custom.v1"
    const val K_BASKET = "sl.basket.v1"
    const val K_GIRTH = "sl.girth.v1"
    const val K_MIG = "sl.migr.v1"
    const val K_REMOTE_FOOD = "sl.food.remote.v1"
    const val K_SEARCH_CACHE = "sl.food.searchcache.v1"

    val GRPS = listOf("breakfast", "lunch", "snack", "dinner")
    val GRP_NAMES = mapOf("breakfast" to "早餐", "lunch" to "午餐", "snack" to "加餐", "dinner" to "晚餐")

    val GIRTH_PARTS = listOf(
        GirthPart("waist", "腰围", "肚脐水平一圈"),
        GirthPart("chest", "胸围", "乳头水平一圈"),
        GirthPart("hip", "臀围", "臀部最粗处"),
        GirthPart("arm", "臂围", "上臂放松最粗处"),
    )

    // ===================== 数据结构 =====================

    data class GirthPart(val id: String, val nm: String, val hint: String)

    data class Item(
        val fid: String,
        val nm: String,
        val g: Int,
        val kcal: Int,
        val p: Double,
        val c: Double,
        val f: Double,
    )

    data class Meal(
        val id: String,
        val grp: String,
        val time: String,
        val nm: String,
        val items: List<Item>,
        val kcal: Int,
        val p: Double,
        val c: Double,
        val f: Double,
        val g: Int,
        val note: String,
        val photo: String,
    )

    data class Sum(val kcal: Int, val p: Double, val c: Double, val f: Double, val g: Int = 0)

    data class GrpSum(val kcal: Int = 0, val p: Double = 0.0, val c: Double = 0.0, val f: Double = 0.0, val n: Int = 0)

    data class DaySum(val total: Sum, val byGrp: Map<String, GrpSum>, val list: List<Meal>)

    data class Goal(
        val kcal: Int = 1800,
        val p: Double = 120.0,
        val c: Double = 180.0,
        val f: Double = 55.0,
        val weight: Double = 72.0,
        val weekly: Double = 0.5,
        val start: Double = 79.0,
        val act: Double = 1.0,
        val bodySex: String = "m",
        val bodyAge: Int = 20,
        val bodyH: Double = 175.0,
    )

    data class Profile(
        val name: String = "",
        val sex: String = "m",
        val age: Int = 20,
        val h: Double = 175.0,
        val w: Double = 0.0,
        val act: Double = 1.0,
        val goalW: Double = 0.0,
        val start: String = "",
        val done: Int = 0,
    )

    data class Weight(val d: String, val kg: Double)

    data class Girth(val d: String, val cm: Double)

    data class GirthRow(
        val id: String, val nm: String, val hint: String,
        val n: Int, val last: Girth?, val first: Girth?, val diff: Double,
    )

    data class Recent(val food: SlFood.Food, val g: Int, val last: String, val time: String, val nm: String, val kcal: Int)

    data class Basket(
        val grp: String = "",
        val date: String = "",
        val id: String = "",
        val time: String = "",
        val items: List<Item> = emptyList(),
        val photo: String = "",
    )

    // ===================== 小工具 =====================

    fun pad(n: Int): String = if (n < 10) "0$n" else n.toString()

    fun r0(n: Double): Int = n.roundToInt()

    fun r1(n: Double): Double = (n * 10).roundToInt() / 10.0

    private fun parseDouble(v: Any?): Double? = when (v) {
        null, JSONObject.NULL -> null
        is Number -> v.toDouble()
        is String -> v.trim().toDoubleOrNull()
        else -> null
    }

    fun dateKey(d: Date = Date()): String {
        val c = Calendar.getInstance()
        c.time = d
        return "${c.get(Calendar.YEAR)}-${pad(c.get(Calendar.MONTH) + 1)}-${pad(c.get(Calendar.DAY_OF_MONTH))}"
    }

    fun today(): String = dateKey()

    /** 解析 "YYYY-MM-DD" 为当日 0 点 Date；非法返回 null。 */
    fun parseKeyOrNull(k: String): Date? {
        val a = k.split("-")
        if (a.size != 3) return null
        val y = a[0].toIntOrNull() ?: return null
        val m = a[1].toIntOrNull() ?: return null
        val d = a[2].toIntOrNull() ?: return null
        if (m !in 1..12 || d !in 1..31) return null
        val c = Calendar.getInstance()
        c.clear()
        c.set(y, m - 1, d)
        return c.time
    }

    /** 旧版返回 Date（非法时是 Invalid Date）；这里非法返回当前时间，避免调用方 NPE。 */
    fun parseKey(k: String): Date = parseKeyOrNull(k) ?: Date()

    fun addDays(k: String, n: Int): String {
        val c = Calendar.getInstance()
        c.time = parseKey(k)
        c.add(Calendar.DAY_OF_MONTH, n)
        return dateKey(c.time)
    }

    fun nowHM(): String {
        val c = Calendar.getInstance()
        return "${pad(c.get(Calendar.HOUR_OF_DAY))}:${pad(c.get(Calendar.MINUTE))}"
    }

    /** 按当前钟点猜是哪一餐：<10 早餐，<15 午餐，<17 加餐，其余晚餐。 */
    fun guessGrp(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when {
            h < 10 -> "breakfast"
            h < 15 -> "lunch"
            h < 17 -> "snack"
            else -> "dinner"
        }
    }

    fun grpName(id: String): String = GRP_NAMES[id] ?: "加餐"

    private val rnd = java.util.Random()

    fun uid(): String {
        val t = java.lang.Long.toString(System.currentTimeMillis(), 36)
        val n = rnd.nextInt(36 * 36 * 36 * 36)
        val r = java.lang.Long.toString(n + 36L * 36 * 36 * 36, 36).substring(1, 5)
        return "m$t$r"
    }

    fun nf(n: Number): String = String.format(Locale.US, "%,d", n.toLong())

    // ===================== 目标 =====================

    fun goal(): Goal {
        val raw = SlStore.getJson(K_GOAL) ?: return Goal()
        val d = Goal()
        val body = raw.optJSONObject("body")
        return Goal(
            kcal = parseDouble(raw.opt("kcal"))?.toInt() ?: d.kcal,
            p = parseDouble(raw.opt("p")) ?: d.p,
            c = parseDouble(raw.opt("c")) ?: d.c,
            f = parseDouble(raw.opt("f")) ?: d.f,
            weight = parseDouble(raw.opt("weight")) ?: d.weight,
            weekly = parseDouble(raw.opt("weekly")) ?: d.weekly,
            start = parseDouble(raw.opt("start")) ?: d.start,
            act = parseDouble(raw.opt("act")) ?: d.act,
            bodySex = body?.optString("sex")?.takeIf { it.isNotEmpty() } ?: d.bodySex,
            bodyAge = parseDouble(body?.opt("age"))?.toInt() ?: d.bodyAge,
            bodyH = parseDouble(body?.opt("h")) ?: d.bodyH,
        )
    }

    /** 合并式更新；返回更新后的目标。未知字段忽略，非数值忽略。 */
    fun setGoal(
        kcal: Int? = null, p: Double? = null, c: Double? = null, f: Double? = null,
        weight: Double? = null, weekly: Double? = null, start: Double? = null, act: Double? = null,
        bodySex: String? = null, bodyAge: Int? = null, bodyH: Double? = null,
    ): Goal {
        val cur = goal()
        val next = cur.copy(
            kcal = kcal ?: cur.kcal, p = p ?: cur.p, c = c ?: cur.c, f = f ?: cur.f,
            weight = weight ?: cur.weight, weekly = weekly ?: cur.weekly, start = start ?: cur.start,
            act = act ?: cur.act, bodySex = bodySex ?: cur.bodySex, bodyAge = bodyAge ?: cur.bodyAge,
            bodyH = bodyH ?: cur.bodyH,
        )
        saveGoal(next)
        return next
    }

    private fun saveGoal(g: Goal) {
        val o = JSONObject()
        o.put("kcal", g.kcal)
        o.put("p", g.p)
        o.put("c", g.c)
        o.put("f", g.f)
        o.put("weight", g.weight)
        o.put("weekly", g.weekly)
        o.put("start", g.start)
        o.put("act", g.act)
        o.put("body", JSONObject().put("sex", g.bodySex).put("age", g.bodyAge).put("h", g.bodyH))
        SlStore.putJson(K_GOAL, o)
    }

    // ===================== 档案 =====================

    fun profile(): Profile {
        val d = Profile()
        val raw = SlStore.getJson(K_PROF) ?: return d
        fun s(key: String): String? = raw.optString(key, "").takeIf { it.isNotEmpty() }
        return Profile(
            name = s("name") ?: d.name,
            sex = s("sex") ?: d.sex,
            age = parseDouble(raw.opt("age"))?.toInt() ?: d.age,
            h = parseDouble(raw.opt("h")) ?: d.h,
            act = parseDouble(raw.opt("act")) ?: d.act,
            // 旧版 (Capacitor) 存的是 kg0 / target；新版同时写 w / goalW，读时两边都认
            w = parseDouble(raw.opt("w")) ?: parseDouble(raw.opt("kg0")) ?: d.w,
            goalW = parseDouble(raw.opt("goalW")) ?: parseDouble(raw.opt("target")) ?: d.goalW,
            start = s("start") ?: d.start,
            done = if (raw.has("done") && raw.opt("done") != JSONObject.NULL) {
                if (parseDouble(raw.opt("done"))?.let { it != 0.0 } == true) 1 else 0
            } else d.done,
        )
    }

    fun setProfile(
        name: String? = null, sex: String? = null, age: Int? = null, h: Double? = null, w: Double? = null,
        act: Double? = null, goalW: Double? = null, start: String? = null, done: Boolean? = null,
    ): Profile {
        val cur = profile()
        val next = cur.copy(
            name = name ?: cur.name, sex = sex ?: cur.sex, age = age ?: cur.age, h = h ?: cur.h,
            w = w ?: cur.w, act = act ?: cur.act, goalW = goalW ?: cur.goalW, start = start ?: cur.start,
            done = done?.let { if (it) 1 else 0 } ?: cur.done,
        )
        // 合并写：保留旧版字段 kg0/target/weekly/tpl 等，避免被整对象重写抹掉
        val o = SlStore.getJson(K_PROF) ?: JSONObject()
        o.put("name", next.name)
        o.put("sex", next.sex)
        o.put("age", next.age)
        o.put("h", next.h)
        o.put("w", next.w)
        if (next.w > 0) o.put("kg0", next.w)
        o.put("act", next.act)
        o.put("goalW", next.goalW)
        if (next.goalW > 0) o.put("target", next.goalW)
        o.put("start", next.start)
        o.put("done", next.done)
        SlStore.putJson(K_PROF, o)
        return next
    }

    fun needOnboard(): Boolean = profile().done == 0

    /** 减脂第几天：从 profile.start 算到今天，含首日 = 1；start 缺失返回 1。 */
    fun dayIndex(): Int {
        val p = profile()
        var s = p.start
        if (s.isEmpty()) {
            val w = weights()
            s = if (w.isNotEmpty()) w[0].d else today()
            setProfile(start = s)
        }
        val a = parseKeyOrNull(s) ?: return 1
        val b = parseKeyOrNull(today()) ?: return 1
        val days = Math.round((b.time - a.time) / 86400000.0).toInt()
        return Math.max(1, days + 1)
    }

    fun weekIndex(): Int = Math.max(1, (dayIndex() - 1) / 7 + 1)

    // ===================== 饮食记录 =====================

    private fun mealFromJson(o: JSONObject): Meal? {
        val id = o.optString("id", "")
        if (id.isEmpty()) return null
        val items = ArrayList<Item>()
        val arr = o.optJSONArray("items")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                items.add(
                    Item(
                        fid = it.optString("fid", ""),
                        nm = it.optString("nm", ""),
                        g = parseDouble(it.opt("g"))?.toInt() ?: 0,
                        kcal = parseDouble(it.opt("kcal"))?.toInt() ?: 0,
                        p = parseDouble(it.opt("p")) ?: 0.0,
                        c = parseDouble(it.opt("c")) ?: 0.0,
                        f = parseDouble(it.opt("f")) ?: 0.0,
                    )
                )
            }
        }
        return Meal(
            id = id,
            grp = o.optString("grp", "snack"),
            time = o.optString("time", ""),
            nm = o.optString("nm", ""),
            items = items,
            kcal = parseDouble(o.opt("kcal"))?.toInt() ?: 0,
            p = parseDouble(o.opt("p")) ?: 0.0,
            c = parseDouble(o.opt("c")) ?: 0.0,
            f = parseDouble(o.opt("f")) ?: 0.0,
            g = parseDouble(o.opt("g"))?.toInt() ?: 0,
            note = o.optString("note", ""),
            photo = o.optString("photo", ""),
        )
    }

    private fun mealToJson(m: Meal): JSONObject {
        val o = JSONObject()
        o.put("id", m.id)
        o.put("grp", m.grp)
        o.put("time", m.time)
        o.put("nm", m.nm)
        val arr = JSONArray()
        m.items.forEach { it ->
            arr.put(
                JSONObject()
                    .put("fid", it.fid).put("nm", it.nm).put("g", it.g)
                    .put("kcal", it.kcal).put("p", it.p).put("c", it.c).put("f", it.f)
            )
        }
        o.put("items", arr)
        o.put("kcal", m.kcal)
        o.put("p", m.p)
        o.put("c", m.c)
        o.put("f", m.f)
        o.put("g", m.g)
        o.put("note", m.note)
        o.put("photo", m.photo)
        return o
    }

    /** 全部记录：{ "YYYY-MM-DD": [Meal] }，按日期升序。脏数据跳过。 */
    fun allMeals(): Map<String, List<Meal>> {
        val raw = SlStore.getJson(K_MEAL) ?: return emptyMap()
        val out = java.util.TreeMap<String, List<Meal>>()
        val keys = raw.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val arr = raw.optJSONArray(k) ?: continue
            val list = ArrayList<Meal>()
            for (i in 0 until arr.length()) {
                val m = arr.optJSONObject(i)?.let { mealFromJson(it) } ?: continue
                list.add(m)
            }
            out[k] = list
        }
        return out
    }

    private fun saveAllMeals(o: Map<String, List<Meal>>) {
        val root = JSONObject()
        o.forEach { (k, list) ->
            val arr = JSONArray()
            list.forEach { arr.put(mealToJson(it)) }
            root.put(k, arr)
        }
        SlStore.putJson(K_MEAL, root)
    }

    /** 某天记录，按时间升序。 */
    fun meals(k: String = today()): List<Meal> {
        val list = allMeals()[k] ?: return emptyList()
        return list.sortedBy { it.time }
    }

    fun mkItem(food: SlFood.Food, grams: Int): Item {
        val g0 = if (grams > 0) grams else if (food.g > 0) food.g else 100
        val r = g0 / 100.0
        return Item(
            fid = food.id, nm = food.nm, g = r0(g0.toDouble()),
            kcal = r0(food.kcal * r), p = r1(food.p * r), c = r1(food.c * r), f = r1(food.f * r),
        )
    }

    fun itemSum(items: List<Item>): Sum {
        var kcal = 0.0; var p = 0.0; var c = 0.0; var f = 0.0; var g = 0.0
        items.forEach { kcal += it.kcal; p += it.p; c += it.c; f += it.f; g += it.g }
        return Sum(r0(kcal), r1(p), r1(c), r1(f), r0(g))
    }

    /** 新增或编辑（同 id 覆盖）。k 缺省取 entry.date 或今天。 */
    fun addMeal(
        grp: String? = null,
        time: String? = null,
        nm: String? = null,
        items: List<Item>,
        note: String = "",
        photo: String = "",
        id: String? = null,
        date: String = "",
    ): Meal {
        val k = date.ifEmpty { today() }
        val o = HashMap(allMeals())
        val list = ArrayList(o[k] ?: emptyList())
        val s = itemSum(items)
        val rec = Meal(
            id = id?.takeIf { it.isNotEmpty() } ?: uid(),
            grp = grp?.takeIf { it.isNotEmpty() } ?: guessGrp(),
            time = time?.takeIf { it.isNotEmpty() } ?: nowHM(),
            nm = nm?.takeIf { it.isNotEmpty() }
                ?: if (items.size == 1) items[0].nm else items.joinToString(" + ") { it.nm },
            items = items,
            kcal = s.kcal, p = s.p, c = s.c, f = s.f, g = s.g,
            note = note, photo = photo,
        )
        val at = list.indexOfFirst { it.id == rec.id }
        if (at >= 0) list[at] = rec else list.add(rec)
        o[k] = list
        saveAllMeals(o)
        return rec
    }

    fun removeMeal(id: String, k: String = today()): Boolean {
        val o = HashMap(allMeals())
        val list = o[k] ?: return false
        val next = list.filter { it.id != id }
        if (next.size == list.size) return false
        if (next.isEmpty()) o.remove(k) else o[k] = next
        saveAllMeals(o)
        return true
    }

    fun mealById(id: String, k: String = today()): Meal? = meals(k).firstOrNull { it.id == id }

    /** 当日汇总：总量 + 按餐分组 + 列表。 */
    fun daySum(k: String = today()): DaySum {
        val list = meals(k)
        var kcal = 0.0; var p = 0.0; var c = 0.0; var f = 0.0
        val by = LinkedHashMap<String, GrpSum>()
        GRPS.forEach { by[it] = GrpSum() }
        list.forEach { m ->
            kcal += m.kcal; p += m.p; c += m.c; f += m.f
            val gid = if (by.containsKey(m.grp)) m.grp else "snack"
            val b = by[gid]!!
            by[gid] = GrpSum(b.kcal + m.kcal, r1(b.p + m.p), r1(b.c + m.c), r1(b.f + m.f), b.n + 1)
        }
        return DaySum(
            total = Sum(r0(kcal), r1(p), r1(c), r1(f), list.sumOf { it.g }),
            byGrp = by, list = list,
        )
    }

    /** 最近吃过的食物（按每条记录的第一个食物去重，最多 n 个）。 */
    fun recent(n: Int = 6): List<Recent> {
        val o = allMeals()
        val keys = o.keys.sortedDescending()
        val seen = HashSet<String>()
        val out = ArrayList<Recent>()
        for (k in keys) {
            if (out.size >= n) break
            val recs = (o[k] ?: continue).sortedByDescending { it.time }
            for (m in recs) {
                val it = m.items.firstOrNull() ?: continue
                if (it.fid.isEmpty() || seen.contains(it.fid)) continue
                val f0 = food(it.fid) ?: continue
                seen.add(it.fid)
                out.add(Recent(f0, it.g, k, m.time, m.nm, m.kcal))
                if (out.size >= n) break
            }
        }
        return out
    }

    // ===================== 自定义食物 =====================

    private fun customFromJson(o: JSONObject): SlFood.Food? {
        val id = o.optString("id", "")
        val nm = o.optString("nm", "")
        val kcal = parseDouble(o.opt("kcal")) ?: return null
        if (id.isEmpty() || nm.isEmpty()) return null
        return SlFood.Food(
            id = id, nm = nm,
            cat = o.optString("cat", "菜品").ifEmpty { "菜品" },
            kcal = kcal,
            p = parseDouble(o.opt("p")) ?: 0.0,
            c = parseDouble(o.opt("c")) ?: 0.0,
            f = parseDouble(o.opt("f")) ?: 0.0,
            g = parseDouble(o.opt("g"))?.toInt()?.takeIf { it > 0 } ?: 100,
            source = o.optString("source", "自定义").ifEmpty { "自定义" },
        )
    }

    private fun loadCustom(): MutableList<SlFood.Food> {
        val out = ArrayList<SlFood.Food>()
        val raw = SlStore.getString(K_CUSTOM_FOOD, "")
        if (raw.isEmpty()) return out
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { customFromJson(it) }?.let { out.add(it) }
            }
        } catch (_: Exception) {
        }
        return out
    }

    private fun saveCustom(list: List<SlFood.Food>) {
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(
                JSONObject()
                    .put("id", f.id).put("nm", f.nm).put("cat", f.cat).put("kcal", f.kcal)
                    .put("p", f.p).put("c", f.c).put("f", f.f).put("g", f.g)
                    .put("source", f.source.ifEmpty { "自定义" })
            )
        }
        SlStore.putString(K_CUSTOM_FOOD, arr.toString())
    }

    fun customFoods(): List<SlFood.Food> = loadCustom()

    fun customFood(id: String): SlFood.Food? = loadCustom().firstOrNull { it.id == id }

    /** 新增或编辑（id 相同覆盖）。名称必填，否则抛 IllegalArgumentException。 */
    fun saveFood(
        id: String? = null, nm: String, cat: String = "菜品",
        kcal: Double, p: Double = 0.0, c: Double = 0.0, f: Double = 0.0, g: Int = 100,
    ): SlFood.Food {
        if (nm.trim().isEmpty()) throw IllegalArgumentException("食物名称不能为空")
        val list = loadCustom()
        val fid = id?.takeIf { it.isNotEmpty() }
            ?: ("cf-" + java.lang.Long.toString(System.currentTimeMillis(), 36) +
                java.lang.Long.toString(rnd.nextInt(36 * 36 * 36) + 36L * 36 * 36, 36).substring(1, 4))
        val safeCat = if (SlFood.CATS.contains(cat) && cat != "常吃") cat else "菜品"
        val food = SlFood.Food(
            id = fid, nm = nm.trim(), cat = safeCat,
            kcal = Math.max(0.0, kcal), p = Math.max(0.0, p), c = Math.max(0.0, c), f = Math.max(0.0, f),
            g = Math.max(1, g), source = "自定义",
        )
        val at = list.indexOfFirst { it.id == fid }
        if (at >= 0) list[at] = food else list.add(food)
        saveCustom(list)
        return food
    }

    fun removeFood(id: String): Boolean {
        val list = loadCustom()
        val next = list.filter { it.id != id }
        if (next.size == list.size) return false
        saveCustom(next)
        return true
    }

    // ===================== 食物查询 =====================

    /** 按 id 找食物：内置/扩展库 → 自定义 → 兜底占位（与旧版一致）。找不到返回 null 用 [foodOrNull]。 */
    fun food(id: String): SlFood.Food? {
        SlFood.byId(id)?.let { return it }
        customFood(id)?.let { return it }
        return null
    }

    fun foodOrFallback(id: String): SlFood.Food =
        food(id) ?: SlFood.Food(id = id, nm = id, cat = "菜品", kcal = 150.0, p = 8.0, c = 15.0, f = 6.0, g = 100)

    fun search(q: String, cat: String = "常吃"): List<SlFood.Food> = SlFood.search(q, cat, customFoods())

    // ===================== 暂存篮（记录一餐的中间状态） =====================

    fun basket(date: String, grp: String): Basket {
        val raw = SlStore.getJson(K_BASKET)
        val b = if (raw != null) {
            val items = ArrayList<Item>()
            val arr = raw.optJSONArray("items")
            if (arr != null) for (i in 0 until arr.length()) {
                val it = arr.optJSONObject(i) ?: continue
                items.add(
                    Item(
                        fid = it.optString("fid", ""), nm = it.optString("nm", ""),
                        g = parseDouble(it.opt("g"))?.toInt() ?: 0,
                        kcal = parseDouble(it.opt("kcal"))?.toInt() ?: 0,
                        p = parseDouble(it.opt("p")) ?: 0.0, c = parseDouble(it.opt("c")) ?: 0.0,
                        f = parseDouble(it.opt("f")) ?: 0.0,
                    )
                )
            }
            Basket(
                grp = raw.optString("grp", grp), date = raw.optString("date", ""),
                id = raw.optString("id", ""), time = raw.optString("time", ""),
                items = items, photo = raw.optString("photo", ""),
            )
        } else Basket(grp = grp, date = date)
        if (b.date != date) return Basket(grp = grp, date = date)
        if (b.grp.isEmpty()) return b.copy(grp = grp)
        return b
    }

    fun saveBasket(b: Basket) {
        val o = JSONObject()
        o.put("grp", b.grp)
        o.put("date", b.date)
        o.put("id", b.id)
        o.put("time", b.time)
        o.put("photo", b.photo)
        val arr = JSONArray()
        b.items.forEach {
            arr.put(
                JSONObject().put("fid", it.fid).put("nm", it.nm).put("g", it.g)
                    .put("kcal", it.kcal).put("p", it.p).put("c", it.c).put("f", it.f)
            )
        }
        o.put("items", arr)
        SlStore.putJson(K_BASKET, o)
    }

    fun clearBasket() = SlStore.remove(K_BASKET)

    // ===================== 体重 =====================

    fun weights(): List<Weight> {
        val raw = SlStore.getString(K_WT, "")
        if (raw.isEmpty()) return emptyList()
        val out = ArrayList<Weight>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val d = o.optString("d", "")
                val kg = parseDouble(o.opt("kg")) ?: continue
                if (d.isNotEmpty()) out.add(Weight(d, kg))
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return out.sortedBy { it.d }
    }

    private fun saveWeights(list: List<Weight>) {
        val arr = JSONArray()
        list.forEach { arr.put(JSONObject().put("d", it.d).put("kg", it.kg)) }
        SlStore.putString(K_WT, arr.toString())
    }

    fun addWeight(kg: Double, d: String = today()): Weight? {
        if (kg < 20 || kg > 300) return null
        val list = weights().filter { it.d != d }.toMutableList()
        val w = Weight(d, r1(kg))
        list.add(w)
        list.sortBy { it.d }
        saveWeights(list)
        return w
    }

    fun lastWeight(): Weight? = weights().lastOrNull()

    /** 近 n 天体重；不足 2 条时退回最近 2~8 条（与旧版一致）。 */
    fun weightSeries(n: Int = 30): List<Weight> {
        val a = weights()
        if (a.isEmpty()) return emptyList()
        val from = addDays(today(), -n)
        val s = a.filter { it.d >= from }
        return if (s.size >= 2) s else a.takeLast(Math.max(2, Math.min(a.size, 8)))
    }

    // ===================== 围度 =====================

    fun girthPart(id: String): GirthPart? = GIRTH_PARTS.firstOrNull { it.id == id }

    fun girthAll(): Map<String, List<Girth>> {
        val out = LinkedHashMap<String, List<Girth>>()
        GIRTH_PARTS.forEach { out[it.id] = emptyList() }
        val raw = SlStore.getJson(K_GIRTH) ?: return out
        GIRTH_PARTS.forEach { p ->
            val arr = raw.optJSONArray(p.id) ?: return@forEach
            val list = ArrayList<Girth>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val d = o.optString("d", "")
                val cm = parseDouble(o.opt("cm")) ?: continue
                if (d.isNotEmpty()) list.add(Girth(d, r1(cm)))
            }
            out[p.id] = list.sortedBy { it.d }
        }
        return out
    }

    fun girths(part: String): List<Girth> = girthAll()[part] ?: emptyList()

    fun addGirth(part: String, cm: Double, d: String = today()): Girth? {
        if (girthPart(part) == null) return null
        if (cm < 10 || cm > 250) return null
        val all = girthAll().toMutableMap()
        val list = (all[part] ?: emptyList()).filter { it.d != d }.toMutableList()
        val g = Girth(d, r1(cm))
        list.add(g)
        list.sortBy { it.d }
        all[part] = list
        val root = JSONObject()
        all.forEach { (k, v) ->
            val arr = JSONArray()
            v.forEach { arr.put(JSONObject().put("d", it.d).put("cm", it.cm)) }
            root.put(k, arr)
        }
        SlStore.putJson(K_GIRTH, root)
        return g
    }

    fun lastGirth(part: String): Girth? = girths(part).lastOrNull()

    fun lastGirthDay(): String? =
        GIRTH_PARTS.mapNotNull { lastGirth(it.id)?.d }.maxOrNull()

    fun hasGirth(): Boolean = lastGirthDay() != null

    fun girthLatest(): List<GirthRow> = GIRTH_PARTS.map { p ->
        val a = girths(p.id)
        val last = a.lastOrNull()
        val first = a.firstOrNull()
        GirthRow(
            id = p.id, nm = p.nm, hint = p.hint, n = a.size,
            last = last, first = first,
            diff = if (last != null && first != null && a.size > 1) r1(last.cm - first.cm) else 0.0,
        )
    }

    // ===================== 导出 / 恢复 =====================

    private fun csvCell(v: Any?): String {
        val s = v?.toString() ?: ""
        return if (s.contains(',') || s.contains('"') || s.contains('\n')) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    /** range: 30 | 90 | 0(=all) */
    fun exportCSV(range: Int = 90): String {
        val all = range == 0
        val from = if (all) "0000-00-00" else addDays(today(), -(if (range <= 0) 90 else range) + 1)
        val o = allMeals()
        val lines = ArrayList<String>()
        lines.add(listOf("日期", "时间", "餐次", "记录", "食物", "份量g", "热量kcal", "蛋白g", "碳水g", "脂肪g").joinToString(","))
        o.keys.sorted().forEach { k ->
            if (k < from) return@forEach
            (o[k] ?: emptyList()).sortedBy { it.time }.forEach { m ->
                val its: List<Item?> = if (m.items.isNotEmpty()) m.items else listOf(null)
                its.forEach { it ->
                    lines.add(
                        listOf(
                            k, m.time, grpName(m.grp), m.nm,
                            it?.nm ?: "", it?.g ?: "",
                            it?.kcal ?: m.kcal, it?.p ?: m.p, it?.c ?: m.c, it?.f ?: m.f
                        ).joinToString(",") { v -> csvCell(v) }
                    )
                }
            }
        }
        lines.add("")
        lines.add(listOf("日期", "体重kg").joinToString(","))
        weights().forEach { w -> if (w.d >= from) lines.add(listOf(w.d, w.kg).joinToString(",")) }
        val girthRows = ArrayList<String>()
        GIRTH_PARTS.forEach { p ->
            girths(p.id).forEach { x -> if (x.d >= from) girthRows.add(listOf(x.d, p.nm, x.cm).joinToString(",")) }
        }
        if (girthRows.isNotEmpty()) {
            lines.add("")
            lines.add(listOf("日期", "部位", "围度cm").joinToString(","))
            lines.addAll(girthRows)
        }
        return "\ufeff" + lines.joinToString("\r\n")
    }

    fun exportJSON(): String {
        val root = JSONObject()
        root.put("app", "食练")
        root.put("ver", 3)
        root.put("at", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).format(Date()))
        val prof = profile()
        root.put(
            "profile", JSONObject()
                .put("name", prof.name).put("sex", prof.sex).put("age", prof.age).put("h", prof.h)
                .put("w", prof.w).put("act", prof.act).put("goalW", prof.goalW).put("start", prof.start)
                .put("done", prof.done)
        )
        val g = goal()
        root.put(
            "goal", JSONObject()
                .put("kcal", g.kcal).put("p", g.p).put("c", g.c).put("f", g.f).put("weight", g.weight)
                .put("weekly", g.weekly).put("start", g.start).put("act", g.act)
                .put("body", JSONObject().put("sex", g.bodySex).put("age", g.bodyAge).put("h", g.bodyH))
        )
        val meals = JSONObject()
        allMeals().forEach { (k, list) ->
            val arr = JSONArray()
            list.forEach { arr.put(mealToJson(it)) }
            meals.put(k, arr)
        }
        root.put("meals", meals)
        val ws = JSONArray()
        weights().forEach { ws.put(JSONObject().put("d", it.d).put("kg", it.kg)) }
        root.put("weights", ws)
        val girth = JSONObject()
        girthAll().forEach { (k, v) ->
            val arr = JSONArray()
            v.forEach { arr.put(JSONObject().put("d", it.d).put("cm", it.cm)) }
            girth.put(k, arr)
        }
        root.put("girth", girth)
        val cf = JSONArray()
        customFoods().forEach {
            cf.put(
                JSONObject().put("id", it.id).put("nm", it.nm).put("cat", it.cat).put("kcal", it.kcal)
                    .put("p", it.p).put("c", it.c).put("f", it.f).put("g", it.g)
                    .put("source", it.source.ifEmpty { "自定义" })
            )
        }
        root.put("customFoods", cf)
        return root.toString(2)
    }

    /** 恢复备份；返回 (餐数, 体重条数)。非法 JSON 抛异常。 */
    fun restoreJSON(text: String): Pair<Int, Int> {
        val o = JSONObject(text)
        val mealsObj = o.optJSONObject("meals")
        if (mealsObj != null) SlStore.putString(K_MEAL, mealsObj.toString())
        val ws = o.optJSONArray("weights")
        if (ws != null) SlStore.putString(K_WT, ws.toString())
        val g = o.optJSONObject("goal")
        if (g != null) SlStore.putString(K_GOAL, g.toString())
        val gi = o.optJSONObject("girth")
        if (gi != null) SlStore.putString(K_GIRTH, gi.toString())
        val cf = o.optJSONArray("customFoods")
        if (cf != null) SlStore.putString(K_CUSTOM_FOOD, cf.toString())
        val prof = o.optJSONObject("profile")
        if (prof != null) {
            SlStore.putString(K_PROF, prof.toString())
        } else {
            // ver 1 老备份没有 profile：补一个，start 用最早体重或今天，避免被踢回引导
            var st = today()
            if (ws != null && ws.length() > 0) {
                val ds = (0 until ws.length()).mapNotNull { ws.optJSONObject(it)?.optString("d") }.filter { it.isNotEmpty() }
                if (ds.isNotEmpty()) st = ds.minOrNull() ?: st
            }
            setProfile(start = st, done = true)
        }
        return Pair(mealsObj?.length() ?: 0, ws?.length() ?: 0)
    }

    fun clearAll() {
        listOf(
            K_MEAL, K_WT, K_GOAL, K_SEED, K_PROF, K_GIRTH, K_CUSTOM_FOOD, K_SEARCH_CACHE,
            "sl.remind.v1", K_BASKET
        ).forEach { SlStore.remove(it) }
    }

    // ===================== 旧版假体重清理 / 首次标记 =====================

    private val LEGACY_SEED_KG = doubleArrayOf(77.6, 77.2, 77.5, 77.0, 76.8, 76.9, 76.7, 76.6, 76.4)

    private fun looksLikeLegacySeed(a: List<Weight>): Boolean {
        if (a.size != LEGACY_SEED_KG.size) return false
        val kgs = a.map { r1(it.kg) }.sorted()
        val want = LEGACY_SEED_KG.toList().sorted()
        for (i in want.indices) if (abs(kgs[i] - want[i]) > 0.001) return false
        val ds = a.map { it.d }.sorted()
        for (j in 1 until ds.size) {
            val gap = Math.round((parseKey(ds[j]).time - parseKey(ds[j - 1]).time) / 86400000.0).toInt()
            if (gap != if (j == ds.size - 1) 6 else 7) return false
        }
        return true
    }

    /** 清理 0.3.x seed() 塞进来的 9 条假体重；只跑一次（sl.migr.v1）。返回清掉了几条。 */
    fun migrate(): Int {
        if (SlStore.getString(K_MIG, "").isNotEmpty()) return 0
        var wiped = 0
        val raw = SlStore.getString(K_WT, "")
        if (raw.isNotEmpty()) {
            try {
                val arr = JSONArray(raw)
                val list = ArrayList<Weight>()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val kg = parseDouble(o.opt("kg")) ?: continue
                    list.add(Weight(o.optString("d", ""), kg))
                }
                if (looksLikeLegacySeed(list)) {
                    SlStore.remove(K_WT)
                    wiped = list.size
                }
            } catch (_: Exception) {
            }
        }
        SlStore.putJson(K_MIG, JSONObject().put("at", System.currentTimeMillis()).put("wiped", wiped))
        return wiped
    }

    fun legacyWiped(): Int = SlStore.getJson(K_MIG)?.optInt("wiped", 0) ?: 0

    fun seed(): Boolean {
        if (SlStore.getString(K_SEED, "").isNotEmpty()) return false
        SlStore.putString(K_SEED, "1")
        return true
    }

    /** App 启动时调用：确保食物库已加载 + 跑一次旧数据清理。 */
    fun init(context: Context) {
        SlFood.ensureLoaded(context)
        try {
            migrate()
        } catch (_: Exception) {
        }
    }
}
