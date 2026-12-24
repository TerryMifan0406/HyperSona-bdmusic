package com.aritxonly.bdfun.core.domain

import com.aritxonly.bdfun.core.model.video.PlayInfo

data class PlaybackQualityOption(val id: Int, val label: String, val vipLocked: Boolean = false)

private val vipQualityIds = setOf(100, 112, 116, 120, 125, 126, 127)

fun playbackQualityMenu(info: PlayInfo?, viewerVip: Boolean): List<PlaybackQualityOption> {
    if (info == null) return emptyList()
    val available = info.qualities.map { PlaybackQualityOption(it.id, it.label) }
    val visible = available.filter { it.id >= 64 }.ifEmpty { available }
    if (viewerVip) return visible

    val availableIds = available.mapTo(HashSet()) { it.id }
    val locked = info.supportedQualities.mapNotNull { (id, label) ->
        if (id in vipQualityIds && id !in availableIds) PlaybackQualityOption(id, label, vipLocked = true)
        else null
    }
    return (visible + locked).sortedByDescending { it.id }
}
