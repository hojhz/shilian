package com.hojhz.shilian.core

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 食练热量/营养计算 —— 全部为纯函数，无 Android 依赖，便于单测与复用。
 */
object SlCalc {

    private const val KCAL_PER_KG_FAT = 7700.0

    /**
     * 基础代谢率（Mifflin-St Jeor）。
     * 男：10*w + 6.25*h - 5*age + 5；女：10*w + 6.25*h - 5*age - 161。
     *
     * @param sex  "male" / "男" 视为男性，其余按女性处理
     * @param age  年龄（岁）
     * @param h    身高（cm）
     * @param w    体重（kg）
     */
    fun bmr(sex: String, age: Int, h: Double, w: Double): Double {
        val base = 10.0 * w + 6.25 * h - 5.0 * age
        val isMale = sex.trim().lowercase().let { it == "male" || it == "m" || it == "男" }
        return if (isMale) base + 5.0 else base - 161.0
    }

    /**
     * 每日总消耗 = BMR × 活动系数。
     * 活动系数约定：1.2（久坐）/ 1.375（轻度）/ 1.55（中度）/ 1.725（高度）。
     */
    fun tdee(bmr: Double, act: Double): Double = bmr * act

    /**
     * 每日摄入目标：TDEE - 每周减重(kg)折算的日均缺口；
     * 下限 1200，四舍五入取整到 10。
     *
     * @param weekly 每周目标体重变化（kg，正数=减重）
     */
    fun dailyKcal(tdee: Double, weekly: Double): Int {
        val raw = tdee - weekly * KCAL_PER_KG_FAT / 7.0
        val floored = max(raw, 1200.0)
        return (floored / 10.0).roundToInt() * 10
    }

    /**
     * 宏量营养素分配（克）：
     * 蛋白 = 目标体重 × 1.6；脂肪 = kcal × 25% / 9；碳水 = 剩余热量 / 4。
     */
    fun macros(kcal: Int, goalWeightKg: Double): Macros {
        val protein = goalWeightKg * 1.6
        val fat = kcal * 0.25 / 9.0
        val carb = (kcal - protein * 4.0 - fat * 9.0) / 4.0
        return Macros(protein = protein, fat = fat, carb = carb)
    }

    /**
     * 运动消耗（kcal）= 秒数/60 × 每分钟消耗 × 0.55。
     */
    fun trainBurn(seconds: Int, kcalPerMin: Double): Double =
        seconds / 60.0 * kcalPerMin * 0.55

    /**
     * 步数折算消耗（kcal）= 0.00057 × 体重(kg) × 步数。
     */
    fun stepsToKcal(steps: Long, weightKg: Double): Double =
        0.00057 * weightKg * steps

    /** 宏量营养素结果（单位：克）。 */
    data class Macros(
        val protein: Double,
        val fat: Double,
        val carb: Double,
    )
}
