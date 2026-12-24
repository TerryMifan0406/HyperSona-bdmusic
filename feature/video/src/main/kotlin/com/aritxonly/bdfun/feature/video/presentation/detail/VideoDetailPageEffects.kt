package com.aritxonly.bdfun.ui

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import com.aritxonly.bdfun.core.model.video.Quality
import com.aritxonly.bdfun.core.model.video.VideoDetail
import com.aritxonly.bdfun.core.model.video.VideoItem

@Composable
fun RegisterVideoDanmakuSender(
    detail: VideoDetail?, currentCid: Long,
    metadataController: com.aritxonly.bdfun.feature.video.application.VideoMetadataStateHolder,
    detailController: com.aritxonly.bdfun.feature.video.application.VideoDetailStateHolder,
    ports: VideoDetailEffectPorts,
) {
    val VideoPageBus = ports.danmaku
    // 本页发送器共享给采集层外的Activity覆盖层，仍随原aid/cid绑定和释放。
    DisposableEffect(currentCid, detail?.aid) {
        val d = detail
        if (d != null) {
            VideoPageBus.danmakuModeration = metadataController.danmakuModeration
            VideoPageBus.danmakuReporter = { id, reason, content ->
                metadataController.reportDanmaku(com.aritxonly.bdfun.core.domain.DanmakuReport(currentCid, id, reason, content))
            }
            VideoPageBus.danmakuVotes = metadataController.danmakuVotes
            VideoPageBus.danmakuVoteLoader = { ids -> metadataController.loadDanmakuVotes(currentCid, ids) }
            VideoPageBus.danmakuLiker = { id -> metadataController.likeDanmaku(currentCid, id) }
            VideoPageBus.aid = d.aid
            VideoPageBus.cid = currentCid
            VideoPageBus.danmakuOwnerMid = d.ownerMid
            val send: StyledDanmakuSender = { text, mode, fontSize, color, appearance ->
                val id = metadataController.sendDanmaku(
                    com.aritxonly.bdfun.core.domain.DanmakuPost(
                        currentCid, d.bvid, text, VideoPageBus.danmakuProgressMs, mode, fontSize, color, d.aid, appearance,
                    ),
                )
                if (id != null && VideoPageBus.cid == currentCid) {
                    ports.sentHistory().record(
                        kind = "danmaku",
                        text = text,
                        bvid = d.bvid,
                        title = d.title,
                        videoTimeMs = VideoPageBus.danmakuProgressMs,
                    )
                    // 自己刚发的弹幕立即出现在弹幕层里（带圆角底）
                    detailController.appendDanmaku(com.aritxonly.bdfun.core.model.video.DanmakuItem(
                        timeMs = VideoPageBus.danmakuProgressMs,
                        mode = mode,
                        color = color,
                        size = fontSize / 25f,
                        text = text,
                        self = true,
                        id = id,
                        vipColor = appearance.vipColor,
                        upIdentity = appearance.upIdentity,
                    ))
                }
                id != null
            }
            VideoPageBus.styledDanmakuSender = send
            VideoPageBus.danmakuSender = { text, mode, size, color ->
                send(text, mode, size, color, com.aritxonly.bdfun.core.domain.DanmakuSendAppearance())
            }
        }
        onDispose { VideoPageBus.danmakuOwnerMid = 0; VideoPageBus.styledDanmakuSender = null; VideoPageBus.danmakuModeration = null; VideoPageBus.danmakuSender = null; VideoPageBus.danmakuLiker = null; VideoPageBus.danmakuVotes = null; VideoPageBus.danmakuVoteLoader = null; VideoPageBus.danmakuReporter = null }
    }

}

@Composable
fun BindBackgroundVideoMetadata(video: VideoItem, detail: VideoDetail?, currentCid: Long, activeQuality: Quality?, ports: VideoDetailEffectPorts) {
    // 底栏唱片用：当前播放的视频、标题、封面、集数。切 P / 切合集时一起更新。
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(
        lifecycle,
        video.bvid,
        detail?.bvid,
        detail?.title,
        detail?.cover,
        currentCid,
        activeQuality?.id,
    ) {
        val d = detail
        val item = video.copy(
            bvid = d?.bvid ?: video.bvid,
            aid = d?.aid ?: video.aid,
            title = d?.title ?: video.title,
            cover = d?.cover ?: video.cover,
            ownerName = d?.ownerName ?: video.ownerName,
            ownerFace = d?.ownerFace ?: video.ownerFace,
            ownerMid = d?.ownerMid ?: video.ownerMid,
            play = d?.play ?: video.play,
            danmaku = d?.danmaku ?: video.danmaku,
            duration = d?.duration ?: video.duration,
            pubdate = d?.pubdate ?: video.pubdate,
            extras = video.extras.copy(
                cid = currentCid,
            ),
        )
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            ports.updateBackground(item, d, currentCid, activeQuality?.id ?: 0)
        }
    }
}
