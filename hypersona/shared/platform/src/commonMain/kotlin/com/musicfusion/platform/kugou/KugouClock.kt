package com.musicfusion.platform.kugou

/**
 * Epoch-millisecond clock seam. QR login needs wall-clock expiry values and
 * common code has no platform clock. Tests inject a fixed clock so TTL and
 * expiry behaviour is deterministic.
 */
fun interface KugouClock {
    fun nowEpochMillis(): Long
}

/**
 * Platform wall clock, implemented in androidMain/desktopMain. It is used only
 * for local expiry bookkeeping and never participates in a request signature.
 */
expect fun systemEpochMillis(): Long

internal object SystemKugouClock : KugouClock {
    override fun nowEpochMillis(): Long = systemEpochMillis()
}