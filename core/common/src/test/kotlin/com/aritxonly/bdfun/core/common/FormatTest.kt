package com.aritxonly.bdfun.core.common

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class FormatTest {
    @Test fun countBoundaries() = withDefaults {
        assertEquals("0", formatCount(0))
        assertEquals("-1", formatCount(-1))
        assertEquals("9999", formatCount(9999))
        assertEquals("1.0万", formatCount(10000))
        assertEquals("1.0亿", formatCount(100000000))
        assertEquals("92233720368.5亿", formatCount(Long.MAX_VALUE))
    }

    @Test fun durationBoundaries() = withDefaults {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:-1", formatDuration(-1))
        assertEquals("59:59", formatDuration(3599))
        assertEquals("1:00:00", formatDuration(3600))
        assertEquals("596523:14:07", formatDuration(Int.MAX_VALUE))
    }

    @Test fun datesAcrossYearBoundary() = withDefaults {
        assertEquals("1970年1月1日", formatDate(0))
        assertEquals("1969年12月31日", formatDate(-1))
        assertEquals("2023年12月31日", formatDate(1704067199))
        assertEquals("2024年1月1日", formatDate(1704067200))
        assertEquals("1970年1月1日 00:00", formatDateTime(0))
        assertEquals("1969年12月31日 23:59", formatDateTime(-1))
        assertEquals("2023年12月31日 23:59", formatDateTime(1704067199))
        assertEquals("2024年1月1日 00:00", formatDateTime(1704067200))
        assertEquals("2100年1月1日", formatDate(4102444800))
        assertEquals("2100年1月1日 00:00", formatDateTime(4102444800))
    }

    @Test fun viewedAtUsesRelativeDayThenExactTime() = withDefaults {
        // 2024-01-01 00:00 UTC 当作「现在」。
        val now = 1704067200L
        assertEquals("今天 00:00", formatViewedAt(now, now))
        assertEquals("今天 00:01", formatViewedAt(now + 60, now))
        // 前一秒还在昨天（跨天边界），不能算成今天。
        assertEquals("昨天 23:59", formatViewedAt(now - 1, now))
        assertEquals("昨天 00:00", formatViewedAt(1703980800, now))
        assertEquals("2023年12月30日 00:00", formatViewedAt(1703894400, now))
    }

    @Test fun videoPublishTimeRespectsCalendarDays() = withDefaults {
        val now = 1704110400L // 2024-01-01 12:00 UTC
        assertEquals("今天 刚刚", formatVideoPublishTime(now, now))
        assertEquals("今天 5分钟前", formatVideoPublishTime(now - 300, now))
        assertEquals("今天 2小时前", formatVideoPublishTime(now - 7200, now))
        assertEquals("昨天 23:59", formatVideoPublishTime(1704067140, now))
        assertEquals("2023年12月30日 00:00", formatVideoPublishTime(1703894400, now))
        assertEquals("2024年1月1日 12:00", formatVideoPublishTime(now, now + 2 * 86400))
        assertEquals("", formatVideoPublishTime(0, now))
    }

    private fun withDefaults(block: () -> Unit) {
        val locale = Locale.getDefault()
        val zone = TimeZone.getDefault()
        try {
            Locale.setDefault(Locale.CHINA)
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
            block()
        } finally {
            Locale.setDefault(locale)
            TimeZone.setDefault(zone)
        }
    }
}
