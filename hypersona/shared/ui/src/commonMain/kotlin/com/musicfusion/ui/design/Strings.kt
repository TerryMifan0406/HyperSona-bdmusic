package com.musicfusion.ui.design

/**
 * Single place for the user-facing labels used by shared UI. The current
 * phase ships Chinese copy; adding another locale later only requires a
 * locale-specific implementation/provider rather than touching components.
 */
object MfStrings {
    const val appName = "MusicFusion"
    const val tagline = "本地音乐播放器"
    const val home = "首页"
    const val search = "搜索"
    const val library = "本地音乐"
    const val playlists = "歌单"
    const val favorites = "收藏"
    const val nowPlaying = "正在播放"
    const val noTrack = "还没有播放中的歌曲"
    const val openPlayer = "打开完整播放器"
    const val importMusic = "导入音乐"
    const val import = "导入"
    const val play = "播放"
    const val pause = "暂停"
    const val previous = "上一首"
    const val next = "下一首"
    const val lyrics = "歌词"
    const val hideLyrics = "隐藏歌词"
    const val queue = "队列"
    const val favorite = "收藏"
    const val unfavorite = "取消收藏"
    const val emptyLyrics = "暂无歌词"
    const val emptyLyricsHint = "将同名 .lrc 文件放在音频旁边，或使用带歌词标签的文件"
    const val searchLocal = "搜索本地音乐"
    const val searchHint = "输入歌曲、艺术家、专辑或歌单名称。"
    const val noResults = "没有找到结果"
    const val retry = "重试"
    const val cancel = "取消"
    const val close = "关闭"
    const val create = "创建"
    const val delete = "删除"
    const val playAll = "播放全部"
    const val addToQueue = "加入播放队列"

    fun trackCount(count: Int): String = "$count 首歌曲"
    fun playlistCount(count: Int): String = "$count 个歌单"
    fun errorTitle(): String = "播放状态异常"
    fun engineUnavailable(): String = "播放引擎不可用：需要外部 VLC 运行时"
    fun outputDevices(count: Int): String = "输出设备：$count 个可用"
}
