package com.hojhz.shilian.data

import android.content.Context
import android.util.Log
import com.hojhz.shilian.core.SlStore
import org.json.JSONObject
import java.io.File

/**
 * 旧版（Capacitor）数据迁移。
 *
 * 旧版 store.js 把整个 localStorage 快照写成 `context.filesDir/store.json`：
 *   { "sl.meal.v1": "<JSON 字符串>", "sl.goal.v1": "...", ... }
 * 注意值都是「字符串」（localStorage 语义），所以要二次解析后再灌进 SlStore。
 *
 * 规则：
 *  - 只迁移 `sl.` 前缀的键；目标键已存在则不覆盖（新版数据优先）
 *  - 成功后写 sl.migr.v1 标记，避免重复迁移；但「旧文件不存在」不打标记，
 *    以便旧版数据稍后出现时还能迁
 *  - 任何异常都吞掉，绝不阻塞启动
 */
object SlMigrator {

    private const val TAG = "SlMigrator"
    private const val FILE_NAME = "store.json"

    /** @return 迁进来的键数量；0 表示没迁（文件不存在/已迁过/解析失败）。 */
    fun migrate(context: Context): Int {
        val app = context.applicationContext
        try {
            // 已经迁过：sl.migr.v1 里有 migrated 字段（旧版自己写的 migr 只有 at/wiped）
            val mark = SlStore.getJson(SlData.K_MIG)
            if (mark != null && mark.optBoolean("migrated", false)) return 0
            val file = File(app.filesDir, FILE_NAME)
            if (!file.isFile) return 0
            val text = try {
                file.readText(Charsets.UTF_8)
            } catch (e: Exception) {
                Log.w(TAG, "读 store.json 失败", e)
                return 0
            }
            if (text.isBlank()) return 0
            val root = try {
                JSONObject(text)
            } catch (e: Exception) {
                Log.w(TAG, "store.json 不是合法 JSON，跳过迁移", e)
                return 0
            }
            var n = 0
            val keys = root.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                // 旧版计划键是 plan-data.js 里的字面量（不是 sl. 前缀），单独放行，
                // 否则用户升级后自己改过的训练计划会丢
                if (!k.startsWith("sl.") && k != SlPlan.KEY) continue
                if (k == SlData.K_MIG) continue
                // 目标已有值：新版数据优先，不覆盖
                if (SlStore.getString(k, "").isNotEmpty()) continue
                val raw = root.opt(k)
                val v: String = when (raw) {
                    null, JSONObject.NULL -> continue
                    is String -> raw
                    else -> raw.toString() // 容错：万一旧文件里不是字符串
                }
                if (v.isEmpty()) continue
                SlStore.putString(k, v)
                n++
            }
            // 打迁移标记（保留旧版 migrate 写的 at/wiped 字段）
            val m = SlStore.getJson(SlData.K_MIG) ?: JSONObject()
            m.put("migrated", true)
            m.put("migratedAt", System.currentTimeMillis())
            m.put("migratedKeys", n)
            SlStore.putJson(SlData.K_MIG, m)
            Log.i(TAG, "从旧版 store.json 迁移 $n 个键")
            return n
        } catch (e: Exception) {
            Log.w(TAG, "迁移异常（已忽略）", e)
            return 0
        }
    }
}
