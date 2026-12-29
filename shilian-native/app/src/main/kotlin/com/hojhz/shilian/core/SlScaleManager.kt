package com.hojhz.shilian.core

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothStatusCodes
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import android.os.SystemClock
import com.hojhz.shilian.data.SlData
import java.util.UUID
import kotlin.math.abs

/**
 * 薄荷健康 B1 智能体脂秤（AFU-BH-TZ-B1）的 BLE 管理 + 称重状态机。
 *
 * 全部回调都在主线程（Handler(mainLooper)）上发出，UI 可以直接改 View。
 * 流程（简化自 OHealthDeviceBridge 的 AfuMeasurementFlow）：
 *   connect → discoverServices → 找到 af000002 写特征 → 给所有 notify/indicate 写 CCCD
 *   → time-sync + sync1 + sync2 → history-dump(0x8E) → 等 0x51 实时体重流
 *   → 第一次 0x51 时发 profile INITIAL(0x3F) → locked 后 ACK(0x51)
 *   → 从最后一帧起静默 ≥2s → time-sync + sync1 + sync2 + profile 4B + 5B + chunk request 0x14
 *   → 15s 内收到 fresh 的 0x54 → 成功回调 weightKg；超时则用最后 live 重量兜底。
 */
object SlScaleManager {

    val SERVICE_UUID: UUID = UUID.fromString("0000fc50-0000-1000-8000-00805f9b34fb")
    val WRITE_CHARACTERISTIC_UUID: UUID = UUID.fromString("af000002-9f2d-4c8a-8d6f-6a7b45f90000")
    private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    /** 连接/称重阶段提示，供页面映射成中文状态。 */
    enum class State { CONNECTING, CONNECTED, MEASURING, SAVING, DONE }

    private const val SCAN_TIMEOUT_MS = 12_000L

    private val main = Handler(Looper.getMainLooper())
    private var appContext: Context? = null

    private var scanning = false
    private var scanCallback: ScanCallback? = null
    private var scanScanner: BluetoothLeScanner? = null
    private var scanDone: (() -> Unit)? = null
    private var scanError: ((String) -> Unit)? = null
    private var scanTimeout: Runnable? = null

    private var session: Session? = null

    fun isScanning(): Boolean = scanning

    /**
     * 扫体重秤：ScanFilter 只放 service uuid 0xFC50，回调里再按名称含 AFU 过滤（双重过滤）。
     * 12 秒后自动 stopScan 并调 onDone。
     */
    @SuppressLint("MissingPermission")
    fun startScan(
        context: Context,
        onDevice: (name: String, address: String, rssi: Int) -> Unit,
        onDone: () -> Unit,
        onError: (String) -> Unit = {},
    ) {
        appContext = context.applicationContext
        stopScanInternal(false)

        val ctx = context.applicationContext
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter
        if (adapter == null) {
            onError("本机不支持蓝牙")
            return
        }
        val enabled = try {
            adapter.isEnabled
        } catch (e: SecurityException) {
            onError("缺少蓝牙权限")
            return
        }
        if (!enabled) {
            onError("蓝牙未开，请先打开手机蓝牙")
            return
        }
        val scanner: BluetoothLeScanner? = try {
            adapter.bluetoothLeScanner
        } catch (e: SecurityException) {
            onError("缺少蓝牙权限")
            return
        }
        if (scanner == null) {
            onError("无法获取蓝牙扫描器")
            return
        }

        val cb = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                deliver(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                for (r in results) deliver(r)
            }

            override fun onScanFailed(errorCode: Int) {
                main.post {
                    if (scanCallback !== this) return@post
                    val err = scanError
                    val done = scanDone
                    stopScanInternal(false)
                    err?.invoke("扫描失败（错误码 $errorCode）")
                    done?.invoke()
                }
            }

            private fun deliver(result: ScanResult) {
                val name = try {
                    result.scanRecord?.deviceName ?: result.device.name
                } catch (e: SecurityException) {
                    result.scanRecord?.deviceName
                } ?: ""
                if (!name.contains("AFU", ignoreCase = true)) return
                val address = result.device.address ?: return
                val rssi = result.rssi
                main.post {
                    if (scanning && scanCallback === this) onDevice(name, address, rssi)
                }
            }
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        scanCallback = cb
        scanScanner = scanner
        scanDone = onDone
        scanError = onError
        scanning = true
        try {
            scanner.startScan(listOf(filter), settings, cb)
        } catch (e: SecurityException) {
            stopScanInternal(false)
            onError("缺少蓝牙权限")
            return
        } catch (e: Exception) {
            stopScanInternal(false)
            onError("无法开始扫描：${e.message ?: "未知错误"}")
            return
        }
        val timeout = Runnable { if (scanning) stopScanInternal(true) }
        scanTimeout = timeout
        main.postDelayed(timeout, SCAN_TIMEOUT_MS)
    }

