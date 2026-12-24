package com.aritxonly.bdfun.core.domain

interface LivePlayback {
    fun prepare(url: String)
    fun play()
    fun pause()
    fun release()

    /** 系统媒体控件用的房间信息：标题 / 主播 / 封面。默认空实现，播放器替身不必关心。 */
    fun updateMediaMetadata(title: String, artist: String, artworkUrl: String?) {}

    /** 页面在前台时激活媒体会话；离开页面关闭，避免通知栏留下一个假会话。 */
    fun setMediaControlsEnabled(enabled: Boolean) {}

    /** 系统媒体键的播放/暂停回调；页面用它同步自己的 playing 状态。 */
    fun setPlaybackCommandListener(listener: ((Boolean) -> Unit)?) {}
}
