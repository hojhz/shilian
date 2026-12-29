package com.hojhz.shilian.core

import com.hojhz.shilian.data.SlData
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 蓝牙体重秤的本地状态：sl.scale.v1
 *   { "name": "AFU-BH-TZ-B1", "address": "..", "lastKg": 66.7, "lastAt": 1798446785000 }
 *
 * 体重记录本身仍写 sl.weight.v1（SlData.addWeight）；同一天再称会覆盖当天的记录。
 */
object SlScale {

    const val KEY = "sl.scale.v1"

    data class Last(val name: String, val address: String, val kg: Double, val at: Long)

    fun last(): Last? {
        val o = SlStore.getJson(KEY) ?: return null
        val kg = if (o.has("lastKg")) o.optDouble("lastKg", Double.NaN) else o.optDouble("lastWeight", Double.NaN)
        if (kg.isNaN() || kg <= 0.0) return null
        return Last(
            name = o.optString("name", ""),
            address = o.optString("address", ""),
            kg = kg,
            at = o.optLong("lastAt", o.optLong("lastWeightAt", 0L)),
        )
    }

    /** 连接前记住这次扫到的设备（可选）。 */
    fun rememberDevice(name: String, address: String) {
        val o = SlStore.getJson(KEY) ?: JSONObject()
        o.put("name", name)
        o.put("address", address)
        SlStore.putJson(KEY, o)
    }

    /** 收到最终体重后调用：写 SlData 的体重记录（同一天覆盖），并记 lastKg/lastAt。 */
    fun recordWeight(kg: Double): Double? {
        val w = SlData.addWeight(kg, SlData.today()) ?: return null
        val o = SlStore.getJson(KEY) ?: JSONObject()
        val now = System.currentTimeMillis()
        o.put("lastKg", w.kg)
        o.put("lastAt", now)
        o.put("lastWeight", w.kg)
        o.put("lastWeightAt", now)
        SlStore.putJson(KEY, o)
        return w.kg
    }

    fun lastWeightKg(): Double? = last()?.kg

    fun lastSummary(): String = summary()

    /** 「我的」设置行的简短状态。 */
    fun summary(): String {
        val l = last() ?: return "未连接过 · 支持薄荷健康 B1"
        val at = if (l.at > 0) {
            SimpleDateFormat("M 月 d 日 HH:mm", Locale.CHINA).format(Date(l.at))
        } else ""
        return "上次 ${String.format(Locale.US, "%.1f", l.kg)} kg" +
            if (at.isNotEmpty()) " · $at" else ""
    }
}
