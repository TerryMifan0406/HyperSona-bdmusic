package com.musicfusion.core.logging

/**
 * Windows Desktop adapter. Only SafeLogEvent.safeString() crosses the platform boundary.
 */
class DesktopSafeLogger : SafeLogger {
    override fun log(event: SafeLogEvent) {
        System.err.println(event.safeString())
    }
}
