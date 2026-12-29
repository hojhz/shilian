package com.hojhz.shilian.core

import com.hojhz.shilian.data.SlData
import org.json.JSONObject
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 动态 TDEE —— 用用户自己的饮食与体重记录，估每天真实消耗（自适应 TDEE v1）。
 *
 * 纯 Kotlin object，无 Android UI 依赖；读写走 SlStore（key = "sl.tdee.v1"）。
 *
 * 算法：
 *  - 窗口：today 往前 27 天，含今天共 28 天。
 *  - 摄入：窗口内有记录的天，整日 kcal 求和后取平均（除以记录天数，不是 28）。
 *  - 体重：窗口内每天一条，按天做 EWMA（alpha=0.2）得 trend，再对 trend 下标做 OLS 斜率，
 *    slopeKgWeek = slopeKgDay * 7。
 *  - estKcal = avgIntakeKcal - slopeKgDay * 7700。
 *  - 合理性：0.8 * BMR <= estKcal <= 2.5 * BMR（BMR 用 goal 的 bodySex/bodyAge/bodyH + 最新体重）。
 *
 * 手算临界用例：
 *  1) 全空 → ok=false：loggedDays=0、weighDays=0，note「还差 ≈14 天饮食记录 / 4 次体重记录（至少 14 天饮食 + 4 次体重）」。
 *  2) avgIntakeKcal=1800、slopeKgWeek=-0.25 → slopeKgDay=-0.035714 → 1800 - (-0.035714) × 7700 = 2075 → estKcal=2075。
 */
object SlTdee {

    const val KEY = "sl.tdee.v1"
    const val WINDOW_DAYS = 28

    private const val MIN_LOGGED_DAYS = 14
    private const val MIN_WEIGH_DAYS = 4
    private const val EWMA_ALPHA = 0.2
    private const val KCAL_PER_KG_FAT = 7700.0

    /** 一次动态 TDEE 估算结果。confidence: "high" / "medium" / "low"。 */
    data class Estimate(
        val ok: Boolean,
        val estKcal: Int,
        val avgIntakeKcal: Double,
        val slopeKgWeek: Double,
        val loggedDays: Int,
        val weighDays: Int,
        val windowDays: Int,
        val confidence: String,
        val note: String,
    )

    private data class State(
        val enabled: Boolean = false,
        val lastApplied: String = "",
        val lastEst: Int = 0,
        val lastConfidence: String = "",
    )

    // ===================== 状态存储 =====================

    private fun readState(): State {
        val o = try {
            SlStore.getJson(KEY)
        } catch (_: Throwable) {
            null
        } ?: return State()
        return State(
            enabled = o.optBoolean("enabled", false),
            lastApplied = o.optString("lastApplied", ""),
            lastEst = o.optInt("lastEst", 0),
            lastConfidence = o.optString("lastConfidence", ""),
        )
    }

    private fun writeState(s: State) {
        val o = JSONObject()
        o.put("enabled", s.enabled)
        o.put("lastApplied", s.lastApplied)
        o.put("lastEst", s.lastEst)
        o.put("lastConfidence", s.lastConfidence)
        SlStore.putJson(KEY, o)
    }

    fun isEnabled(): Boolean = readState().enabled

    fun setEnabled(b: Boolean) {
        val s = readState()
        if (s.enabled != b) writeState(s.copy(enabled = b))
    }

    /** 上次应用（手动采纳或自动更新）的日期，没应用过为空串。 */
    fun lastApplied(): String = readState().lastApplied

    /** 清空动态 TDEE 的状态（开关与上次应用记录），不影响目标本身。 */
    fun reset() {
        try {
            SlStore.remove(KEY)
        } catch (_: Throwable) {
        }
    }

    // ===================== 估算 =====================

