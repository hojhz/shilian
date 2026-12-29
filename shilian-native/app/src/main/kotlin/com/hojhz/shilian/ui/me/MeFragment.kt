package com.hojhz.shilian.ui.me

import android.graphics.Typeface
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.StyleSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlScale
import com.hojhz.shilian.core.SlTdee
import com.hojhz.shilian.databinding.FragmentMeBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi
import com.hojhz.shilian.ui.train.TrainPlanFragment
import kotlin.math.abs
import kotlin.math.max

/** 我的 tab：头像 / 体重卡 / 目标卡 / 设置行 / 清空记录 / 备份提醒。 */
class MeFragment : Fragment() {

    private var _binding: FragmentMeBinding? = null
    private val binding get() = _binding!!

    private val settingRefs = ArrayList<DmUi.RowRefs>()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentMeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "我的"
        binding.topbar.btnBack.visibility = View.GONE

        binding.cardWeight.setOnClickListener {
            DmUi.showWeightSheet(requireContext()) { render() }
        }
        binding.tvGoalEdit.setOnClickListener {
            Nav.go(Nav.Entry("goal_edit") { GoalEditFragment() })
        }
        binding.tvClear.setOnClickListener {
            DmUi.confirm(
                requireContext(),
                "清空所有记录",
                "清空全部饮食、体重、训练与目标数据？此操作不可撤销，建议先导出备份。",
                "清空",
            ) {
                DmData.clearAllRecords()
                DmUi.toast(requireContext(), "已清空所有记录")
                // 清空后 profile.done=0（SlData.clearAll 删掉了 sl.profile.v1）→ 和首启一样进引导页；
                // onboarding 不是 tab，MainActivity 的 updateTabVisual 会自动隐藏底部栏
                Nav.switchTab(Nav.Entry("onboarding") { com.hojhz.shilian.ui.onboard.OnboardingFragment() })
            }
        }
        binding.tvBackupTip.setOnClickListener {
            Nav.go(Nav.Entry("data_export") { DataExportFragment() })
        }

