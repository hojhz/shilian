package com.hojhz.shilian.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * 食练 · 提醒接收器。
 *
 * - 自定义 action ACTION_FIRE：到点发通知，并重排下一次（按星期重复）。
 * - 系统广播：开机 / 应用更新 / 时间或时区变化 / 精确闹钟权限变化 → 全量重排。
 */
class SlNotifyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val app = context.applicationContext
        when (action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            -> {
                try {
                    SlNotify.sync(app)
                } catch (e: Throwable) {
                    // ignore
                }
            }

            SlNotify.ACTION_FIRE -> {
                val item = intent.getStringExtra(SlNotify.EXTRA_ITEM) ?: return
                val id = intent.getIntExtra(SlNotify.EXTRA_ID, 0)
                val s = try {
                    SlNotify.read()
                } catch (e: Throwable) {
                    return
                }
                if (!s.master) return
                val it = s.items[item] ?: return
                if (!it.on) return
                val (title, body) = SlNotify.bodyFor(item)
                SlNotify.post(app, id, title, body, SlNotify.pageFor(item))
                try {
                    SlNotify.scheduleNext(app)
                } catch (e: Throwable) {
                    // ignore
                }
            }
        }
    }
}