    /** 停止扫描（会触发 onDone）。 */
    fun stopScan() {
        stopScanInternal(scanning)
    }

    private fun stopScanInternal(notify: Boolean) {
        val cb = scanCallback
        scanCallback = null
        if (cb != null) {
            try {
                scanScanner?.stopScan(cb)
            } catch (_: Exception) {
            }
        }
        scanScanner = null
        scanning = false
        scanTimeout?.let { main.removeCallbacks(it) }
        scanTimeout = null
        val done = scanDone
        scanDone = null
        scanError = null
        if (notify) done?.invoke()
    }

    /**
     * 连接一个已扫到的地址。onState/onLiveWeight/onFinal(kg)/onError 都回主线程。
     */
    fun connect(
        address: String,
        onState: (State) -> Unit,
        onLiveWeight: (Double) -> Unit,
        onFinal: (Double) -> Unit,
        onError: (String) -> Unit,
    ) {
        disconnect()
        val ctx = appContext ?: return onError("请先搜索体重秤")
        val bm = ctx.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter = bm?.adapter
        if (adapter == null) return onError("本机不支持蓝牙")
        if (!adapter.isEnabled) return onError("蓝牙未开，请先打开手机蓝牙")
        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(address)
        } catch (e: Exception) {
            return onError("设备地址无效")
        }

        val p = SlData.profile()
        val g = SlData.goal()
        val age = if (p.age in 1..120) p.age else 30
        val male = p.sex != "f"
        val targetKg = when {
            p.goalW > 0 -> p.goalW
            g.weight > 0 -> g.weight
            p.w > 0 -> p.w
            else -> 60.0
        }

