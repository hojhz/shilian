package com.hojhz.shilian.ui.me

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlUpdate
import com.hojhz.shilian.databinding.FragmentAboutBinding
import com.hojhz.shilian.ui.data.DmData
import com.hojhz.shilian.ui.data.DmUi

/** 关于食练：版本号 / 更新内容 / 检查更新 / 数据在哪 / 隐私条款入口。 */
class AboutFragment : Fragment() {

    private var _binding: FragmentAboutBinding? = null
    private val binding get() = _binding!!

    private data class Change(val v: String, val d: String, val items: List<String>)

    private val changes = listOf(
        Change(
            "0.6.7", "2026-12-29", listOf(
                "所有显示体重的地方统一改成小数点后两位",
            )
        ),
        Change(
            "0.6.6", "2026-12-29", listOf(
                "新增蓝牙体重秤：我的 → 蓝牙体重秤，搜索薄荷健康 B1（AFU-BH-TZ-B1）并连接",
                "上秤后自动读取实时体重，称完写入今天的体重记录",
            )
        ),
        Change(
            "0.6.5", "2026-12-29", listOf(
                "新增动态 TDEE：按最近 28 天的饮食和体重记录估算每天真实消耗",
                "「我的」和「目标设置」都能进动态 TDEE，看估算明细、一键采用建议摄入",
                "打开每周自动更新后，每周首次打开 App 会自动按最新记录校准每日热量预算",
            )
        ),
        Change(
            "0.6.4", "2026-12-23", listOf(
                "训练计划现在可以改名字、添加训练日和删除训练日了",
                "训练日的动作操作面板可以上下滑动了，动作多也不怕",
                "数据页「本周计划」按自然周统计，不再把上周的次数算进来",
                "系统字号调大时排版不再挤坏",
                "拍照和相册改用统一的照片组件",
            )
        ),
        Change(
            "0.6.3", "2026-12-16", listOf(
                "训练全部做完后，首页和训练页的按钮会显示「已完成」，不再显示「还剩 0 组」",
                "清空全部数据后会直接回到开始时的引导页，重新填资料就能接着用",
            )
        ),
        Change(
            "0.6.2", "2026-12-16", listOf(
                "记录一餐页的餐次改成早饭/午饭/加餐/晚饭四个按钮，直接点，不用再猜标题能点",
                "修好搜索食物结果那行小字被裁掉一半的问题，列表行不再写死高度",
                "首页今日训练跟上训练计划：今天该练什么、几个动作、多久、多少千卡、直接开始训练",
                "引导页四个活动水平按钮不再挤到换行被截",
            )
        ),
        Change(
            "0.6.1", "2026-12-16", listOf(
                "修好「记录一餐」点了没反应的问题：首页、饮食记录里点完都能正常进到记录页了",
                "顶部内容不再被状态栏挡住，四个 tab 和所有子页面都留出了状态栏高度",
                "返回上一页时页面数据会正常刷新",
            )
        ),
        Change(
            "0.6.0", "2026-12-15", listOf(
                "界面换成安卓原生，打开更快，数据还是存在手机本地",
                "数据、我的、目标、提醒、导出这些页面都接上了真数据",
                "训练和饮食模块正在接入，之后会自动出现在对应页面",
            )
        ),
        Change(
            "0.5.23", "2026-12-15", listOf(
                "更新功能重写了——下载会自动换通道、卡住不再干等，失败会给你浏览器下载的备用办法",
            )
        ),
        Change(
            "0.5.20", "2026-12-15", listOf(
                "关于页的「更新内容」现在写的是大白话，一次能看到最近 5 个版本都更新了啥；以后每次更新也会自动换上",
            )
        ),
        Change(
            "0.5.19", "2026-12-15", listOf(
                "往回滑页面更顺手：从记录、搜索这些页面往回退，直接回到上一页，不用一页页翻回去",
            )
        ),
        Change(
            "0.5.18", "2026-12-15", listOf(
                "发现新版本可以直接在 App 里下载安装，不用再传安装包",
                "装的时候按系统提示点一下「安装」就行，已记的数据不会丢",
            )
        ),
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentAboutBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()
        val ver = DmData.appVersion(ctx)

        binding.topbar.tvTitle.text = "关于食练"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        binding.tvHeroVer.text = "版本 $ver · 本地版"
        binding.tvVerVal.text = ver
        binding.tvLogVer.text = ver
        binding.tvLogSub.text = "最近 ${changes.size} 个版本更新了什么"
        binding.tvFoot.text = "食练 $ver · 本地版"

        buildChangelog()

        binding.rowChangelog.setOnClickListener {
            binding.scroll.post {
                binding.scroll.smoothScrollTo(0, binding.cardLog.top)
            }
        }

        binding.rowUpdate.setOnClickListener { checkUpdate() }

        // 协议与隐私
        DmUi.addRow(binding.rowsPrivacy, DmUi.RowSpec(title = "隐私条款", chevron = true)) {
            Nav.go(Nav.Entry("privacy") { PrivacyFragment() })
        }
        DmUi.addRow(binding.rowsPrivacy, DmUi.RowSpec(title = "用户协议", chevron = true)) {
            Nav.go(Nav.Entry("privacy") { PrivacyFragment() })
        }
        DmUi.addRow(binding.rowsPrivacy, DmUi.RowSpec(title = "个人信息收集清单", chevron = true)) {
            Nav.go(Nav.Entry("privacy") { PrivacyFragment() })
        }
        DmUi.addRow(binding.rowsPrivacy, DmUi.RowSpec(title = "删除全部数据", chevron = true)) {
            DmUi.confirm(
                requireContext(),
                "删除全部数据",
                "清空本机的饮食、体重、训练与目标数据？此操作不可撤销，建议先导出备份。",
                "删除",
            ) {
                DmData.clearAllRecords()
                DmUi.toast(requireContext(), "已清空所有记录")
                // 清空后进引导页（与首启一致；清空会删 sl.profile.v1 → needOnboard 为 true）
                Nav.switchTab(Nav.Entry("onboarding") { com.hojhz.shilian.ui.onboard.OnboardingFragment() })
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // ---------------- 应用内更新（SlUpdate：GitHub Release + 多镜像 + SHA-256） ----------------

    private fun checkUpdate() {
        val ctx = context?.applicationContext ?: return
        val b = _binding ?: return
        b.tvUpdateSub.text = "正在检查…"
        b.tvUpdateTag.text = "检查中"
        b.tvUpdateTag.setTextColor(DmUi.col(ctx, R.color.muted))
        SlUpdate.check(ctx, true) { info ->
            val bb = _binding ?: return@check
            val c = context ?: return@check
            when (info.status) {
                "update" -> {
                    bb.tvUpdateSub.text = "发现新版本 ${info.version}" +
                        if (info.sizeText.isNotBlank()) " · ${info.sizeText}" else ""
                    bb.tvUpdateTag.text = "有更新"
                    bb.tvUpdateTag.setTextColor(DmUi.col(c, R.color.accent))
                    promptInstall(info)
                }
                "latest" -> {
                    bb.tvUpdateSub.text = "已是最新版本"
                    bb.tvUpdateTag.text = "最新"
                    bb.tvUpdateTag.setTextColor(DmUi.col(c, R.color.success_ink))
                }
                else -> {
                    bb.tvUpdateSub.text = "检查失败，请稍后再试"
                    bb.tvUpdateTag.text = "失败"
                    bb.tvUpdateTag.setTextColor(DmUi.col(c, R.color.danger))
                }
            }
        }
    }

    private fun promptInstall(info: SlUpdate.Info) {
        val c = context ?: return
        val act = activity ?: return
        if (info.sha256.isBlank()) {
            DmUi.toast(c, "该版本没有提供校验值，请到发布页手动下载")
            return
        }
        if (!SlUpdate.canInstall(c)) {
            DmUi.confirm(
                c,
                "需要安装权限",
                "系统要求允许「食练」安装未知来源应用，才能装更新包。",
                "去设置",
            ) { SlUpdate.openInstallSettings(act) }
            return
        }
        val msg = if (info.notes.isNotBlank()) info.notes.take(300) else "下载完成后会拉起系统安装器。"
        DmUi.confirm(c, "更新到 ${info.version}", msg, "下载安装") { downloadAndInstall(info) }
    }

    private fun downloadAndInstall(info: SlUpdate.Info) {
        val act = activity ?: return
        val b = _binding ?: return
        val c = act
        b.tvUpdateSub.text = "下载中 0%"
        b.tvUpdateTag.text = "0%"
        SlUpdate.downloadAndInstall(
            act,
            info.url,
            info.sha256,
            info.version,
            filename = "shilian-${info.version}.apk",
            onProgress = { p ->
                val bb = _binding ?: return@downloadAndInstall
                if (p.phase == "switching") {
                    bb.tvUpdateSub.text = "换个通道重试…"
                } else {
                    bb.tvUpdateSub.text = "下载中 ${p.percent}%"
                    bb.tvUpdateTag.text = "${p.percent}%"
                }
            },
            onDone = { r ->
                val bb = _binding ?: return@downloadAndInstall
                when {
                    r.ok -> {
                        bb.tvUpdateSub.text = "已下载并校验，请在系统安装界面确认"
                        bb.tvUpdateTag.text = "安装中"
                        bb.tvUpdateTag.setTextColor(DmUi.col(c, R.color.success_ink))
                    }
                    r.status == "needs_install_permission" -> {
                        bb.tvUpdateSub.text = "需要安装权限"
                        bb.tvUpdateTag.text = "待授权"
                        DmUi.confirm(
                            c,
                            "需要安装权限",
                            "系统要求允许「食练」安装未知来源应用。",
                            "去设置",
                        ) { SlUpdate.openInstallSettings(c) }
                    }
                    r.status == "checksum_mismatch" -> {
                        bb.tvUpdateSub.text = "安装包校验失败，已丢弃，请重试"
                        bb.tvUpdateTag.text = "校验失败"
                        bb.tvUpdateTag.setTextColor(DmUi.col(c, R.color.danger))
                    }
                    else -> {
                        bb.tvUpdateSub.text = "下载失败，请稍后再试或到发布页手动下载"
                        bb.tvUpdateTag.text = "失败"
                        bb.tvUpdateTag.setTextColor(DmUi.col(c, R.color.danger))
                    }
                }
            },
        )
    }

    private fun buildChangelog() {
        val b = _binding ?: return
        val ctx = requireContext()
        val card = b.cardLog
        card.removeAllViews()

        changes.forEachIndexed { idx, c ->
            if (idx > 0) {
                val d = View(ctx)
                d.setBackgroundColor(DmUi.col(ctx, R.color.line))
                val dlp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    DmUi.dp(ctx, 1f).coerceAtLeast(1)
                )
                dlp.topMargin = DmUi.dp(ctx, 16f)
                dlp.bottomMargin = DmUi.dp(ctx, 14f)
                card.addView(d, dlp)
            }

            val head = LinearLayout(ctx)
            head.orientation = LinearLayout.HORIZONTAL
            head.gravity = Gravity.CENTER_VERTICAL
            head.addView(DmUi.tv(ctx, c.v, 15f, DmUi.col(ctx, R.color.text), bold = true))
            val date = DmUi.tv(ctx, c.d, 12f, DmUi.col(ctx, R.color.muted))
            val dlp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            dlp.marginStart = DmUi.dp(ctx, 8f)
            head.addView(date, dlp)
            card.addView(head)

            c.items.forEach { text ->
                val tv = DmUi.tv(ctx, "· $text", 13f, DmUi.col(ctx, R.color.text))
                tv.setLineSpacing(0f, 1.5f)
                val lp = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                lp.topMargin = DmUi.dp(ctx, 8f)
                card.addView(tv, lp)
            }
        }

        val meals = DmData.allMeals().size
        val ws = DmData.weights().size
        val note = DmUi.tv(
            ctx,
            "当前本机：$meals 天饮食记录 · $ws 条体重记录。数据都存在手机本地，恢复备份会自动兼容旧格式。",
            11f, DmUi.col(ctx, R.color.muted)
        )
        note.setLineSpacing(0f, 1.6f)
        val nlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
        nlp.topMargin = DmUi.dp(ctx, 14f)
        card.addView(note, nlp)
    }
}
