package com.hojhz.shilian.data

import com.hojhz.shilian.core.SlStore
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 食练 · 训练计划数据层（对齐旧版 design-diet-fitness/plan-data.js 的 PLAN）。
 *
 * 存储键：与旧版 plan-data.js 的 KEY 一致（见 [KEY]）。
 *   { nm, days:[ { id, nm, wd, ex:[ { id, sets, reps, kg, prog } ] } ] }
 *   wd：周一=0 … 周日=6；-1 表示还没选星期几。
 *
 * 动作库 [LIB] 26 条、肌群 [MLIST]、模板 [TPL] 5 套，均与旧版一致。
 */
object SlPlan {

    /** 计划存储键（旧版 plan-data.js 的 KEY）。 */
    const val KEY = "sl_plan_draft_v1"

    /** 动作库条目：id / 名称 / 肌群 / 器械 / 每分钟热量 / 是否主项 / 提示。 */
    data class LibItem(
        val id: String,
        val nm: String,
        val mg: String,
        val eq: String,
        val kcal: Double,
        val main: Boolean,
        val tip: String,
    )

    /** 训练日里的一个动作。 */
    data class Ex(
        var id: String,
        var sets: Int,
        var reps: Int,
        var kg: Double,
        var prog: Boolean,
    )

    /** 一个训练日。 */
    data class Day(
        val id: String,
        var nm: String,
        var wd: Int,
        val ex: MutableList<Ex>,
    )

    /** 一份计划。 */
    data class Plan(
        var nm: String,
        val days: MutableList<Day>,
    )

    /** 计划模板。grp 用于计划库分栏（三分化 / 四分化）。 */
    data class Tpl(
        val id: String,
        val nm: String,
        val tag: String,
        val grp: String,
        val per: Int,
        val desc: String,
        val days: List<Day>,
    )

    val MLIST = listOf("胸", "背", "腿", "肩", "手臂", "核心")

    val WD = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

    val LIB: List<LibItem> = listOf(
        LibItem("bench", "杠铃卧推", "胸", "杠铃", 7.5, true, "肩胛后缩下沉，杠铃落到乳头连线"),
        LibItem("db-bench", "哑铃卧推", "胸", "哑铃", 7.0, true, "下落到底时肘略低于躯干"),
        LibItem("inc-db", "上斜哑铃卧推", "胸", "哑铃", 6.8, false, "椅背 30 度，别抬太高变成肩推"),
        LibItem("fly", "绳索夹胸", "胸", "绳索", 5.5, false, "肘微屈固定，用胸把把手合起来"),
        LibItem("pushup", "俯卧撑", "胸", "自重", 6.2, false, "身体一条线，胸口贴近地面"),
        LibItem("row", "杠铃划船", "背", "杠铃", 7.8, true, "髋铰链固定，拉到肚脐上方"),
        LibItem("lat", "高位下拉", "背", "器械", 6.5, true, "先沉肩再拉，别用二头抢力"),
        LibItem("pullup", "引体向上", "背", "自重", 8.0, true, "下巴过杠，下放到底不完全放松"),
        LibItem("cable-row", "坐姿绳索划船", "背", "绳索", 6.3, false, "腰别前后晃，肩胛后缩收尾"),
        LibItem("face-pull", "面拉", "背", "绳索", 5.0, false, "拉到眼睛高度，肘高于手"),
        LibItem("squat", "杠铃深蹲", "腿", "杠铃", 9.2, true, "蹲到大腿平行，膝盖跟脚尖同向"),
        LibItem("rdl", "罗马尼亚硬拉", "腿", "杠铃", 8.4, true, "膝盖微屈固定，靠髋往后坐"),
        LibItem("leg-press", "腿举", "腿", "器械", 7.0, true, "下放到膝角 90 度，腰别离开靠垫"),
        LibItem("leg-curl", "坐姿腿弯举", "腿", "器械", 5.2, false, "收尾停一秒，慢放"),
        LibItem("lunge", "哑铃箭步蹲", "腿", "哑铃", 7.6, false, "前脚掌踩实，后膝接近地面"),
        LibItem("calf", "站姿提踵", "腿", "器械", 4.5, false, "顶到最高停一秒，别弹"),
        LibItem("ohp", "肩上推举", "肩", "杠铃", 6.8, true, "核心收紧，别塌腰后仰"),
        LibItem("db-press", "坐姿哑铃推肩", "肩", "哑铃", 6.2, false, "推到手臂接近伸直不锁死"),
        LibItem("lateral", "哑铃侧平举", "肩", "哑铃", 4.8, false, "抬到与肩平，用肘带不要耸肩"),
        LibItem("rear-fly", "俯身飞鸟", "肩", "哑铃", 4.6, false, "背平，肩膀后束发力"),
        LibItem("curl", "哑铃弯举", "手臂", "哑铃", 4.2, false, "肘固定在身侧，别甩腰"),
        LibItem("pushdown", "绳索下压", "手臂", "绳索", 4.4, false, "大臂夹紧，只动前臂"),
        LibItem("dip", "双杠臂屈伸", "手臂", "自重", 6.6, false, "上身前倾一点，下放到肘 90 度"),
        LibItem("plank", "平板支撑", "核心", "自重", 4.0, false, "臀别翘，肋骨下压"),
        LibItem("crunch", "卷腹", "核心", "自重", 4.2, false, "下巴留一拳，靠腹卷起"),
        LibItem("deadbug", "死虫式", "核心", "自重", 3.8, false, "腰贴地，对侧手脚慢慢伸"),
    )