        val s = Session(ctx, device, onState, onLiveWeight, onFinal, onError, age, male, targetKg)
        session = s
        s.connect()
    }

    /** 断开当前 GATT（静默，不再回调）。 */
    fun disconnect() {
        stopScanInternal(false)
        val s = session
        session = null
        s?.shutdown()
    }

    /** 页面销毁时调用：停扫描 + 断连接 + 关 GATT。 */
    fun close() {
        stopScanInternal(false)
        disconnect()
    }

    // ===================== 单次连接会话 =====================

    private class Session(
        private val context: Context,
        private val device: BluetoothDevice,
        private val onState: (State) -> Unit,
        private val onLiveWeight: (Double) -> Unit,
        private val onFinal: (Double) -> Unit,
        private val onError: (String) -> Unit,
        private val age: Int,
        private val male: Boolean,
        private val targetKg: Double,
    ) {
        private val handler = Handler(Looper.getMainLooper())
        private val scheduled = HashSet<Runnable>()
        private var finished = false
        private var connected = false
        private var step = Step.DISCONNECTED
        private var gatt: BluetoothGatt? = null
        private var writeCharacteristic: BluetoothGattCharacteristic? = null
        private val queue = ScaleGattQueue({ gatt }, ::schedule, ::fail)
        private val flow = ScaleFlow(age, male, targetKg, ::write, ::liveOut, ::deliverFinal, ::onFlowFinished, ::onCommitStart)
        private var liveSeen = false
        private var finalDelivered = false

        @SuppressLint("MissingPermission")
        fun connect() {
            dispatch {
                if (step != Step.DISCONNECTED) return@dispatch
                step = Step.CONNECTING
                onState(State.CONNECTING)
                try {
                    gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
                        ?: throw IllegalStateException("connectGatt returned null")
                    schedule(10_000L) { if (step == Step.CONNECTING) fail("连接超时，请重试") }
                    schedule(120_000L) { fail("称重超时，请重试") }
                } catch (e: Exception) {
                    fail("连接失败：${e.message ?: "未知错误"}")
                }
            }
        }

        fun shutdown() {
            if (Looper.myLooper() == handler.looper) shutdownInternal()
            else handler.post { shutdownInternal() }
        }

        private fun shutdownInternal() {
            if (finished) return
            finished = true
            step = Step.FINISHED
            flow.cancel()
            scheduled.forEach { handler.removeCallbacks(it) }
            scheduled.clear()
            queue.close()
            val g = gatt
            gatt = null
            try {
                g?.disconnect()
            } catch (_: Exception) {
            }
            try {
                g?.close()
            } catch (_: Exception) {
            }
            connected = false
        }

        private fun fail(message: String) {
            if (finished) return
            val cb = onError
            shutdownInternal()
            cb(message)
        }

        private fun dispatch(block: () -> Unit) {
            val action = {
                if (!finished) {
                    try {
                        block()
                    } catch (e: Exception) {
                        fail(e.message ?: "未知错误")
                    }
                }
            }
            if (Looper.myLooper() == handler.looper) action() else handler.post(action)
        }

        private fun schedule(delay: Long, block: () -> Unit): () -> Unit {
            lateinit var task: Runnable
            task = Runnable {
                scheduled.remove(task)
                if (!finished) {
                    try {
                        block()
                    } catch (e: Exception) {
                        fail(e.message ?: "未知错误")
                    }
                }
            }
            scheduled.add(task)
            handler.postDelayed(task, delay)
            return {
                handler.removeCallbacks(task)
                scheduled.remove(task)
            }
        }

        private val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = dispatch {
                if (status != BluetoothGatt.GATT_SUCCESS || newState != BluetoothProfile.STATE_CONNECTED) {
                    if (status == BluetoothGatt.GATT_SUCCESS && newState == BluetoothProfile.STATE_DISCONNECTED) {
                        fail("连接已断开")
                    } else {
                        fail("连接失败（status=$status）")
                    }
                } else {
                    step = Step.DISCOVERING
                    if (!g.discoverServices()) fail("无法开始发现服务")
                    else schedule(8_000L) { if (step == Step.DISCOVERING) fail("服务发现超时") }
                }
            }

            override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = dispatch {
                if (status != BluetoothGatt.GATT_SUCCESS) fail("服务发现失败（$status）")
                else configureGatt(g)
            }

            override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) = dispatch {
                queue.onDescriptorWrite(d, status)
            }

            override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) = dispatch {
                queue.onCharacteristicWrite(c, status)
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
                @Suppress("DEPRECATION")
                val value = c.value?.copyOf() ?: return
                dispatch { handleNotification(value) }
            }

            @Suppress("OVERRIDE_DEPRECATION")
            override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
                val copy = value.copyOf()
                dispatch { handleNotification(copy) }
            }
        }

        @SuppressLint("MissingPermission")
        private fun configureGatt(g: BluetoothGatt) {
            val all = g.services?.flatMap { it.characteristics ?: emptyList() } ?: emptyList()
            writeCharacteristic = all.firstOrNull { it.uuid == WRITE_CHARACTERISTIC_UUID }
                ?: throw IllegalStateException("找不到 AFU 写特征")
            val w = writeCharacteristic!!
            check(w.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0) {
                "AFU 写特征不可写"
            }
            val subscribable = all.filter {
                it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0
            }
            check(subscribable.isNotEmpty()) { "AFU 没有可订阅的 notify/indicate 特征" }

            step = Step.SUBSCRIBING
            var pending = subscribable.size
            val entries = subscribable.map { c ->
                check(g.setCharacteristicNotification(c, true)) { "setCharacteristicNotification 失败" }
                val d = c.getDescriptor(CCCD_UUID) ?: error("AFU 通知描述符 CCCD 缺失")
                val value = if (c.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE != 0) {
                    BluetoothGattDescriptor.ENABLE_INDICATION_VALUE
                } else {
                    BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                }
                d to value
            }
            entries.forEach { (d, v) ->
                queue.enqueueDescriptor(d, v, "subscribe ${d.characteristic?.uuid}") {
                    pending--
                    if (pending == 0) handshake()
                }
            }
        }

        private fun handshake() {
            step = Step.HANDSHAKE
            schedule(20_000L) { if (step == Step.HANDSHAKE) fail("握手超时，请重试") }
            write(SlScaleProtocol.buildTimeSync(epoch()), "time-sync")
            write(SlScaleProtocol.buildSyncFirst(), "sync-first")
            write(SlScaleProtocol.buildSyncSecond(), "sync-second") {
                step = Step.IDLE_HISTORY
                connected = true
                onState(State.CONNECTED)
                flow.ready(elapsed(), epoch())
                poll()
            }
        }

        private fun poll() {
            schedule(250L) {
                flow.poll(elapsed(), epoch())
                if (!finished && step != Step.FINISHED && step != Step.DISCONNECTED) poll()
            }
        }

        private fun handleNotification(value: ByteArray) {
            val frame = SlScaleProtocol.parse(value) ?: return
            flow.receive(frame, elapsed(), epoch())
        }

        private fun write(frame: ByteArray, description: String, done: () -> Unit = {}) {
            if (finished) return
            val c = writeCharacteristic ?: throw IllegalStateException("AFU 写特征不可用")
            queue.enqueueWrite(c, frame, description, done)
        }

        private fun liveOut(kg: Double) {
            if (!liveSeen) {
                liveSeen = true
                onState(State.MEASURING)
            }
            onLiveWeight(kg)
        }

        private fun onCommitStart() {
            onState(State.SAVING)
        }

        private fun deliverFinal(kg: Double) {
            if (finalDelivered) return
            finalDelivered = true
            val saved = SlScale.recordWeight(kg)
            if (saved == null) {
                fail("体重超出可记录范围（20–300 kg）")
                return
            }
            onState(State.DONE)
            onFinal(saved)
        }

        private fun onFlowFinished() {
            shutdownInternal()
        }

        private fun epoch(): Long = System.currentTimeMillis() / 1000L
        private fun elapsed(): Long = SystemClock.elapsedRealtime()
    }

    // ===================== 协议状态机（AfuMeasurementFlow 简化） =====================

    private class ScaleFlow(
        private val age: Int,
        private val male: Boolean,
        private val targetKg: Double,
        private val send: (ByteArray, String) -> Unit,
        private val onLive: (Double) -> Unit,
        private val onFinal: (Double) -> Unit,
        private val onFinished: () -> Unit,
        private val onCommitStart: () -> Unit,
    ) {
        var step = Step.HANDSHAKE
        private var pendingStored: SlScaleProtocol.StoredRecord? = null
        private var pendingLive: SlScaleProtocol.LiveWeight? = null
        private var weighStarted = 0L
        private var lastFrameAt = 0L
        private var lastWeight = 0
        private var locked = false
        private var retryHistory = false
        private var commitAt = 0L
        private var drainAt = 0L
        private var freshRecord: Pair<Long, Int>? = null
        private val imported = LinkedHashSet<Pair<Long, Int>>()
        private var delivered = false

        fun ready(now: Long, epoch: Long) {
            if (step != Step.HANDSHAKE) return
            step = Step.IDLE_HISTORY
            lastFrameAt = now
            send(historyDump(epoch), "history-dump")
            pendingStored?.let { pendingStored = null; stored(it, now, epoch) }
            pendingLive?.let { pendingLive = null; live(it, now, epoch) }
        }

        fun receive(frame: SlScaleProtocol.Frame, now: Long, epoch: Long) {
            if (step == Step.FINISHED) return
            lastFrameAt = now
            when (frame) {
                is SlScaleProtocol.LiveWeight -> {
                    if (step == Step.HANDSHAKE) {
                        if (pendingLive?.locked != true) pendingLive = frame
                    } else {
                        live(frame, now, epoch)
                    }
                }
                is SlScaleProtocol.StoredRecord -> {
                    if (step == Step.HANDSHAKE) pendingStored = frame else stored(frame, now, epoch)
                }
                is SlScaleProtocol.Impedance -> {
                    send(SlScaleProtocol.buildAck(SlScaleProtocol.WIRE_IMPEDANCE), "ack-impedance")
                    if (step == Step.COMMIT) {
                        send(profile(SlScaleProtocol.ProfileVariant.FINAL, epoch), "profile-final")
                        sync(epoch)
                    }
                }
                is SlScaleProtocol.ReportChunk -> send(SlScaleProtocol.buildAck(0x14), "ack-report")
                else -> Unit
            }
        }

        fun poll(now: Long, epoch: Long) {
            when (step) {
                Step.WAIT_IDLE -> if (now - lastFrameAt >= IDLE_MS) {
                    step = Step.COMMIT
                    commitAt = now
                    onCommitStart()
                    sync(epoch)
                    send(profile(SlScaleProtocol.ProfileVariant.GET_WEIGH_AGAIN_1, epoch), "profile-4b")
                    send(profile(SlScaleProtocol.ProfileVariant.GET_WEIGH_AGAIN_2, epoch), "profile-5b")
                    send(SlScaleProtocol.buildChunkRequest(), "chunk-request")
                }
                Step.COMMIT -> if (now - commitAt >= COMMIT_MS) {
                    step = Step.FINISHED
                    deliver(lastWeight / 1000.0)
                    onFinished()
                }
                Step.DRAIN_HISTORY -> if (now - lastFrameAt >= IDLE_MS || now - drainAt >= COMMIT_MS) {
                    step = Step.FINISHED
                    onFinished()
                }
                else -> Unit
            }
        }

        fun cancel() {
            step = Step.FINISHED
            pendingLive = null
            pendingStored = null
        }

        private fun live(frame: SlScaleProtocol.LiveWeight, now: Long, epoch: Long) {
            if (step == Step.DRAIN_HISTORY || step == Step.FINISHED) return
            if (weighStarted == 0L) {
                weighStarted = epoch
                step = Step.LIVE
                send(profile(SlScaleProtocol.ProfileVariant.INITIAL, epoch), "profile-initial")
            }
            if (frame.weightGrams <= 0) return
            lastWeight = frame.weightGrams
            onLive(lastWeight / 1000.0)
            if (frame.locked && !locked) {
                locked = true
                step = Step.WAIT_IDLE
                send(SlScaleProtocol.buildAck(SlScaleProtocol.WIRE_LIVE_WEIGHT), "ack-live-lock")
            }
        }

        private fun stored(frame: SlScaleProtocol.StoredRecord, now: Long, epoch: Long) {
            send(SlScaleProtocol.buildAck(SlScaleProtocol.WIRE_STORED, frame.sequence), "ack-stored")
            if (step == Step.IDLE_HISTORY && !retryHistory) {
                retryHistory = true
                send(historyDump(epoch), "history-dump-retry")
            }
            if (frame.weightGrams <= 0) return
            val key = frame.timestampEpochSeconds to frame.weightGrams
            if (step == Step.COMMIT && isFresh(frame, epoch)) {
                freshRecord = key
                step = Step.DRAIN_HISTORY
                drainAt = now
                deliver(frame.weightGrams / 1000.0)
                sync(epoch)
                send(historyDump(epoch), "cleanup-history-dump")
            } else if (key != freshRecord && imported.add(key)) {
                if (imported.size > MAX_HISTORY_KEYS) imported.remove(imported.first())
            }
        }

        private fun isFresh(frame: SlScaleProtocol.StoredRecord, epoch: Long): Boolean =
            weighStarted > 0L &&
                frame.timestampEpochSeconds >= weighStarted - 60L &&
                abs(epoch - frame.timestampEpochSeconds) <= 600L &&
                abs(frame.weightGrams - lastWeight) <= 1000

        private fun sync(epoch: Long) {
            send(SlScaleProtocol.buildTimeSync(epoch), "time-sync")
            send(SlScaleProtocol.buildSyncFirst(), "sync-first")
            send(SlScaleProtocol.buildSyncSecond(), "sync-second")
        }

        private fun profile(variant: SlScaleProtocol.ProfileVariant, epoch: Long): ByteArray =
            SlScaleProtocol.buildProfile(variant, epoch, 1, age, male, targetKg)

        private fun historyDump(epoch: Long): ByteArray =
            SlScaleProtocol.buildHistoryDump(epoch, 1, age, male, targetKg)

        private fun deliver(kg: Double) {
            if (delivered) return
            delivered = true
            onFinal(kg)
        }

        companion object {
            const val IDLE_MS = 2_000L
            const val COMMIT_MS = 15_000L
            private const val MAX_HISTORY_KEYS = 256
        }
    }

    private enum class Step {
        DISCONNECTED, CONNECTING, DISCOVERING, SUBSCRIBING, HANDSHAKE,
        IDLE_HISTORY, LIVE, WAIT_IDLE, COMMIT, DRAIN_HISTORY, FINISHED,
    }

    // ===================== GATT 串行写队列 =====================

    private class ScaleGattQueue(
        private val gattProvider: () -> BluetoothGatt?,
        private val schedule: (Long, () -> Unit) -> (() -> Unit),
        private val onError: (String) -> Unit,
    ) {
        private class Op(val key: Any, val description: String, val start: () -> Boolean, val done: () -> Unit)

        private val pending = java.util.ArrayDeque<Op>()
        private var active: Op? = null
        private var cancelTimeout: (() -> Unit)? = null
        private var closed = false

        @SuppressLint("MissingPermission")
        fun enqueueDescriptor(descriptor: BluetoothGattDescriptor, value: ByteArray, description: String, done: () -> Unit = {}) {
            val bytes = value.copyOf()
            enqueue(descriptor, description, {
                val g = gattProvider() ?: return@enqueue false
                try {
                    if (Build.VERSION.SDK_INT >= 33) {
                        g.writeDescriptor(descriptor, bytes) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        descriptor.value = bytes
                        @Suppress("DEPRECATION")
                        g.writeDescriptor(descriptor)
                    }
                } catch (_: Exception) {
                    false
                }
            }, done)
        }

        @SuppressLint("MissingPermission")
        fun enqueueWrite(characteristic: BluetoothGattCharacteristic, value: ByteArray, description: String, done: () -> Unit = {}) {
            val bytes = value.copyOf()
            enqueue(characteristic, description, {
                val g = gattProvider() ?: return@enqueue false
                val type = if (characteristic.properties and BluetoothGattCharacteristic.PROPERTY_WRITE != 0) {
                    BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                } else {
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                }
                try {
                    if (Build.VERSION.SDK_INT >= 33) {
                        g.writeCharacteristic(characteristic, bytes, type) == BluetoothStatusCodes.SUCCESS
                    } else {
                        @Suppress("DEPRECATION")
                        characteristic.writeType = type
                        @Suppress("DEPRECATION")
                        characteristic.value = bytes
                        @Suppress("DEPRECATION")
                        g.writeCharacteristic(characteristic)
                    }
                } catch (_: Exception) {
                    false
                }
            }, done)
        }

        fun enqueue(key: Any, description: String, start: () -> Boolean, done: () -> Unit = {}) {
            if (closed) return
            if (pending.size + (if (active == null) 0 else 1) >= MAX_OPERATIONS) {
                fail("GATT 队列已满")
                return
            }
            pending.addLast(Op(key, description, start, done))
            drain()
        }

        fun onCharacteristicWrite(characteristic: BluetoothGattCharacteristic, status: Int) {
            complete(characteristic, status == BluetoothGatt.GATT_SUCCESS)
        }

        fun onDescriptorWrite(descriptor: BluetoothGattDescriptor, status: Int) {
            complete(descriptor, status == BluetoothGatt.GATT_SUCCESS)
        }

        private fun complete(key: Any, success: Boolean) {
            val op = active ?: return
            if (closed || op.key != key) return
            cancelTimeout?.invoke()
            cancelTimeout = null
            active = null
            if (!success) {
                fail("GATT 操作失败：${op.description}")
                return
            }
            try {
                op.done()
                drain()
            } catch (e: Exception) {
                fail(e.message ?: "未知错误")
            }
        }

        fun close() {
            closed = true
            cancelTimeout?.invoke()
            cancelTimeout = null
            active = null
            pending.clear()
        }

        private fun drain() {
            if (closed || active != null || pending.isEmpty()) return
            val op = pending.removeFirst()
            active = op
            cancelTimeout = schedule(OPERATION_TIMEOUT_MS) {
                if (active === op) fail("GATT 操作超时：${op.description}")
            }
            try {
                if (!op.start()) fail("GATT 操作无法开始：${op.description}")
            } catch (e: Exception) {
                fail(e.message ?: "未知错误")
            }
        }

        private fun fail(message: String) {
            if (closed) return
            close()
            onError(message)
        }

        companion object {
            const val OPERATION_TIMEOUT_MS = 5_000L
            const val MAX_OPERATIONS = 64
        }
    }
}
