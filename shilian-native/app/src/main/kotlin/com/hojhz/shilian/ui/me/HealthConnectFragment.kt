package com.hojhz.shilian.ui.me

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlHealth
import com.hojhz.shilian.databinding.FragmentHealthConnectBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi

/** 健康数据：Health Connect 连接状态 / 授权并同步 / 开关 / 最近同步 / 近 7 天。 */
class HealthConnectFragment : Fragment() {

    private var _binding: FragmentHealthConnectBinding? = null
    private val binding get() = _binding!!

    private var stateTitle = "检测中…"
    private var stateSub = "—"
    private var dotColorRes = R.color.line_strong
    private var authed = false
    private var syncing = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentHealthConnectBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "健康数据"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        binding.swHc.setOnCheckedChangeListener { _, checked ->
            if (DmData.hcEnabled() != checked) {
                DmData.setHcEnabled(checked)
                render()
            }
        }
        binding.btnAuth.setOnClickListener { onAuthClicked() }
        binding.btnSettings.setOnClickListener {
            if (!SlHealth.openSettings(requireContext())) {
                DmUi.toast(requireContext(), "请在系统设置 → 健康连接 中授权食练")
            }
        }

        render()
        checkStatus()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) checkStatus()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun checkStatus() {
        val ctx = requireContext()
        val st = SlHealth.status(ctx)
        if (!st.available) {
            val low = st.androidSdk < 34
            stateTitle = if (low) "系统版本太低" else "系统未安装 Health Connect"
            stateSub = if (low) {
                "Health Connect 需安卓 14 及以上；本机安卓 ${st.androidSdk}，可到应用商店单独安装「健康服务 / Health Connect」后再试"
            } else if (st.reason == "provider_update_required") {
                "请到应用商店更新「健康服务 / Health Connect」"
            } else {
                "请先安装「健康服务 / Health Connect」"
            }
            dotColorRes = R.color.warning
            authed = false
            render()
            return
        }
        SlHealth.grantedAsync(ctx) { g ->
            if (_binding == null) return@grantedAsync
            authed = g.readCalories || g.readSteps
            if (authed) {
                stateTitle = "已连接"
                stateSub = if (g.readSteps) "可读取系统步数并按体重折算消耗" else "可读取系统里的活跃热量"
                dotColorRes = R.color.success
            } else {
                stateTitle = "尚未授权"
                stateSub = "点「授权并同步」允许食练读取步数"
                dotColorRes = R.color.warning
            }
            render()
        }
    }

    private fun onAuthClicked() {
        if (syncing) return
        val ctx = requireContext()
        if (!DmData.hcEnabled()) DmData.setHcEnabled(true)

        val st = SlHealth.status(ctx)
        if (!st.available) {
            checkStatus()
            DmUi.toast(ctx, "本机暂不可用 Health Connect")
            return
        }
        SlHealth.grantedAsync(ctx) { g ->
            if (_binding == null) return@grantedAsync
            if (g.readCalories || g.readSteps) {
                doSync()
            } else {
                requestPermission()
            }
        }
    }

    private fun requestPermission() {
        val act = activity ?: return
        SlHealth.requestPermission(act) { g ->
            if (_binding == null) return@requestPermission
            if (g.readCalories || g.readSteps) {
                authed = true
                doSync()
            } else {
                stateTitle = "未获得授权"
                stateSub = "需要允许「步数 / 活动消耗」的读取权限"
                dotColorRes = R.color.warning
                render()
                DmUi.toast(requireContext(), "未获得授权")
            }
        }
    }

    private fun doSync() {
        val ctx = requireContext()
        syncing = true
        stateTitle = "同步中…"
        stateSub = "正在读取最近 30 天的健康数据"
        dotColorRes = R.color.warning
        render()
        SlHealth.syncAsync(ctx, 30, null) { r ->
            syncing = false
            if (_binding == null) return@syncAsync
            if (r.ok) {
                stateTitle = "已同步"
                stateSub = "本次写入 ${r.days} 天的活动数据" +
                    if (r.steps > 0) "（${r.steps} 天步数）" else ""
                dotColorRes = R.color.success
                authed = true
            } else {
                stateTitle = if (r.reason == "unauthorized") "未获得授权" else "同步失败"
                stateSub = when (r.reason) {
                    "disabled" -> "健康数据开关关着"
                    "unauthorized" -> "需要允许「步数 / 活动消耗」的读取权限"
                    "busy" -> "正在同步，请稍候"
                    else -> "请稍后再试"
                }
                dotColorRes = R.color.warning
            }
            render()
        }
    }

    private fun render() {
        val b = _binding ?: return
        val ctx = requireContext()
        val enabled = DmData.hcEnabled()
        val lastSync = DmData.hcLastSync()

        b.swHc.isChecked = enabled

        val title: String
        val sub: String
        val dotRes: Int
        if (!enabled) {
            title = "已关闭"
            sub = "打开开关后才会读取健康数据"
            dotRes = R.color.line_strong
        } else {
            title = stateTitle
            sub = stateSub
            dotRes = dotColorRes
        }
        b.viewDot.backgroundTintList = ColorStateList.valueOf(DmUi.col(ctx, dotRes))
        b.tvState.text = title
        b.tvStateSub.text = sub
        b.tvLast.text = if (lastSync > 0) DmData.dateTime(lastSync) else "尚未同步"
        b.btnAuth.text = if (authed || lastSync > 0) "再次同步" else "授权并同步"
        b.btnAuth.alpha = if (!enabled) 0.45f else 1f

        renderDays()
    }

    private fun renderDays() {
        val b = _binding ?: return
        val ctx = requireContext()
        val days = DmData.hcLastDays(7)
        val today = days.lastOrNull() ?: DmData.today()
        b.daysRow.removeAllViews()
        for (d in days) {
            val v = DmData.hcBurnFor(d)
            val steps = DmData.hcStepsFor(d)
            val box = LinearLayout(ctx)
            box.orientation = LinearLayout.VERTICAL
            box.gravity = Gravity.CENTER
            box.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_dm_day)
            box.setPadding(DmUi.dp(ctx, 8f), DmUi.dp(ctx, 10f), DmUi.dp(ctx, 8f), DmUi.dp(ctx, 10f))
            box.minimumWidth = DmUi.dp(ctx, 66f)

            val valTv = DmUi.tv(ctx, v.toString(), 15f, DmUi.col(ctx, R.color.text), bold = true)
            valTv.gravity = Gravity.CENTER
            box.addView(valTv)

            val label = if (d == today) "今天" else DmData.d2(d)
            val sub = if (steps > 0) "$label · ${steps}步" else label
            val subTv = DmUi.tv(ctx, sub, 10f, DmUi.col(ctx, R.color.muted))
            subTv.gravity = Gravity.CENTER
            val slp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            slp.topMargin = DmUi.dp(ctx, 3f)
            box.addView(subTv, slp)

            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.marginEnd = DmUi.dp(ctx, 8f)
            b.daysRow.addView(box, lp)
        }
    }
}