    /** 默认草稿：推拉腿 PPL，与全站「三分化 PPL」对齐。 */
    fun draft(): Plan = Plan(
        nm = "三分化 PPL",
        days = mutableListOf(
            Day(
                "d-push", "上肢推 · 卧推日", 1, mutableListOf(
                    Ex("bench", 4, 8, 40.0, true),
                    Ex("ohp", 3, 10, 20.0, true),
                    Ex("pushdown", 3, 12, 25.0, false),
                    Ex("lateral", 3, 15, 8.0, false),
                )
            ),
            Day(
                "d-pull", "上肢拉 · 划船日", 3, mutableListOf(
                    Ex("row", 4, 8, 45.0, true),
                    Ex("lat", 3, 10, 40.0, true),
                    Ex("face-pull", 3, 15, 15.0, false),
                    Ex("curl", 3, 12, 10.0, false),
                )
            ),
            Day(
                "d-legs", "下肢 · 深蹲日", 5, mutableListOf(
                    Ex("squat", 4, 6, 60.0, true),
                    Ex("rdl", 3, 8, 50.0, true),
                    Ex("leg-press", 3, 12, 80.0, false),
                    Ex("calf", 4, 15, 30.0, false),
                )
            ),
        ),
    )

    /** 计划模板库（5 套，与旧版 TPL 一致）。 */
    val TPL: List<Tpl> = listOf(
        Tpl(
            id = "ppl3", nm = "推拉腿 PPL", tag = "新手", grp = "三分化", per = 3,
            desc = "拉日练背和二头；推日练胸、肩、三头；腿日练整个下半身。练完一个部位，下次再轮到时已经歇够了。",
            days = listOf(
                Day("d-push", "上肢推 · 卧推日", 1, mutableListOf(
                    Ex("bench", 4, 8, 40.0, true),
                    Ex("ohp", 3, 10, 20.0, true),
                    Ex("pushdown", 3, 12, 25.0, false),
                    Ex("lateral", 3, 15, 8.0, false),
                )),
                Day("d-pull", "上肢拉 · 划船日", 3, mutableListOf(
                    Ex("row", 4, 8, 45.0, true),
                    Ex("lat", 3, 10, 40.0, true),
                    Ex("face-pull", 3, 15, 15.0, false),
                    Ex("curl", 3, 12, 10.0, false),
                )),
                Day("d-legs", "下肢 · 深蹲日", 5, mutableListOf(
                    Ex("squat", 4, 6, 60.0, true),
                    Ex("rdl", 3, 8, 50.0, true),
                    Ex("leg-press", 3, 12, 80.0, false),
                    Ex("calf", 4, 15, 30.0, false),
                )),
            ),
        ),
        Tpl(
            id = "ppl6", nm = "推拉腿 PPL ×2", tag = "进阶", grp = "三分化", per = 6,
            desc = "一周把推、拉、腿跑两遍，中间插一天休息。同一个大肌群一周练 12–20 组，适合已经练了半年以上的人。",
            days = listOf(
                Day("d-push-a", "推 A · 卧推为主", 0, mutableListOf(
                    Ex("bench", 4, 6, 42.5, true),
                    Ex("inc-db", 3, 10, 16.0, true),
                    Ex("lateral", 3, 15, 8.0, false),
                    Ex("pushdown", 3, 12, 25.0, false),
                )),
                Day("d-pull-a", "拉 A · 划船为主", 1, mutableListOf(
                    Ex("row", 4, 8, 47.5, true),
                    Ex("lat", 3, 10, 42.5, true),
                    Ex("face-pull", 3, 15, 15.0, false),
                    Ex("curl", 3, 12, 10.0, false),
                )),
                Day("d-legs-a", "腿 A · 深蹲为主", 2, mutableListOf(
                    Ex("squat", 4, 6, 62.5, true),
                    Ex("rdl", 3, 8, 52.5, true),
                    Ex("leg-press", 3, 12, 85.0, false),
                    Ex("calf", 4, 15, 32.5, false),
                )),
                Day("d-push-b", "推 B · 肩为主", 4, mutableListOf(
                    Ex("ohp", 4, 8, 25.0, true),
                    Ex("db-bench", 3, 10, 18.0, true),
                    Ex("fly", 3, 12, 12.0, false),
                    Ex("dip", 3, 8, 0.0, false),
                )),
                Day("d-pull-b", "拉 B · 引体为主", 5, mutableListOf(
                    Ex("pullup", 4, 6, 0.0, true),
                    Ex("cable-row", 3, 10, 45.0, true),
                    Ex("rear-fly", 3, 15, 6.0, false),
                    Ex("curl", 3, 12, 10.0, false),
                )),
                Day("d-legs-b", "腿 B · 硬拉为主", 6, mutableListOf(
                    Ex("rdl", 4, 6, 55.0, true),
                    Ex("lunge", 3, 10, 16.0, true),
                    Ex("leg-curl", 3, 12, 30.0, false),
                    Ex("calf", 4, 15, 32.5, false),
                )),
            ),
        ),
        Tpl(
            id = "cut3", nm = "减脂三分化", tag = "热量缺口期", grp = "三分化", per = 3,
            desc = "力量 30 分钟保住肌肉，后面接 20 分钟坡度走或单车。练完不额外加有氧，第二天不至于腿软。",
            days = listOf(
                Day("d-upper", "上肢 · 循环", 0, mutableListOf(
                    Ex("bench", 3, 10, 35.0, true),
                    Ex("lat", 3, 10, 35.0, true),
                    Ex("ohp", 3, 12, 15.0, false),
                    Ex("cable-row", 3, 12, 35.0, false),
                )),
                Day("d-lower", "下肢 · 循环", 2, mutableListOf(
                    Ex("squat", 3, 10, 45.0, true),
                    Ex("rdl", 3, 10, 40.0, true),
                    Ex("lunge", 3, 12, 12.0, false),
                    Ex("plank", 3, 45, 0.0, false),
                )),
                Day("d-full", "全身 · 代谢", 4, mutableListOf(
                    Ex("db-bench", 3, 12, 14.0, false),
                    Ex("lat", 3, 12, 32.5, false),
                    Ex("leg-press", 3, 15, 60.0, false),
                    Ex("crunch", 3, 20, 0.0, false),
                )),
            ),
        ),
        Tpl(
            id = "ul4", nm = "上下肢分化 4 练", tag = "中阶", grp = "四分化", per = 4,
            desc = "周一上肢 A、周二下肢 A、周四上肢 B、周五下肢 B。每个大肌群一周练两次，单次时间又不至于太长。",
            days = listOf(
                Day("d-ua", "上肢 A", 0, mutableListOf(
                    Ex("bench", 4, 8, 40.0, true),
                    Ex("row", 4, 8, 45.0, true),
                    Ex("ohp", 3, 10, 20.0, false),
                    Ex("lat", 3, 10, 40.0, false),
                )),
                Day("d-la", "下肢 A", 1, mutableListOf(
                    Ex("squat", 4, 6, 60.0, true),
                    Ex("rdl", 3, 8, 50.0, true),
                    Ex("leg-press", 3, 12, 80.0, false),
                    Ex("calf", 4, 15, 30.0, false),
                )),
                Day("d-ub", "上肢 B", 3, mutableListOf(
                    Ex("inc-db", 4, 8, 18.0, true),
                    Ex("cable-row", 4, 10, 42.5, true),
                    Ex("lateral", 3, 15, 8.0, false),
                    Ex("curl", 3, 12, 10.0, false),
                )),
                Day("d-lb", "下肢 B", 4, mutableListOf(
                    Ex("rdl", 4, 8, 52.5, true),
                    Ex("lunge", 3, 10, 16.0, false),
                    Ex("leg-curl", 3, 12, 30.0, false),
                    Ex("calf", 4, 15, 32.5, false),
                )),
            ),
        ),
        Tpl(
            id = "ul4p", nm = "上下肢加重版", tag = "进阶", grp = "四分化", per = 4,
            desc = "同样是四天，上肢日补一组肩背、下肢日补臀腿，一周 75 组。四天别连着排，中间至少歇一天。",
            days = listOf(
                Day("d-ua-p", "上肢 A · 加重", 0, mutableListOf(
                    Ex("bench", 4, 6, 42.5, true),
                    Ex("row", 4, 6, 47.5, true),
                    Ex("ohp", 3, 8, 22.5, true),
                    Ex("lat", 3, 8, 42.5, false),
                    Ex("lateral", 3, 15, 8.0, false),
                )),
                Day("d-la-p", "下肢 A · 加重", 1, mutableListOf(
                    Ex("squat", 4, 5, 65.0, true),
                    Ex("rdl", 3, 6, 55.0, true),
                    Ex("leg-press", 3, 10, 90.0, false),
                    Ex("leg-curl", 3, 12, 30.0, false),
                    Ex("calf", 4, 15, 32.5, false),
                )),
                Day("d-ub-p", "上肢 B · 加重", 3, mutableListOf(
                    Ex("db-bench", 4, 8, 20.0, true),
                    Ex("pullup", 4, 6, 0.0, true),
                    Ex("dip", 3, 8, 0.0, false),
                    Ex("face-pull", 3, 15, 15.0, false),
                    Ex("curl", 3, 12, 10.0, false),
                )),
                Day("d-lb-p", "下肢 B · 加重", 4, mutableListOf(
                    Ex("squat", 4, 8, 55.0, true),
                    Ex("rdl", 4, 6, 57.5, true),
                    Ex("lunge", 3, 10, 18.0, false),
                    Ex("leg-curl", 3, 12, 32.5, false),
                    Ex("calf", 4, 20, 32.5, false),
                )),
            ),
        ),
    )

