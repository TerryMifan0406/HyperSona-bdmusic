package com.aritxonly.bdfun.infra.playback

/** 每两秒采样。暂停不计时，给连接超时后切换线路留出时间，仍有下载进度时延长观察。 */
internal class DashStartupWatch(private var bytes: Long) {
    private var seconds = 0

    fun expired(received: Long, playingVideo: Boolean, ready: Boolean): Boolean {
        val progress = received != bytes
        bytes = received
        seconds = if (playingVideo) seconds + 2 else 0
        return seconds >= 16 || (seconds >= 6 && !progress) || (seconds >= 4 && ready)
    }
}
