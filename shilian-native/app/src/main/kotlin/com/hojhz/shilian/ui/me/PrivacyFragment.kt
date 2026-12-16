package com.hojhz.shilian.ui.me

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.databinding.FragmentPrivacyBinding
import com.hojhz.shilian.ui.data.DmUi

/** 隐私条款（纯静态长文）。 */
class PrivacyFragment : Fragment() {

    private var _binding: FragmentPrivacyBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentPrivacyBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "隐私条款"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }

        val ctx = requireContext()
        val box = binding.content
        box.removeAllViews()

        fun addText(text: String, size: Float, color: Int, bold: Boolean = false, topDp: Float = 10f, spacing: Float = 1.7f): TextView {
            val t = DmUi.tv(ctx, text, size, color, bold)
            t.setLineSpacing(0f, spacing)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = DmUi.dp(ctx, topDp)
            box.addView(t, lp)
            return t
        }

        fun addHeading(title: String, num: String) {
            val row = LinearLayout(ctx)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.addView(DmUi.tv(ctx, title, 17f, DmUi.col(ctx, R.color.text), bold = true))
            val n = DmUi.tv(ctx, num, 11f, DmUi.col(ctx, R.color.muted))
            val nlp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            nlp.marginStart = DmUi.dp(ctx, 8f)
            row.addView(n, nlp)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = DmUi.dp(ctx, 26f)
            box.addView(row, lp)
        }

        fun addP(text: String, note: Boolean = false) {
            addText(
                text,
                if (note) 11f else 13f,
                if (note) DmUi.col(ctx, R.color.muted) else DmUi.col(ctx, R.color.text),
                topDp = 10f,
                spacing = if (note) 1.7f else 1.8f,
            )
        }

        fun addList(items: List<String>) {
            items.forEach { text ->
                addText("· $text", 13f, DmUi.col(ctx, R.color.text), topDp = 8f, spacing = 1.6f)
            }
        }

        fun addKV(key: String, title: String, body: String) {
            val card = LinearLayout(ctx)
            card.orientation = LinearLayout.HORIZONTAL
            card.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_dm_tip)
            card.setPadding(DmUi.dp(ctx, 12f), DmUi.dp(ctx, 12f), DmUi.dp(ctx, 12f), DmUi.dp(ctx, 12f))

            val k = DmUi.tv(ctx, key, 13f, DmUi.col(ctx, R.color.text))
            card.addView(k, LinearLayout.LayoutParams(DmUi.dp(ctx, 84f), ViewGroup.LayoutParams.WRAP_CONTENT))

            val right = LinearLayout(ctx)
            right.orientation = LinearLayout.VERTICAL
            right.addView(DmUi.tv(ctx, title, 13f, DmUi.col(ctx, R.color.text), bold = true))
            val b = DmUi.tv(ctx, body, 11f, DmUi.col(ctx, R.color.muted))
            b.setLineSpacing(0f, 1.6f)
            val blp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            blp.topMargin = DmUi.dp(ctx, 3f)
            right.addView(b, blp)
            card.addView(right, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = DmUi.dp(ctx, 10f)
            box.addView(card, lp)
        }

        fun addWarn(text: String) {
            val t = DmUi.tv(ctx, text, 11f, DmUi.col(ctx, R.color.danger_ink))
            t.setLineSpacing(0f, 1.7f)
            t.background = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.bg_dm_warn)
            t.setPadding(DmUi.dp(ctx, 14f), DmUi.dp(ctx, 12f), DmUi.dp(ctx, 14f), DmUi.dp(ctx, 12f))
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
            lp.topMargin = DmUi.dp(ctx, 12f)
            box.addView(t, lp)
        }

        // 头部
        addText("食练隐私政策", 20f, DmUi.col(ctx, R.color.text), bold = true, topDp = 2f)
        addText(
            "生效日期 2025 年 12 月 11 日 · 版本 0.6.0\n适用于「食练」安卓应用",
            11f, DmUi.col(ctx, R.color.muted), topDp = 8f, spacing = 1.7f
        )

        // 01
        addHeading("一、我们收哪些信息", "01")
        addP("只收能让你用上功能的那部分。本机版不需要登录，不填也能用——数据只存在你手机本地。")
        addKV("账号身份", "本机版不采集账号信息", "本机版不需要登录，也不采集账号信息。如后续开启账号同步，只在你主动登录后获取必要信息，用于换手机时同步记录。")
        addKV("身体数据", "身高体重年龄性别", "用于算每日热量和宏量目标。这些是你自己填的，随时能改。")
        addKV("记录数据", "三餐、训练、称重", "你记的每一条，含时间、食物、份量、组数。")
        addKV("设备信息", "机型与系统版本", "只用于排查兼容问题。不采集通讯录、位置、相册、剪贴板。")
        addP("我们不做的事：不读你的聊天记录，不拿手机号，不调摄像头和麦克风，不后台定位。", note = true)

        // 02
        addHeading("二、拿这些信息做什么", "02")
        addList(
            listOf(
                "算每日热量预算和蛋白、碳水、脂肪目标",
                "生成饮食记录、训练记录和趋势图",
                "按你设的时间推提醒和周报",
                "排查闪退和显示异常",
            )
        )
        addP("不会用于广告投放、用户画像、训练模型，也不会卖给第三方。这一条写在协议里，改要重新征得你同意。", note = true)

        // 03
        addHeading("三、存在哪、存多久", "03")
        addP("本机版：全部记录只存在你手机的私有目录里，不上传服务器；卸载应用或清空数据就没了，我们也拿不到。")
        addP("如后续开启账号同步：账号存续期间保留；账号注销后 15 天内清除服务器上的记录，备份系统里的副本最长 30 天内清除。法律法规要求留存的除外。", note = true)

        // 04
        addHeading("四、会不会给别人", "04")
        addP("不卖、不换、不对外提供。只有两种情况会用到第三方：")
        addList(
            listOf(
                "食物营养数据全部来自内置离线库，搜索不上传任何内容（本机版没有在线搜索）",
                "系统健康数据（Health Connect）只在本机读取步数和活动消耗，不上传服务器",
            )
        )
        addP("除司法机关依法调取外，不会向任何个人或机构披露你的记录。", note = true)

        // 05
        addHeading("五、你有哪些权利", "05")
        addList(
            listOf(
                "看：在「我的」里能看到全部已填信息和记录",
                "改：体重、目标、偏好都能随时改，改完立刻生效",
                "导：支持导出 CSV 与 JSON 备份",
                "删：单条记录在对应页面删除；全部数据在「我的」里一键清空",
                "撤回：关掉提醒授权、关闭健康数据读取，随时可以",
            )
        )

        // 06
        addHeading("六、用户协议与免责", "06")
        addP("食练是记录工具，不是医疗器械，也不提供诊断、治疗、处方或营养处方。所有热量、宏量、体重预测都是按公开公式估算的参考值。")
        addList(
            listOf(
                "食物热量来自公开食物成分表，实际值随做法、份量浮动，±10% 内属正常",
                "训练计划是通用模板，不针对伤病、孕期、慢病人群，有状况请先问医生",
                "按建议执行出现的身体不适，责任在个人，食练不承担医疗责任",
                "不建议每周减重超过 1 kg；低于基础代谢的极端节食不在我们的建议范围内",
            )
        )
        addP("未成年人使用需监护人同意。孕期、哺乳期、有进食障碍史的人群，请遵医嘱，不要以本工具的目标值为准。", note = true)

        // 07
        addHeading("七、注销与删除数据", "07")
        addP("「我的」→「清空所有记录」，确认后立即清空本机的全部记录。")
        addList(
            listOf(
                "全部记录立即移除，无法恢复",
                "已经导出或分享出去的 CSV、备份文件不在此列，需要你自己删除",
                "清空后应用回到初始状态",
            )
        )
        addWarn("清空不可撤销。想留个底，先导一份 CSV 或备份再清空。")

        // 页脚
        val divider = View(ctx)
        divider.setBackgroundColor(DmUi.col(ctx, R.color.line))
        val dlp = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            DmUi.dp(ctx, 1f).coerceAtLeast(1)
        )
        dlp.topMargin = DmUi.dp(ctx, 30f)
        dlp.bottomMargin = DmUi.dp(ctx, 16f)
        box.addView(divider, dlp)

        addText(
            "有疑问：nutrition@example.com\n运营方：食练团队",
            11f, DmUi.col(ctx, R.color.muted), topDp = 0f, spacing = 1.8f
        )
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
