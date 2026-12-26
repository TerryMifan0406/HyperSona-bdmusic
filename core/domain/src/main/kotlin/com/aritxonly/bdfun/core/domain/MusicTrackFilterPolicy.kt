package com.aritxonly.bdfun.core.domain

/** 设置存储键：自动过滤并剔除播放列表中的 VIP/付费歌曲。 */
const val VIP_TRACK_FILTER_PREF_KEY = "filter_vip_tracks"

/** 开启时按调用方提供的 VIP 判定过滤歌曲；关闭时原样返回，不改变既有列表顺序。 */
fun <T> filterVipTracks(
    enabled: Boolean,
    tracks: List<T>,
    isVip: (T) -> Boolean,
): List<T> = if (enabled) tracks.filterNot(isVip) else tracks