    // ===================== 计划读写 =====================

    private fun dayToJson(d: Day): JSONObject {
        val o = JSONObject()
        o.put("id", d.id)
        o.put("nm", d.nm)
        if (d.wd >= 0) o.put("wd", d.wd)
        val arr = JSONArray()
        d.ex.forEach { e ->
            arr.put(
                JSONObject()
                    .put("id", e.id)
                    .put("sets", e.sets)
                    .put("reps", e.reps)
                    .put("kg", e.kg)
                    .put("prog", e.prog)
            )
        }
        o.put("ex", arr)
        return o
    }

    private fun dayFromJson(o: JSONObject): Day {
        val ex = ArrayList<Ex>()
        val arr = o.optJSONArray("ex")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val e = arr.optJSONObject(i) ?: continue
                val id = e.optString("id", "")
                if (id.isEmpty()) continue
                ex.add(
                    Ex(
                        id = id,
                        sets = e.optInt("sets", 3).coerceIn(1, 10),
                        reps = e.optInt("reps", 10).coerceIn(1, 60),
                        kg = e.optDouble("kg", 0.0).let { if (it.isNaN()) 0.0 else max(0.0, it) },
                        prog = e.optBoolean("prog", false),
                    )
                )
            }
        }
        return Day(
            id = o.optString("id", ""),
            nm = o.optString("nm", "训练日").ifEmpty { "训练日" },
            wd = o.optInt("wd", -1),
            ex = ex,
        )
    }

    fun toJson(p: Plan): JSONObject {
        val o = JSONObject()
        o.put("nm", p.nm)
        val days = JSONArray()
        p.days.forEach { days.put(dayToJson(it)) }
        o.put("days", days)
        return o
    }

    fun fromJson(o: JSONObject): Plan {
        val days = ArrayList<Day>()
        val arr = o.optJSONArray("days")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val d = arr.optJSONObject(i) ?: continue
                days.add(dayFromJson(d))
            }
        }
        return Plan(o.optString("nm", "自定义计划").ifEmpty { "自定义计划" }, days)
    }

    /** 读当前计划；没有或非法时返回默认草稿（不写回）。 */
    fun load(): Plan {
        val raw = SlStore.getJson(KEY) ?: return draft()
        val p = try {
            fromJson(raw)
        } catch (_: Exception) {
            return draft()
        }
        if (p.days.isEmpty()) return draft()
        return p
    }

    fun save(p: Plan) {
        SlStore.putJson(KEY, toJson(p))
    }

    fun clear() {
        SlStore.remove(KEY)
    }

    fun clone(p: Plan): Plan = Plan(
        nm = p.nm,
        days = p.days.map { d ->
            Day(d.id, d.nm, d.wd, d.ex.map { it.copy() }.toMutableList())
        }.toMutableList(),
    )

    // ===================== 模板 =====================

    fun tpl(id: String): Tpl? = TPL.firstOrNull { it.id == id }

    /** 套用模板：深拷贝一份写进计划键，训练日 id 重新生成，免得和历史会话混在一起。 */
    fun apply(id: String): Plan? {
        val t = tpl(id) ?: return null
        val d = Plan(
            nm = t.nm,
            days = t.days.map { day ->
                Day(
                    id = uid(),
                    nm = day.nm,
                    wd = day.wd,
                    ex = day.ex.map { it.copy() }.toMutableList(),
                )
            }.toMutableList(),
        )
        save(d)
        return d
    }

    /** 当前计划是不是某个模板（训练日数 + 每天动作 id:组数 序列全对上）。 */
    fun isUsing(id: String): Boolean {
        val t = tpl(id) ?: return false
        val d = load()
        if (d.days.size != t.days.size) return false
        for (i in t.days.indices) {
            val a = d.days[i].ex.joinToString(",") { "${it.id}:${it.sets}" }
            val b = t.days[i].ex.joinToString(",") { "${it.id}:${it.sets}" }
            if (a != b) return false
        }
        return true
    }

    // ===================== 动作 / 统计 =====================

    fun ex(id: String): LibItem =
        LIB.firstOrNull { it.id == id } ?: LibItem(id, id, "其他", "", 5.0, false, "")

    /** 一个训练日的预计时长：组数 × (40 秒 + 90 秒休息) + 每个动作 60 秒准备。 */
    fun minutes(day: Day): Int {
        var s = 0
        day.ex.forEach { s += it.sets * 130 + 60 }
        return max(1, (s / 60.0).roundToInt())
    }

    /** 一个训练日的热量：按动作每分钟消耗 × 组数折算时长。 */
    fun kcal(day: Day): Int {
        var k = 0.0
        day.ex.forEach { e ->
            val m = (e.sets * 130 + 60) / 60.0
            k += m * ex(e.id).kcal * 0.55
        }
        return k.roundToInt()
    }

    fun totalSets(day: Day): Int = day.ex.sumOf { it.sets }

    fun restDays(p: Plan): List<Int> {
        val used = p.days.map { it.wd }.toSet()
        return (0..6).filter { it !in used }
    }

    /** 休息日连成段：周一 · 周四 · 周日。 */
    fun restText(p: Plan): String {
        val r = restDays(p)
        if (r.isEmpty()) return "没有休息日"
        if (r.size == 7) return "整周都没排训练"
        return r.joinToString(" · ") { WD[it] }
    }

    private val rnd = java.util.Random()

    /** 生成训练日 id：d + 6 位 36 进制随机串。 */
    fun uid(): String {
        val chars = "abcdefghijklmnopqrstuvwxyz0123456789"
        val sb = StringBuilder("d")
        repeat(6) { sb.append(chars[rnd.nextInt(chars.length)]) }
        return sb.toString()
    }

    fun fmtKg(kg: Double): String =
        if (kg == Math.floor(kg)) kg.toInt().toString() else String.format(Locale.US, "%.1f", kg)
}
