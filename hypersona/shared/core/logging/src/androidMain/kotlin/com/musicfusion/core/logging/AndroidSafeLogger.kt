package com.musicfusion.core.logging

import android.util.Log

/**
 * Android adapter. Only SafeLogEvent.safeString() crosses the platform boundary.
 */
class AndroidSafeLogger : SafeLogger {
    override fun log(event: SafeLogEvent) {
        Log.i(TAG, event.safeString())
    }

    private companion object {
        const val TAG = "MusicFusion"
    }
}
