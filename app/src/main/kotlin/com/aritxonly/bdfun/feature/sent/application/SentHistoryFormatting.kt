package com.aritxonly.bdfun.feature.sent.application

import com.aritxonly.bdfun.core.common.formatDateTime

internal fun formatVideoTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        "%d:%02d:%02d".format(h, m, s)
    } else {
        "%02d:%02d".format(m, s)
    }
}

internal fun formatSentAt(ms: Long): String =
    formatDateTime(Math.floorDiv(ms, 1000L))
