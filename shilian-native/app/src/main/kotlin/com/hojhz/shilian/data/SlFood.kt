package com.hojhz.shilian.data

import android.content.Context
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader

/**
 * 食物库（内置 62 + 扩展 1714 + 中餐菜品 3274 = 5050 条）。
 * 数据来自 assets/food.json，由 tools/build_food.py 从旧版 web 数据转换生成。
 *
 * 字段：kcal/p/c/f 均为「每 100g」，g 是常用份量（g）。
 */
object SlFood {

    /** 与旧版 SLD.CATS 一致；「常吃」不是真实分类，只是搜索页的默认 chip。 */
    val CATS = listOf("常吃", "主食", "蛋白质", "蔬菜", "水果", "菜品", "零食", "饮品", "调味品")

    /** 自定义食物可选分类（跳过「常吃」）。 */
    val EDIT_CATS = CATS.filter { it != "常吃" }

    data class Food(
        val id: String,
        val nm: String,
        val cat: String,
        val kcal: Double,
        val p: Double,
        val c: Double,
        val f: Double,
        val g: Int,
        val py: String = "",
        val pyi: String = "",
        val alias: String = "",
        val source: String = "",
    )

    @Volatile
    private var loaded: List<Food> = emptyList()

    @Volatile
    private var byId: Map<String, Food> = emptyMap()

    @Volatile
    private var initStarted = false

    /** 从 assets 加载一次；线程安全、幂等。失败时返回已加载的部分（可能为空）。 */
    fun ensureLoaded(context: Context): List<Food> {
        if (loaded.isNotEmpty()) return loaded
        synchronized(this) {
            if (loaded.isNotEmpty()) return loaded
            initStarted = true
            loaded = loadFromAssets(context.applicationContext)
            val map = HashMap<String, Food>(loaded.size * 2)
            loaded.forEach { map[it.id] = it }
            byId = map
            return loaded
        }
    }

    fun isLoaded(): Boolean = loaded.isNotEmpty()

    fun all(): List<Food> = loaded

    fun byId(id: String): Food? = byId[id]

    private fun loadFromAssets(ctx: Context): List<Food> {
        val out = ArrayList<Food>(5200)
        try {
            ctx.assets.open("food.json").use { ins ->
                val sb = StringBuilder()
                BufferedReader(InputStreamReader(ins, Charsets.UTF_8), 1 shl 16).use { br ->
                    val buf = CharArray(8192)
                    while (true) {
                        val n = br.read(buf)
                        if (n < 0) break
                        sb.append(buf, 0, n)
                    }
                }
                val root = JSONObject(sb.toString())
                val arr = root.optJSONArray("items") ?: JSONArray()
                for (i in 0 until arr.length()) {
                    val a = arr.optJSONArray(i) ?: continue
                    if (a.length() < 8) continue
                    out.add(
                        Food(
                            id = a.optString(0),
                            nm = a.optString(1),
                            cat = a.optString(2, "菜品"),
                            kcal = a.optDouble(3, 0.0),
                            p = a.optDouble(4, 0.0),
                            c = a.optDouble(5, 0.0),
                            f = a.optDouble(6, 0.0),
                            g = a.optInt(7, 100).let { if (it <= 0) 100 else it },
                            py = a.optString(8, ""),
                            pyi = a.optString(9, ""),
                            alias = a.optString(10, ""),
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Log.w("SlFood", "加载 food.json 失败", e)
        }
        return out
    }

    /**
     * 本地搜索，语义对齐旧版 SLD.search：
     * 名称完全匹配 > 名称前缀 > 名称包含 / 别名包含 > 拼音前缀 > 拼音包含 > 拼音首字母 > id 包含；
     * 同分时「代表值」优先，其次名称短优先。
     * 传入自定义食物列表一起搜，cat 对两者都生效；cat 为「常吃」或空时不筛分类。
     */
    fun search(q: String, cat: String, custom: List<Food> = emptyList()): List<Food> {
        val query = q.trim()
        val pool: List<Food> = if (cat.isNotEmpty() && cat != "常吃") {
            all().filter { it.cat == cat } + custom.filter { it.cat == cat }
        } else {
            all() + custom
        }
        // 空关键词不截断：调用方（搜索页）自己分页显示并展示真实总数，
        // 否则只看到前 30 条会让人以为「食物库只有 30 条」。
        if (query.isEmpty()) return pool

        val ql = query.lowercase().replace(Regex("\\s+"), "")
        val scored = ArrayList<Pair<Int, Food>>()
        for (f in pool) {
            val nm = f.nm.lowercase().replace(Regex("\\s+"), "")
            val py = f.py.lowercase()
            val pyi = f.pyi.lowercase()
            val alias = f.alias.lowercase()
            val idl = f.id.lowercase()
            val score = when {
                nm == ql -> 0
                nm.startsWith(ql) -> 1
                nm.contains(ql) -> 2
                alias.isNotEmpty() && alias.contains(ql) -> 2
                py.startsWith(ql) -> 3
                py.contains(ql) -> 4
                pyi.contains(ql) -> 5
                idl.contains(ql) -> 6
                else -> -1
            }
            if (score >= 0) scored.add(score to f)
        }
        val rep = Regex("代表值")
        scored.sortWith(Comparator { a, b ->
            if (a.first != b.first) return@Comparator a.first - b.first
            val ar = if (rep.containsMatchIn(a.second.nm)) 0 else 1
            val br = if (rep.containsMatchIn(b.second.nm)) 0 else 1
            if (ar != br) return@Comparator ar - br
            a.second.nm.length - b.second.nm.length
        })
        return scored.map { it.second }
    }
}
