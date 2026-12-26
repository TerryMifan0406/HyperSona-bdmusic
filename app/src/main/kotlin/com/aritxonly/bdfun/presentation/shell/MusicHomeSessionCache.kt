package com.aritxonly.bdfun

import com.aritxonly.bdfun.account.DynamicPlaylistKind
import com.aritxonly.bdfun.account.DynamicPlaylistResult
import com.aritxonly.bdfun.account.HyperSonaProvider

internal data class MusicHomeSnapshot(
    val playlists: Map<DynamicPlaylistKind, DynamicPlaylistResult>,
    val likedTrackIds: Set<String>,
)

/**
 * 本次进程内的首页音乐缓存：页面重建/切换回来时直接复用已加载结果，
 * 只有平台或账号变化、或用户手动下拉刷新时才重新请求接口。
 */
internal object MusicHomeSessionCache {
    private val entries = mutableMapOf<String, MusicHomeSnapshot>()

    @Synchronized
    fun key(provider: HyperSonaProvider, accountKey: String): String = "${provider.name}:$accountKey"

    @Synchronized
    fun get(key: String): MusicHomeSnapshot? = entries[key]

    @Synchronized
    fun put(key: String, snapshot: MusicHomeSnapshot) {
        entries[key] = snapshot
    }

    @Synchronized
    fun updateLiked(key: String, likedTrackIds: Set<String>) {
        val old = entries[key] ?: return
        entries[key] = old.copy(likedTrackIds = likedTrackIds)
    }
}
