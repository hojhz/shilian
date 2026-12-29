package com.hojhz.shilian.core

import kotlin.math.roundToInt

/**
 * 薄荷健康 B1 智能体脂秤（蚂蚁阿福联名款，蓝牙名 AFU-BH-TZ-B1，型号 BHFC263X）
 * 的 AFU 20 字节帧协议。
 *
 * 帧布局：[0]=0xAF [1]=0x45 [2]=cmd [3..17]=body(15B) [18]=wireType
 * [19]=sum(raw[2..18]) & 0x1F。
 *
 * 常量与公式照抄两个公开 MIT 实现：
 *   OHealthDeviceBridge device/afu/AfuProtocol.kt
 *   openScale core/bluetooth/libs/AfuB1Lib.kt
 */
object SlScaleProtocol {

    const val FRAME_SIZE = 20

    const val WIRE_LIVE_WEIGHT = 0x51
    const val WIRE_IMPEDANCE = 0x52
    const val WIRE_STORED = 0x54
    const val WIRE_CONTROL = 0x5F
    const val WIRE_PROFILE = 0x61
    const val WIRE_SYNC = 0x62

    enum class ProfileVariant(val code: Int, val openByte: Int) {
        INITIAL(0x3F, 0xB6),
        GET_WEIGH_AGAIN_1(0x4B, 0xB6),
        GET_WEIGH_AGAIN_2(0x5B, 0xD9),
        FINAL(0x68, 0xD9),
        HISTORY_DUMP(0x8E, 0xDE),
    }

    sealed interface Frame {
        val raw: ByteArray
    }

    data class LiveWeight(
        val weightGrams: Int,
        val locked: Boolean,
        val mode: Int,
        override val raw: ByteArray,
    ) : Frame

    data class StoredRecord(
        val historyType: Int,
        val sequence: Int,
        val timestampEpochSeconds: Long,
        val weightGrams: Int,
        val resistanceOhms: Int,
        val locked: Boolean,
        override val raw: ByteArray,
    ) : Frame

    data class Impedance(
        val valid: Boolean,
        val resistanceOhms: Int,
        override val raw: ByteArray,
    ) : Frame

    data class ReportChunk(
        val index: Int,
        val payload: ByteArray,
        override val raw: ByteArray,
    ) : Frame

    data class ControlAck(
        val replyCommand: Int,
        val replyOperation: Int,
        override val raw: ByteArray,
    ) : Frame

    data class UnknownFrame(
        val wireType: Int,
        override val raw: ByteArray,
    ) : Frame

    /** 校验：长度 20、帧头 AF 45、校验和 = raw[2..18] 字节和取低 5 位。 */
    fun isValid(frame: ByteArray): Boolean {
        if (frame.size != FRAME_SIZE) return false
        if (u8(frame[0]) != 0xAF || u8(frame[1]) != 0x45) return false
        var sum = 0
        for (i in 2..18) sum += u8(frame[i])
        return (sum and 0x1F) == (u8(frame[19]) and 0x1F)
    }

    fun parse(frame: ByteArray): Frame? {
        if (!isValid(frame)) return null
        val raw = frame.copyOf()
        return when (val wireType = u8(raw[18])) {
            WIRE_LIVE_WEIGHT -> {
                // flags = le32(raw,2); weightGrams = flags & 0x3FFFF; locked = bit31; mode = raw[6]
                val flags = le32u(raw, 2)
                LiveWeight(
                    weightGrams = (flags and 0x3FFFF).toInt(),
                    locked = (flags and 0x80000000L) != 0L,
                    mode = u8(raw[6]),
                    raw = raw,
                )
            }
            WIRE_STORED -> {
                // timestamp = le32(raw,3); weightFlags = le32(raw,7); sequence = (raw[2]>>2)&0x3F
                val meta = u8(raw[2])
                val flags = le32u(raw, 7)
                StoredRecord(
                    historyType = meta and 0x03,
                    sequence = (meta ushr 2) and 0x3F,
                    timestampEpochSeconds = le32u(raw, 3),
                    weightGrams = (flags and 0x3FFFF).toInt(),
                    resistanceOhms = le16(raw, 13),
                    locked = (flags and 0x80000000L) != 0L,
                    raw = raw,
                )
            }
            WIRE_IMPEDANCE -> Impedance(
                valid = u8(raw[2]) == 0x01,
                resistanceOhms = le16(raw, 4),
                raw = raw,
            )
            WIRE_CONTROL -> when (u8(raw[2])) {
                0x14 -> ReportChunk(u8(raw[3]), raw.copyOfRange(4, 18), raw)
                0x12 -> ControlAck(u8(raw[3]), u8(raw[4]), raw)
                else -> UnknownFrame(wireType, raw)
            }
            else -> UnknownFrame(wireType, raw)
        }
    }

    // ===================== 手机 -> 秤 的帧 =====================

