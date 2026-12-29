package com.aritxonly.bdfun.core.domain

/** 设置存储键：自动过滤并剔除播放列表中的 VIP/付费歌曲。 */
const val VIP_TRACK_FILTER_PREF_KEY = "filter_vip_tracks"

/** 设置存储键：无 VIP 权限时，官方线路 VIP 歌曲试听 5 秒后自动跳过（关闭则按官方默认 30 秒试听）。 */
const val VIP_PREVIEW_SKIP_PREF_KEY = "vip_preview_skip"

/** 开启时按调用方提供的 VIP 判定过滤歌曲；关闭时原样返回，不改变既有列表顺序。 */
fun <T> filterVipTracks(
    enabled: Boolean,
    tracks: List<T>,
    isVip: (T) -> Boolean,
): List<T> = if (enabled) tracks.filterNot(isVip) else tracks
