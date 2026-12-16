package com.hojhz.shilian.core

import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.FragmentTransaction
import androidx.lifecycle.Lifecycle

/**
 * 食练自建返回栈 —— 业务返回完全由本栈驱动。
 *
 * 关键点（这是「根治乱跳」的核心）：
 *  1. 不用 FragmentManager 的 back stack，系统隐式回退一律不参与业务返回；
 *  2. 入栈用 add + hide，退栈用 remove + show —— 上一页的实例被原样保留，
 *     滚动位置、已输入内容、选中状态都不会丢（早期用 replace() 会重建 Fragment）；
 *  3. 每次入栈生成唯一实例 tag（`业务tag#序号`），同一个业务 tag 二次入栈
 *     不会再命中旧实例导致参数串页；
 *  4. 栈底条目（root）就是当前底部 tab：rootTag() 供 MainActivity 高亮 tab；
 *  5. 任何栈变化（go/back/backTo/reset）都会触发 onChanged，界面不用各自刷新。
 *
 * 用法：
 *   Nav.attach(supportFragmentManager, R.id.nav_host)
 *   Nav.go(Nav.Entry("meal_add") { MealAddFragment.newInstance(id) })
 *   if (!Nav.back()) finish()
 */
object Nav {

    /** 一个页面条目：tag 用于识别与回退定位，factory 负责创建 Fragment 实例。 */
    class Entry(val tag: String, val factory: () -> Fragment)

    /** 栈内一条：一次入栈 = 一个 Fragment 实例。 */
    private class Item(val entry: Entry, val frag: Fragment, val uid: Int)

    private val stack = ArrayDeque<Item>()

    private var fm: FragmentManager? = null
    private var containerId: Int = 0
    private var seq: Int = 0

    /** 栈变化回调（MainActivity 用它刷新底部 tab 高亮）。 */
    @Volatile
    var onChanged: (() -> Unit)? = null

    /** 绑定 FragmentManager 与容器 id；MainActivity.onCreate 中调用一次。 */
    fun attach(fragmentManager: FragmentManager, container: Int) {
        fm = fragmentManager
        containerId = container
    }

    private fun manager(): FragmentManager =
        fm ?: throw IllegalStateException("Nav.attach() 尚未调用")

    private fun notifyChanged() {
        try {
            onChanged?.invoke()
        } catch (_: Throwable) {
            // 回调异常不能影响导航
        }
    }

    private fun addItem(item: Item) {
        val m = manager()
        val tx = m.beginTransaction()
        // 隐藏当前页（保留实例）并压到 STARTED：返回时重新 RESUMED，页面 onResume 才刷新数据
        stack.lastOrNull()?.let { cur ->
            if (cur.frag.isAdded) {
                if (!cur.frag.isHidden) tx.hide(cur.frag)
                tx.setMaxLifecycle(cur.frag, Lifecycle.State.STARTED)
            }
        }
        tx.add(containerId, item.frag, "${item.entry.tag}#${item.uid}")
        tx.commitAllowingStateLoss()
        stack.addLast(item)
        notifyChanged()
    }

    /** 把 prev 恢复成可见 + RESUMED（触发 onResume，页面据此刷新数据）。 */
    private fun showResumed(tx: FragmentTransaction, prev: Item?) {
        if (prev == null) return
        if (prev.frag.isAdded) {
            tx.show(prev.frag)
            tx.setMaxLifecycle(prev.frag, Lifecycle.State.RESUMED)
        }
    }

    /** 入栈并展示。 */
    fun go(entry: Entry) {
        seq += 1
        addItem(Item(entry, entry.factory(), seq))
    }

    /**
     * 返回上一页：弹掉当前页并重新显示上一页。
     * 栈里只剩根页面时返回 false（不弹栈），由调用方决定是否 finish。
     */
    fun back(): Boolean {
        if (stack.size <= 1) return false
        popTop()
        return true
    }

    /** 弹掉栈顶：移除其实例，恢复上一页。 */
    private fun popTop() {
        if (stack.size <= 1) return
        val cur = stack.removeLast()
        val m = manager()
        val tx = m.beginTransaction()
        if (cur.frag.isAdded) tx.remove(cur.frag)
        showResumed(tx, stack.lastOrNull())
        tx.commitAllowingStateLoss()
        notifyChanged()
    }

    /** 回退到指定 tag 的条目（保留该条目本身）。找不到返回 false。 */
    fun backTo(tag: String): Boolean {
        val idx = stack.indexOfLast { it.entry.tag == tag }
        if (idx < 0) return false
        val m = manager()
        val tx = m.beginTransaction()
        while (stack.size > idx + 1) {
            val dropped = stack.removeLast()
            if (dropped.frag.isAdded) tx.remove(dropped.frag)
        }
        showResumed(tx, stack.lastOrNull())
        tx.commitAllowingStateLoss()
        notifyChanged()
        return true
    }

    /**
     * 重置：清空栈并以 root 作为唯一根页面。
     *
     * 注意「进程被杀后系统恢复 Fragment」的情况：容器里可能还挂着上次的 Fragment
     * 实例（恢复出来的），它们不在本栈里。这里一并移除，否则会和新的 root 叠在一起显示。
     */
    fun reset(root: Entry) {
        val m = manager()
        val tx = m.beginTransaction()
        while (stack.isNotEmpty()) {
            val dropped = stack.removeLast()
            if (dropped.frag.isAdded) tx.remove(dropped.frag)
        }
        if (containerId != 0) {
            for (f in m.fragments) {
                if (f.id == containerId && f.isAdded) {
                    tx.remove(f)
                }
            }
        }
        seq += 1
        val item = Item(root, root.factory(), seq)
        tx.add(containerId, item.frag, "${root.tag}#${item.uid}")
        tx.commitAllowingStateLoss()
        stack.addLast(item)
        notifyChanged()
    }

    /** 切换底部 tab：清空栈，以 entry 为新根。 */
    fun switchTab(entry: Entry) {
        reset(entry)
    }

    /** 当前栈顶条目；栈空返回 null。 */
    fun current(): Entry? = stack.lastOrNull()?.entry

    /** 栈底条目（当前底部 tab）；栈空返回 null。 */
    fun rootTag(): String? = stack.firstOrNull()?.entry?.tag

    /** 当前栈深度（调试/判断用）。 */
    fun size(): Int = stack.size

    /** 清空栈引用（Activity 真正销毁时调用，避免静态引用泄漏）。 */
    fun detach() {
        stack.clear()
        fm = null
        containerId = 0
        onChanged = null
    }
}