    /** time-sync：cmd 0x16、wire 0x5F，byte[3..6]=epoch LE，byte[7]=0x20。 */
    fun buildTimeSync(epochSeconds: Long): ByteArray = frame(WIRE_CONTROL) {
        this[2] = 0x16
        putLe32(this, 3, epochSeconds)
        this[7] = 0x20
    }

    /** 握手第一条 sync-request（OHealth buildSyncFirst 的二进制原样）。 */
    fun buildSyncFirst(): ByteArray = byteArrayOf(
        0xAF.toByte(), 0x45, 0x04, 0x00, 0x01, 0xAF.toByte(), 0xB6.toByte(), 0x17,
        0x1D, 0x01, 0x00, 0x02, 0xB4.toByte(), 0xC6.toByte(), 0x1B, 0x56,
        0x01, 0x00, 0x62, 0x00,
    ).withChecksum()

    /** 握手第二条 sync-request（OHealth buildSyncSecond 的二进制原样）。 */
    fun buildSyncSecond(): ByteArray = byteArrayOf(
        0xAF.toByte(), 0x45, 0x04, 0x01, 0x03, 0xA5.toByte(), 0xF8.toByte(), 0x11,
        0x1D, 0x02, 0x00, 0x04, 0xB4.toByte(), 0xC6.toByte(), 0x1B, 0x1D,
        0x01, 0x00, 0x62, 0x00,
    ).withChecksum()

    /**
     * 0x61 user profile。
     * body: time4 (LE epoch) at3..6, [7]=0, [8]=userSlot, [9]=0xAF, [10]=openByte,
     * [11]=0x17, [12]=age, [13]=male?1:0, [14..15]=targetKg*100 LE, [16]=0x03, [17]=0。
     */
    fun buildProfile(
        variant: ProfileVariant,
        epochSeconds: Long,
        userSlot: Int,
        age: Int,
        male: Boolean,
        targetKg: Double,
    ): ByteArray = frame(WIRE_PROFILE) {
        this[2] = variant.code.toByte()
        putLe32(this, 3, epochSeconds)
        this[7] = 0
        this[8] = userSlot.coerceIn(0, 255).toByte()
        this[9] = 0xAF.toByte()
        this[10] = variant.openByte.toByte()
        this[11] = 0x17
        this[12] = age.coerceIn(0, 255).toByte()
        this[13] = (if (male) 1 else 0).toByte()
        putLe16(this, 14, (targetKg * 100.0).roundToInt().coerceIn(0, 0xFFFF))
        this[16] = 0x03
        this[17] = 0
    }

    fun buildHistoryDump(
        epochSeconds: Long,
        userSlot: Int,
        age: Int,
        male: Boolean,
        targetKg: Double,
    ): ByteArray = buildProfile(ProfileVariant.HISTORY_DUMP, epochSeconds, userSlot, age, male, targetKg)

    /** ACK：cmd 0x12、wire 0x5F，body[3]=replyWireType、[4]=0、[5]=correlation。 */
    fun buildAck(replyType: Int, correlation: Int = 0): ByteArray = frame(WIRE_CONTROL) {
        this[2] = 0x12
        this[3] = replyType.toByte()
        this[4] = 0
        this[5] = correlation.coerceIn(0, 255).toByte()
    }

    /** 0x14 chunk request（body 全 0）。 */
    fun buildChunkRequest(): ByteArray = frame(WIRE_CONTROL) { this[2] = 0x14 }

    fun toHex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(u8(it)) }

    // ===================== 内部小工具 =====================

    private fun frame(wireType: Int, body: ByteArray.() -> Unit): ByteArray {
        val f = ByteArray(FRAME_SIZE)
        f[0] = 0xAF.toByte()
        f[1] = 0x45
        f[18] = wireType.toByte()
        f.body()
        return f.withChecksum()
    }

    private fun ByteArray.withChecksum(): ByteArray {
        var sum = 0
        for (i in 2..18) sum += u8(this[i])
        this[19] = (sum and 0x1F).toByte()
        return this
    }

    private fun le16(raw: ByteArray, off: Int): Int = u8(raw[off]) or (u8(raw[off + 1]) shl 8)

    private fun le32u(raw: ByteArray, off: Int): Long =
        u8(raw[off]).toLong() or
            (u8(raw[off + 1]).toLong() shl 8) or
            (u8(raw[off + 2]).toLong() shl 16) or
            (u8(raw[off + 3]).toLong() shl 24)

    private fun putLe16(raw: ByteArray, off: Int, v: Int) {
        raw[off] = (v and 0xFF).toByte()
        raw[off + 1] = ((v ushr 8) and 0xFF).toByte()
    }

    private fun putLe32(raw: ByteArray, off: Int, v: Long) {
        raw[off] = (v and 0xFF).toByte()
        raw[off + 1] = ((v ushr 8) and 0xFF).toByte()
        raw[off + 2] = ((v ushr 16) and 0xFF).toByte()
        raw[off + 3] = ((v ushr 24) and 0xFF).toByte()
    }

    private fun u8(v: Byte): Int = v.toInt() and 0xFF
}