        settingRefs.clear()
        settingRefs.add(
            // sub = " "：先占位，render() 会把真实摘要写进 sub（addRow 只有 spec.sub 非空才创建副标题控件）
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "训练计划", sub = " ", chevron = true)) {
                // 训练计划是「训练」tab 的根页（没有返回按钮），从我的页应切到该 tab，而不是压栈
                Nav.switchTab(Nav.Entry("train") { com.hojhz.shilian.ui.train.TrainFragment() })
            }
        )
        settingRefs.add(
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "提醒时间", sub = " ", chevron = true)) {
                Nav.go(Nav.Entry("remind") { RemindFragment() })
            }
        )
        settingRefs.add(
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "健康数据", sub = " ", chevron = true)) {
                Nav.go(Nav.Entry("health_connect") { HealthConnectFragment() })
            }
        )
        settingRefs.add(
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "单位与偏好", sub = " ", chevron = true)) {
                Nav.go(Nav.Entry("settings_pref") { SettingsPrefFragment() })
            }
        )
        settingRefs.add(
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "数据导出", sub = " ", chevron = true)) {
                Nav.go(Nav.Entry("data_export") { DataExportFragment() })
            }
        )
        settingRefs.add(
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "关于食练", sub = " ", chevron = true)) {
                Nav.go(Nav.Entry("about") { AboutFragment() })
            }
        )
        settingRefs.add(
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "动态 TDEE", sub = " ", chevron = true)) {
                Nav.go(Nav.Entry("tdee") { TdeeFragment() })
            }
        )
        settingRefs.add(
            DmUi.addRow(binding.rowsSettings, DmUi.RowSpec(title = "蓝牙体重秤", sub = " ", chevron = true)) {
                Nav.go(Nav.Entry("scale") { ScaleFragment() })
            }
        )

        render()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    private fun render() {
        val b = _binding ?: return
        val ctx = requireContext()
        val p = DmData.pref()
        val goal = DmData.goal()
        val prof = DmData.profile()
        val last = DmData.lastWeight()

        // 头部
        b.tvName.text = prof.name.ifEmpty { "我" }
        b.tvInitial.text = prof.name.ifEmpty { "食" }.take(1)
        val days = DmData.dayIndex()
        val sb = SpannableStringBuilder("减脂中 · 第 ")
        val start = sb.length
        sb.append(days.toString())
        sb.setSpan(StyleSpan(Typeface.BOLD), start, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        sb.append(" 天")
        b.tvDays.text = sb

        val wiped = DmData.legacyWiped()
        if (wiped > 0) {
            b.tvLegacyTip.visibility = View.VISIBLE
            b.tvLegacyTip.text = "已清掉旧版本预置的 $wiped 条示例体重记录，那些不是你自己记的。"
        } else {
            b.tvLegacyTip.visibility = View.GONE
        }

        // 体重卡
        b.tvWeightUnit.text = DmData.wu(p)
        if (last == null) {
            b.tvWeightNum.text = "—"
            b.tvWeightDelta.text = "还没记过"
            b.tvWeightDelta.setTextColor(DmUi.col(ctx, R.color.muted))
        } else {
            b.tvWeightNum.text = DmData.w(last.kg, p)
            val base = goal.start
            if (base <= 0) {
                b.tvWeightDelta.text = ""
            } else {
                val diffKg = last.kg - base
                if (abs(diffKg) < 0.05) {
                    b.tvWeightDelta.text = "与起始持平"
                    b.tvWeightDelta.setTextColor(DmUi.col(ctx, R.color.muted))
                } else {
                    val diff = when (p.weight) {
                        "lb" -> diffKg * 2.20462
                        "jin" -> diffKg * 2.0
                        else -> diffKg
                    }
                    b.tvWeightDelta.text = "比起始 " + (if (diff < 0) "−" else "+") +
                        DmData.fmt1(abs(diff)) + " " + DmData.wu(p)
                    b.tvWeightDelta.setTextColor(
                        DmUi.col(ctx, if (diff < 0) R.color.success_ink else R.color.warning)
                    )
                }
            }
        }

        // 目标卡
        val cur = last?.kg ?: goal.start
        val remain = max(0.0, cur - goal.weight)
        b.tvGoalTitle.text = if (last != null) "目标 · 还差 " + DmData.wf(remain, p) else "目标"
        b.tvGoalWeightVal.text = DmData.w(goal.weight, p)
        b.tvGoalWeightUnit.text = DmData.wu(p)
        b.tvGoalWeeklyVal.text = DmData.w(goal.weekly, p)
        b.tvGoalWeeklyUnit.text = DmData.wu(p)
        b.tvGoalKcalVal.text = DmData.k(goal.kcal, p)
        b.tvGoalKcalUnit.text = DmData.ku(p)

        // 备份提醒
        val age = DmData.backupAgeDays()
        if (age == null || age > 7) {
            b.tvBackupTip.visibility = View.VISIBLE
            b.tvBackupTip.text =
                (if (age == null) "还没备份过" else "上次备份是 $age 天前") + "，导一份存着更稳。 去备份 ›"
        } else {
            b.tvBackupTip.visibility = View.GONE
        }

        // 设置行副标题
        if (settingRefs.size >= 6) {
            settingRefs[0].sub?.text =
                "${DmData.planName()} · 第 ${DmData.weekIndex()} 周 · ${DmData.planDayCount()} 个训练日"
            settingRefs[1].sub?.text = DmData.remindSummary(DmData.remind())

            val hcOn = DmData.hcEnabled()
            val lastSync = DmData.hcLastSync()
            settingRefs[2].sub?.text = when {
                !hcOn -> "已关闭 · 读取活动消耗"
                lastSync > 0 -> "Health Connect · 上次同步 " + DmData.dateTime(lastSync)
                else -> "Health Connect · 读取活动消耗"
            }
            settingRefs[3].sub?.text = DmData.prefSummary(p)
            settingRefs[4].sub?.text = "CSV · JSON 备份 · ${DmData.allMeals().size} 天记录"
            settingRefs[5].sub?.text = "版本 ${DmData.appVersion(ctx)} · 本地存储"
        }
        if (settingRefs.size >= 7) {
            settingRefs[6].sub?.text = SlTdee.stateSummary()
        }
        if (settingRefs.size >= 8) {
            settingRefs[7].sub?.text = SlScale.summary()
        }

        b.tvVer.text = "食练 ${DmData.appVersion(ctx)} · 本地版"
    }
}
