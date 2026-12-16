package com.hojhz.shilian.core

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONObject

/**
 * 食练本地键值存储 —— SharedPreferences 单例包装。
 *
 * 约定：值以字符串存；JSON 值存为序列化后的字符串，读时解析成 JSONObject。
 */
object SlStore {

    private const val PREFS_NAME = "shilian_store"

    @Volatile
    private var prefs: SharedPreferences? = null

    /** 在 Application.onCreate 里调用一次；重复调用安全。 */
    fun init(context: Context) {
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    prefs = context.applicationContext
                        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                }
            }
        }
    }

    private fun p(): SharedPreferences =
        prefs ?: throw IllegalStateException("SlStore.init() 尚未调用")

    /** 读字符串；key 不存在时返回 def。 */
    fun getString(key: String, def: String = ""): String = p().getString(key, def) ?: def

    /** 写字符串（同步 commit）。 */
    fun putString(key: String, value: String) {
        p().edit().putString(key, value).apply()
    }

    /** 读 JSON 对象；key 不存在或内容非法时返回 null。 */
    fun getJson(key: String): JSONObject? {
        val raw = p().getString(key, null) ?: return null
        if (raw.isEmpty()) return null
        return try {
            JSONObject(raw)
        } catch (e: Exception) {
            null
        }
    }

    /** 写 JSON 对象（同步 commit）。 */
    fun putJson(key: String, obj: JSONObject) {
        p().edit().putString(key, obj.toString()).apply()
    }

    /** 删除某个 key。 */
    fun remove(key: String) {
        p().edit().remove(key).apply()
    }

    /** 返回全部键值快照（String -> Any?）。 */
    fun all(): Map<String, *> = p().all ?: emptyMap<String, Any?>()

    /** 清空全部数据。 */
    fun clear() {
        p().edit().clear().apply()
    }
}
