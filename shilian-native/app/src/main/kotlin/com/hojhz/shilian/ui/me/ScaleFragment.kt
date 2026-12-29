package com.hojhz.shilian.ui.me

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.hojhz.shilian.R
import com.hojhz.shilian.core.Nav
import com.hojhz.shilian.core.SlScale
import com.hojhz.shilian.core.SlScaleManager
import com.hojhz.shilian.databinding.FragmentScaleBinding
import com.hojhz.shilian.ui.data.DmUi
import java.util.Locale

/** 我的 → 蓝牙体重秤：搜索 AFU-BH-TZ-B1 → 点设备连接 → 上秤 → 自动写体重记录。 */
class ScaleFragment : Fragment() {

    private var _binding: FragmentScaleBinding? = null
    private val binding get() = _binding!!

    private data class Found(val name: String, val address: String, val rssi: Int)

    private val found = LinkedHashMap<String, Found>()
    private var scanning = false
    private var connecting = false
    private var connected = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        _binding = FragmentScaleBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.topbar.tvTitle.text = "蓝牙体重秤"
        binding.topbar.btnBack.visibility = View.VISIBLE
        binding.topbar.btnBack.setOnClickListener { Nav.back() }
        binding.btnSearch.setOnClickListener { onSearchClicked() }
        showIdleState()
    }

    override fun onDestroyView() {
        SlScaleManager.close()
        scanning = false
        connecting = false
        connected = false
        super.onDestroyView()
        _binding = null
    }

    // ===================== 权限 / 蓝牙状态 =====================

    private fun requiredPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }

    private fun missingPermissions(ctx: Context): List<String> =
        requiredPermissions().filter {
            ContextCompat.checkSelfPermission(ctx, it) != PackageManager.PERMISSION_GRANTED
        }

    private fun hasPermissions(ctx: Context): Boolean = missingPermissions(ctx).isEmpty()

    private fun bluetoothOn(ctx: Context): Boolean {
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager ?: return false
        return try {
            bm.adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun showIdleState() {
        val ctx = requireContext()
        when {
            !hasPermissions(ctx) -> setState(
                "未授权",
                "需要蓝牙权限才能搜索体重秤。点「搜索体重秤」申请授权。",
                R.color.warning,
            )
            !bluetoothOn(ctx) -> setState("蓝牙未开", "请先打开手机蓝牙，再点「搜索体重秤」。", R.color.warning)
            else -> setState("未连接", "点「搜索体重秤」查找附近的体重秤。", R.color.line_strong)
        }
    }

    private fun promptBluetooth() {
        setState("蓝牙未开", "请先打开手机蓝牙，再点「搜索体重秤」。", R.color.warning)
        try {
            startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } catch (_: Exception) {
            DmUi.toast(requireContext(), "请到系统设置里打开蓝牙")
        }
    }

    private fun onSearchClicked() {
        if (scanning || connecting || connected) return
        val ctx = requireContext()
        if (!hasPermissions(ctx)) {
            ActivityCompat.requestPermissions(
                requireActivity(),
                missingPermissions(ctx).toTypedArray(),
                REQ_PERMISSIONS,
            )
            return
        }
        if (!bluetoothOn(ctx)) {
            promptBluetooth()
            return
        }
        beginScan()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode != REQ_PERMISSIONS || _binding == null) return
        if (hasPermissions(requireContext())) {
            if (bluetoothOn(requireContext())) beginScan() else promptBluetooth()
        } else {
            setState("未授权", "没有蓝牙权限，无法搜索体重秤。可到系统设置里给食练开启。", R.color.warning)
        }
    }

    // ===================== 扫描 =====================

    private fun beginScan() {
        val b = _binding ?: return
        found.clear()
        b.devicesList.removeAllViews()
        b.cardDevices.visibility = View.GONE
        scanning = true
        b.btnSearch.isEnabled = false
        b.btnSearch.alpha = 0.5f
        setState("正在搜索…", "请让体重秤靠近手机，踩一下秤面唤醒它（约 12 秒）", R.color.warning)
        SlScaleManager.startScan(
            requireContext(),
            onDevice = { name, address, rssi -> onDeviceFound(name, address, rssi) },
            onDone = { onScanDone() },
            onError = { msg -> onScanError(msg) },
        )
    }

    private fun onDeviceFound(name: String, address: String, rssi: Int) {
        if (_binding == null) return
        found[address] = Found(name, address, rssi)
        renderDevices()
        binding.cardDevices.visibility = View.VISIBLE
        setState("找到设备", "共 ${found.size} 台，点下面列出的设备连接。", R.color.success)
    }

    private fun onScanDone() {
        val b = _binding ?: return
        scanning = false
        b.btnSearch.isEnabled = true
        b.btnSearch.alpha = 1f
        if (connecting || connected) return
        if (found.isEmpty()) {
            setState("没有找到体重秤", "确认秤在附近并已唤醒，再点一次「搜索体重秤」。", R.color.warning)
        } else {
            setState("找到设备", "共 ${found.size} 台，点下面列出的设备连接。", R.color.success)
        }
    }

    private fun onScanError(msg: String) {
        if (_binding == null) return
        scanning = false
        binding.btnSearch.isEnabled = true
        binding.btnSearch.alpha = 1f
        setState("搜索失败", msg, R.color.danger)
    }

    private fun renderDevices() {
        val b = _binding ?: return
        val ctx = requireContext()
        b.devicesList.removeAllViews()
        found.values.forEach { d ->
            val row = LinearLayout(ctx).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(DmUi.dp(ctx, 4f), DmUi.dp(ctx, 10f), DmUi.dp(ctx, 4f), DmUi.dp(ctx, 10f))
                background = ContextCompat.getDrawable(ctx, R.drawable.bg_ripple)
                isClickable = true
                isFocusable = true
            }
            val col = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
            col.addView(DmUi.tv(ctx, d.name, 15f, DmUi.col(ctx, R.color.text), bold = true))
            col.addView(DmUi.tv(ctx, "${d.address} · RSSI ${d.rssi} dBm", 12f, DmUi.col(ctx, R.color.muted)))
            row.addView(col, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            row.addView(DmUi.tv(ctx, "连接", 14f, DmUi.col(ctx, R.color.accent), bold = true))
            row.setOnClickListener { connectTo(d) }
            b.devicesList.addView(row)
        }
    }

    // ===================== 连接 / 称重 =====================

    private fun connectTo(d: Found) {
        if (connecting || connected) return
        connecting = true
        SlScaleManager.stopScan()
        binding.btnSearch.isEnabled = true
        binding.btnSearch.alpha = 1f
        setState("连接中…", "正在连接 ${d.name}（${d.address}）", R.color.warning)
        SlScale.rememberDevice(d.name, d.address)
        SlScaleManager.connect(
            d.address,
            onState = { st -> onManagerState(st) },
            onLiveWeight = { kg -> onLiveWeight(kg) },
            onFinal = { kg -> onFinalWeight(kg) },
            onError = { msg -> onConnectError(msg) },
        )
    }

    private fun onManagerState(st: SlScaleManager.State) {
        if (_binding == null) return
        when (st) {
            SlScaleManager.State.CONNECTING -> setState("连接中…", "正在连接体重秤…", R.color.warning)
            SlScaleManager.State.CONNECTED -> {
                connecting = false
                connected = true
                setState("已连接，请上秤", "请赤脚站上秤面，等读数稳定。", R.color.success)
            }
            SlScaleManager.State.MEASURING -> setState("正在称重…", "请保持站立，不要下秤。", R.color.warning)
            SlScaleManager.State.SAVING -> setState("测量完成，正在保存…", "正在确认本次称重。", R.color.warning)
            SlScaleManager.State.DONE -> Unit
        }
    }

    private fun onLiveWeight(kg: Double) {
        if (_binding == null) return
        binding.tvLive.text = "实时体重 ${fmt2(kg)} kg"
    }

    private fun onFinalWeight(kg: Double) {
        if (_binding == null) return
        connecting = false
        connected = false
        binding.tvSaved.text = "已保存 ${fmt2(kg)} kg"
        setState("已保存 ${fmt2(kg)} kg", "已写入今天的体重记录（同一天再称会覆盖）。", R.color.success)
        DmUi.toast(requireContext(), "已保存 ${fmt2(kg)} kg")
    }

    private fun onConnectError(msg: String) {
        if (_binding == null) return
        connecting = false
        connected = false
        setState("连接失败", msg, R.color.danger)
        DmUi.toast(requireContext(), msg)
    }

    private fun setState(title: String, sub: String, dotColorRes: Int) {
        val b = _binding ?: return
        b.tvState.text = title
        b.tvStateSub.text = sub
        b.viewDot.backgroundTintList = ColorStateList.valueOf(DmUi.col(requireContext(), dotColorRes))
    }

    private fun fmt2(v: Double): String = String.format(Locale.US, "%.2f", v)

    companion object {
        private const val REQ_PERMISSIONS = 5301
    }
}