    fun evaluate(today: String = SlData.today()): Estimate {
        val dates = ArrayList<String>(WINDOW_DAYS)
        for (i in WINDOW_DAYS - 1 downTo 0) dates.add(SlData.addDays(today, -i))

        val meals = try {
            SlData.allMeals()
        } catch (_: Throwable) {
            emptyMap()
        }
        val intakeByDate = LinkedHashMap<String, Double>()
        for (d in dates) {
            val list = meals[d]
            if (!list.isNullOrEmpty()) {
                intakeByDate[d] = list.sumOf { it.kcal }.toDouble()
            }
        }

        val weightByDate = LinkedHashMap<String, Double>()
        try {
            for (w in SlData.weights()) {
                if (w.d in dates) weightByDate[w.d] = w.kg
            }
        } catch (_: Throwable) {
        }
        return evaluateFrom(today, intakeByDate, weightByDate, SlData.goal())
    }

    /**
     * 纯函数入口：不读 SlStore，便于 JVM 单测。
     * intakeByDate: 窗口内有饮食记录的日子 → 当日 kcal 合计；weightByDate: 日期 → kg。
     */
    fun evaluateFrom(
        today: String,
        intakeByDate: Map<String, Double>,
        weightByDate: Map<String, Double>,
        goal: SlData.Goal,
    ): Estimate {
        val dates = ArrayList<String>(WINDOW_DAYS)
        for (i in WINDOW_DAYS - 1 downTo 0) dates.add(SlData.addDays(today, -i))
        val inWindow = dates.toHashSet()

        var loggedDays = 0
        var totalIntake = 0.0
        for (d in dates) {
            val v = intakeByDate[d] ?: continue
            loggedDays++
            totalIntake += v
        }
        val avgIntake = if (loggedDays > 0) totalIntake / loggedDays else 0.0

        val byDay = LinkedHashMap<String, Double>()
        for ((d, kg) in weightByDate) if (d in inWindow) byDay[d] = kg
        val weighDays = byDay.size

        if (loggedDays < MIN_LOGGED_DAYS || weighDays < MIN_WEIGH_DAYS) {
            val needFood = max(0, MIN_LOGGED_DAYS - loggedDays)
            val needWeigh = max(0, MIN_WEIGH_DAYS - weighDays)
            return Estimate(
                ok = false,
                estKcal = 0,
                avgIntakeKcal = avgIntake,
                slopeKgWeek = 0.0,
                loggedDays = loggedDays,
                weighDays = weighDays,
                windowDays = WINDOW_DAYS,
                confidence = "low",
                note = "还差 ≈$needFood 天饮食记录 / $needWeigh 次体重记录（至少 14 天饮食 + 4 次体重）",
            )
        }

        val sortedDates = byDay.keys.sorted()
        val lastDate = sortedDates.last()
        val daysSinceLastWeigh = daysBetween(lastDate, today)
        if (daysSinceLastWeigh > 7) {
            return Estimate(
                ok = false,
                estKcal = 0,
                avgIntakeKcal = avgIntake,
                slopeKgWeek = 0.0,
                loggedDays = loggedDays,
                weighDays = weighDays,
                windowDays = WINDOW_DAYS,
                confidence = "low",
                note = "最近 7 天没有称重记录，请先称一次体重（至少 14 天饮食 + 4 次体重）",
            )
        }

        val slopeKgDay = ewmaSlopeKgDay(dates, byDay)
        val slopeKgWeek = slopeKgDay * 7.0
        val estKcal = (avgIntake - slopeKgDay * KCAL_PER_KG_FAT).roundToInt()

        val latestKg = byDay[lastDate] ?: 0.0
        val bmr = SlCalc.bmr(goal.bodySex, goal.bodyAge, goal.bodyH, latestKg)
        if (bmr > 0.0 && (estKcal < 0.8 * bmr || estKcal > 2.5 * bmr)) {
            return Estimate(
                ok = false,
                estKcal = estKcal,
                avgIntakeKcal = avgIntake,
                slopeKgWeek = slopeKgWeek,
                loggedDays = loggedDays,
                weighDays = weighDays,
                windowDays = WINDOW_DAYS,
                confidence = "low",
                note = "估算值超出合理范围（按身体数据算的基础代谢约 ${bmr.roundToInt()} kcal/天），请检查记录是否完整",
            )
        }

        val confidence = when {
            loggedDays >= 21 && weighDays >= 8 -> "high"
            loggedDays >= 14 && weighDays >= 4 -> "medium"
            else -> "low"
        }
        val note = if (confidence == "low") "记录还少，估算仅供参考" else ""

        return Estimate(
            ok = true,
            estKcal = estKcal,
            avgIntakeKcal = avgIntake,
            slopeKgWeek = slopeKgWeek,
            loggedDays = loggedDays,
            weighDays = weighDays,
            windowDays = WINDOW_DAYS,
            confidence = confidence,
            note = note,
        )
    }

