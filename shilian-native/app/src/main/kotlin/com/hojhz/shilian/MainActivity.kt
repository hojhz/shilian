package com.hojhz.shilian

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlNotify
import com.hojhz.shilian.data.SlData
import com.hojhz.shilian.databinding.ActivityMainBinding
import com.hojhz.shilian.ui.data.DataFragment
import com.hojhz.shilian.ui.home.HomeFragment
import com.hojhz.shilian.ui.me.MeFragment
import com.hojhz.shilian.ui.meal.MealAddFragment
import com.hojhz.shilian.ui.onboard.OnboardingFragment
import com.hojhz.shilian.ui.train.TrainFragment

/**
 * 单 Activity 壳：底部 4 tab + 自建 Nav 返回栈。
 */
class MainActivity : AppCompatActivity() {

    /**
     * 系统字号拉到 200% 时 SP 文本会整体翻倍，固定高度的列表行会挤/裁。
     * 在 base context 上把 fontScale 夹在安全范围（最大 1.3 倍），保留适度字号放大。
     */
    override fun attachBaseContext(newBase: Context) {
        val cfg = Configuration(newBase.resources.configuration)
        cfg.fontScale = cfg.fontScale.coerceIn(0.85f, 1.3f)
        super.attachBaseContext(newBase.createConfigurationContext(cfg))
    }

    private lateinit var binding: ActivityMainBinding

    private val tabEntries: List<Pair<View, Nav.Entry>> by lazy {
        listOf(
            binding.tabHome to Nav.Entry("home") { HomeFragment() },
            binding.tabTrain to Nav.Entry("train") { TrainFragment() },
            binding.tabData to Nav.Entry("data") { DataFragment() },
            binding.tabMe to Nav.Entry("me") { MeFragment() },
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 先关掉系统自带的 fitsSystemWindows，再设内容视图；insets 由 setupWindowInsets 自己处理
        WindowCompat.setDecorFitsSystemWindows(window, false)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupWindowInsets()

        Nav.attach(supportFragmentManager, R.id.nav_host)
        if (Nav.current() == null) {
            // 首次启动（profile.done == 0）先进引导；老用户/已完成直接进首页
            if (SlData.needOnboard()) {
                Nav.switchTab(Nav.Entry("onboarding") { OnboardingFragment() })
            } else {
                Nav.switchTab(Nav.Entry("home") { HomeFragment() })
            }
        }
        // 页面内部用 Nav.switchTab 切 tab（例如首页「今日训练」卡片）时，底部栏跟着变
        Nav.onChanged = { updateTabVisual(Nav.rootTag()) }
        tabEntries.forEach { (view, entry) ->
            view.setOnClickListener { selectTab(entry) }
        }
        updateTabVisual(Nav.rootTag())
        handleIntent(intent)
    }

    /**
     * 全面屏适配（Android 15 / targetSdk 35 起系统强制 edge-to-edge，内容会画到状态栏下面）。
     *
     * 统一在根容器上留出系统栏 + 刘海 + 输入法的高度：所有 tab 和子页都挂在 nav_host 里，
     * 因此逐页不需要（也不应该）各自再加 statusBar padding。
     */
    private fun setupWindowInsets() {
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
        }
        val root = binding.root
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            v.updatePadding(
                left = bars.left,
                top = bars.top,
                right = bars.right,
                bottom = maxOf(bars.bottom, ime.bottom),
            )
            insets
        }
        // 深浅色下状态栏/导航栏图标颜色跟着主题走（主题里写死 windowLightStatusBar=true，夜间会看不清）
        val night = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, root).apply {
            isAppearanceLightStatusBars = !night
            isAppearanceLightNavigationBars = !night
        }
        ViewCompat.requestApplyInsets(root)
    }

    /** 点本地提醒进来：按 intent 里的 page 跳到对应页面（meal-add / train-plan / data-trend）。 */
    private fun handleIntent(intent: Intent?) {
        val page = intent?.getStringExtra(SlNotify.EXTRA_PAGE) ?: return
        intent.removeExtra(SlNotify.EXTRA_PAGE)
        when (page) {
            SlNotify.PAGE_MEAL_ADD ->
                Nav.go(Nav.Entry("meal_add") { MealAddFragment.newInstance(SlData.today(), SlData.guessGrp(), "") })
            SlNotify.PAGE_TRAIN_PLAN ->
                Nav.switchTab(Nav.Entry("train") { TrainFragment() })
            SlNotify.PAGE_DATA_TREND ->
                Nav.switchTab(Nav.Entry("data") { DataFragment() })
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun selectTab(entry: Nav.Entry) {
        if (Nav.current()?.tag == entry.tag) return
        Nav.switchTab(entry)
    }

    /** 高亮当前 tab：图标着色 + 文字颜色。 */
    private fun updateTabVisual(tag: String?) {
        val active = ContextCompat.getColor(this, R.color.text)
        val inactive = ContextCompat.getColor(this, R.color.muted2)
        // 引导页不是 4 个 tab 之一：不显示底部栏，也不给任何 tab 高亮
        val isTab = tag == "home" || tag == "train" || tag == "data" || tag == "me"
        binding.tabbar.visibility = if (isTab) View.VISIBLE else View.GONE
        val map = mapOf(
            "home" to binding.tabHome,
            "train" to binding.tabTrain,
            "data" to binding.tabData,
            "me" to binding.tabMe,
        )
        map.forEach { (key, group) ->
            val color = if (key == tag) active else inactive
            for (i in 0 until group.childCount) {
                val child = group.getChildAt(i)
                if (child is ImageView) child.setColorFilter(color)
                if (child is TextView) child.setTextColor(color)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (Nav.back()) return
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onDestroy() {
        // 正常退出才断引用；进程被系统回收（非 finishing）时保留栈与 FM，等系统恢复
        if (isFinishing) {
            Nav.onChanged = null
            Nav.detach()
        }
        super.onDestroy()
    }
}
