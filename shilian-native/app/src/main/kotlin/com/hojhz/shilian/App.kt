package com.hojhz.shilian

import android.app.Application
import com.hojhz.shilian.core.SlStore
import com.hojhz.shilian.core.SlNotify
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.data.SlMigrator

/**
 * 食练 Application —— 全局单例入口。
 * SlStore 等核心组件在首次访问时惰性初始化，这里只负责挂住进程级上下文。
 */
class App : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        SlStore.init(this)
        // 旧版 Capacitor 数据迁移 → 加载食物库 → 一次性旧数据清理
        SlMigrator.migrate(this)
        SlData.init(this)
        try { com.hojhz.shilian.core.SlTdee.autoApplyIfDue() } catch (_: Throwable) {}
        // 本地提醒：建通知渠道；距上次排程超过 6 小时则后台重排一次
        SlNotify.init(this)
    }

    companion object {
        @Volatile
        lateinit var instance: App
            private set
    }
}
