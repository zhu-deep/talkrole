package com.english.oralstudy.data.llm

import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * DeepSeek 官方价（deepseek-flash，2026-11 官网价，单位：元/百万 token）
 *
 * - 输入·缓存命中：空闲 0.02 / 高峰 0.04
 * - 输入·缓存未命中：空闲 1 / 高峰 2
 * - 输出：空闲 4 / 高峰 8
 *
 * 高峰 = 北京时间工作日 09:00–12:00、14:00–18:00，其余时间（含周末）半价。
 * 官方还给法定节假日按空闲价，这里按工作日近似，节假日当天显示的金额会略偏高
 */
object DeepSeekPricing {

    private const val IN_HIT_IDLE = 0.02
    private const val IN_HIT_PEAK = 0.04
    private const val IN_MISS_IDLE = 1.0
    private const val IN_MISS_PEAK = 2.0
    private const val OUT_IDLE = 4.0
    private const val OUT_PEAK = 8.0

    private val BEIJING: ZoneId = ZoneId.of("Asia/Shanghai")

    /** 按北京时间判断当前是否处于高峰时段 */
    fun isPeakNow(): Boolean = isPeak(ZonedDateTime.now(BEIJING))

    fun isPeak(now: ZonedDateTime): Boolean {
        val day = now.dayOfWeek
        if (day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY) return false
        val t = now.toLocalTime()
        return isWithin(t, 9, 12) || isWithin(t, 14, 18)
    }

    private fun isWithin(t: LocalTime, fromHour: Int, toHour: Int): Boolean =
        !t.isBefore(LocalTime.of(fromHour, 0)) && t.isBefore(LocalTime.of(toHour, 0))

    fun costYuan(
        cacheHitTokens: Int,
        cacheMissTokens: Int,
        outputTokens: Int,
        peak: Boolean
    ): Double {
        val hit = if (peak) IN_HIT_PEAK else IN_HIT_IDLE
        val miss = if (peak) IN_MISS_PEAK else IN_MISS_IDLE
        val out = if (peak) OUT_PEAK else OUT_IDLE
        return (cacheHitTokens * hit + cacheMissTokens * miss + outputTokens * out) / 1_000_000.0
    }
}