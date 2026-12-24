package com.aritxonly.bdfun.feature.library.application

import com.aritxonly.bdfun.core.model.library.HistoryItem
import com.aritxonly.bdfun.core.common.formatDuration

internal data class HistoryProgress(val fraction: Float?, val label: String)

/** 历史游标接口的进度和时长均为秒；-1 代表已看完。 */
internal fun HistoryItem.historyProgress(): HistoryProgress {
    val total = duration.coerceAtLeast(0)
    val position = if (progress < 0 && total > 0) total else progress.coerceAtLeast(0)
    val clamped = if (total > 0) position.coerceAtMost(total) else position
    fun time(seconds: Int) = formatDuration(seconds).let { if (seconds < 3600) it.padStart(5, '0') else it }
    val totalText = if (total > 0) time(total) else "--:--"
    val positionText = if (progress < 0 && total == 0) "--:--" else time(clamped)
    return HistoryProgress(if (total > 0) clamped.toFloat() / total else null, "$positionText/$totalText")
}
