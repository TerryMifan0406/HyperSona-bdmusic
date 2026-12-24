package com.aritxonly.bdfun.core.common

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 播放量/粉丝数一类的紧凑数字：1.2万 / 3.4亿。 */
fun formatCount(value: Long): String = when {
    value >= 100_000_000 -> oneDecimal(value / 100_000_000.0, "亿")
    value >= 10_000 -> oneDecimal(value / 10_000.0, "万")
    else -> value.toString()
}

// 列表滚动时每张卡片都要格式化两次；String.format 会新建 Formatter 并解析格式串，
// 这里用整数运算手写，结果与 "%.1f" 一致（含 92233720368.5 亿这种边界）。
private fun oneDecimal(value: Double, unit: String): String {
    val scaled = kotlin.math.round(value * 10).toLong()
    return "${scaled / 10}.${scaled % 10}$unit"
}

/** 视频时长：mm:ss 或 h:mm:ss。 */
fun formatDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "$h:${twoDigits(m)}:${twoDigits(s)}" else "$m:${twoDigits(s)}"
}

private fun twoDigits(value: Int): String = if (value in 0..9) "0$value" else value.toString()

// SimpleDateFormat 不是线程安全的，按线程缓存一份，避免每条记录都新建。
private val dateFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy年M月d日", Locale.CHINA)
}
private val dateTimeFormatter = ThreadLocal.withInitial {
    SimpleDateFormat("yyyy年M月d日 HH:mm", Locale.CHINA)
}

/** 秒级时间戳 → 年月日。 */
fun formatDate(epochSeconds: Long): String =
    dateFormatter.get()!!.format(Date(epochSeconds * 1000))

/** 秒级时间戳 → 年月日和时分。 */
fun formatDateTime(epochSeconds: Long): String =
    dateTimeFormatter.get()!!.format(Date(epochSeconds * 1000))

/**
 * 历史记录的观看时间：当天和前一天保留相对日期，所有记录显示到分钟。
 *
 * [nowSeconds] 由调用方传入，保证同一帧里多条记录用同一个「今天」，
 * 也让纯 JVM 测试不必依赖真实时钟。
 */
fun formatViewedAt(epochSeconds: Long, nowSeconds: Long = System.currentTimeMillis() / 1000): String {
    val zone = java.time.ZoneId.systemDefault()
    val viewed = java.time.Instant.ofEpochSecond(epochSeconds).atZone(zone)
    val today = java.time.Instant.ofEpochSecond(nowSeconds).atZone(zone).toLocalDate()
    return when (viewed.toLocalDate()) {
        today -> "今天 ${viewed.format(viewedTimeFormatter)}"
        today.minusDays(1) -> "昨天 ${viewed.format(viewedTimeFormatter)}"
        else -> formatDateTime(epochSeconds)
    }
}

private val viewedTimeFormatter = java.time.format.DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ROOT)

/** 列表发布时间：当天显示相对时间，昨天及更早的日期精确到分钟。 */
fun formatVideoPublishTime(epochSeconds: Long, nowSeconds: Long = System.currentTimeMillis() / 1000): String {
    if (epochSeconds <= 0) return ""
    val zone = java.time.ZoneId.systemDefault()
    val date = java.time.Instant.ofEpochSecond(epochSeconds).atZone(zone)
    val now = java.time.Instant.ofEpochSecond(nowSeconds).atZone(zone)
    return when (date.toLocalDate()) {
        now.toLocalDate() -> {
            val minutes = ((nowSeconds - epochSeconds).coerceAtLeast(0) / 60)
            when {
                minutes < 1 -> "今天 刚刚"
                minutes < 60 -> "今天 ${minutes}分钟前"
                else -> "今天 ${minutes / 60}小时前"
            }
        }
        now.toLocalDate().minusDays(1) -> "昨天 ${date.format(viewedTimeFormatter)}"
        else -> formatDateTime(epochSeconds)
    }
}