    // ===================== 应用 / 自动更新 =====================

    /** 用估算值算目标：dailyKcal(est, goal.weekly) → macros(kcal, goal.weight) → setGoal。 */
    fun apply(est: Estimate): Boolean = applyAt(est, SlData.today())

    private fun applyAt(est: Estimate, today: String): Boolean {
        if (!est.ok) return false
        return try {
            val goal = SlData.goal()
            val kcal = SlCalc.dailyKcal(est.estKcal.toDouble(), goal.weekly)
            val m = SlCalc.macros(kcal, goal.weight)
            val p = m.protein.roundToInt()
            val f = m.fat.roundToInt()
            val c = max(0, ((kcal - p * 4 - f * 9) / 4.0).roundToInt())
            SlData.setGoal(kcal = kcal, p = p.toDouble(), c = c.toDouble(), f = f.toDouble())
            val s = readState()
            writeState(s.copy(lastApplied = today, lastEst = est.estKcal, lastConfidence = est.confidence))
            true
        } catch (_: Throwable) {
            false
        }
    }

    /** 是否到了可以自动应用的时候：enabled 且（从未应用或距上次应用 >= 7 天）。 */
    fun isAutoDue(today: String = SlData.today()): Boolean {
        val s = readState()
        if (!s.enabled) return false
        if (s.lastApplied.isEmpty()) return true
        return daysBetween(s.lastApplied, today) >= 7
    }

    /**
     * 打开 App 时调用：只有 enabled 且距上次应用 >=7 天才执行；
     * 只有 confidence != "low" 且 ok 才 apply；成功记录 lastApplied 日期。
     */
    fun autoApplyIfDue(today: String = SlData.today()): Boolean {
        if (!isAutoDue(today)) return false
        val est = evaluate(today)
        if (!est.ok || est.confidence == "low") return false
        return applyAt(est, today)
    }

    /** 「我的」页面动态 TDEE 那一行的副标题：未开启 / 数据不足 / 已开启 → 估算值。 */
    fun stateSummary(): String {
        val s = readState()
        if (!s.enabled) return "未开启 · 用记录估每天真实消耗"
        return try {
            val e = evaluate()
            if (e.ok) "已开启 · 估算 ${SlData.nf(e.estKcal)} kcal/天" else "已开启 · 数据不足"
        } catch (_: Throwable) {
            "已开启 · 数据不足"
        }
    }

    // ===================== 纯函数：趋势斜率 =====================

    /** 对按天的 EWMA trend 序列做普通最小二乘斜率（单位：kg/天）。 */
    internal fun ewmaSlopeKgDay(dates: List<String>, byDay: Map<String, Double>): Double {
        val series = ArrayList<Double>()
        var prev = 0.0
        var started = false
        for (d in dates) {
            val kg = byDay[d]
            if (kg != null) {
                prev = if (!started) kg else EWMA_ALPHA * kg + (1.0 - EWMA_ALPHA) * prev
                started = true
                series.add(prev)
            } else if (started) {
                series.add(prev)
            }
        }
        return olsSlope(series)
    }

    private fun olsSlope(values: List<Double>): Double {
        val n = values.size
        if (n < 2) return 0.0
        val meanX = (n - 1) / 2.0
        val meanY = values.average()
        var num = 0.0
        var den = 0.0
        for (i in values.indices) {
            val dx = i - meanX
            num += dx * (values[i] - meanY)
            den += dx * dx
        }
        return if (den == 0.0) 0.0 else num / den
    }

    private fun daysBetween(from: String, to: String): Int {
        val a = SlData.parseKeyOrNull(from) ?: return Int.MAX_VALUE
        val b = SlData.parseKeyOrNull(to) ?: return Int.MAX_VALUE
        return Math.round((b.time - a.time) / 86400000.0).toInt()
    }
}
