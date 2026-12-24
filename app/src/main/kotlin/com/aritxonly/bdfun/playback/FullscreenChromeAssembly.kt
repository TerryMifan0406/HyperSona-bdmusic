package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.infra.playback.AndroidDeviceStatus
import com.aritxonly.bdfun.infra.playback.AndroidDeviceStatusSource

internal class FullscreenChromeAssembly(val appearance: FullscreenAppearance, val slots: FullscreenChromeSlots)

/** 原app资源、图片请求与共用设置展示只在组装壳接线，不进入视频模块。 */
@Composable
internal fun rememberFullscreenChromeAssembly(): FullscreenChromeAssembly {
    val settings = LocalVideoPageState.current.settings
    // 电量和网络是系统服务，只在组装壳里订阅；flow 本身是冷的，全屏顶栏离开组合就注销监听。
    val context = LocalContext.current
    val deviceStatusSource = remember(context) { AndroidDeviceStatusSource(context) }
    val deviceStatusFlow = remember(deviceStatusSource) { deviceStatusSource.observe() }
    val glyphs = teakIcons.drawables
    val icons = remember(glyphs) {
        FullscreenIconAssets(TeakIcon.PlayerPlay, TeakIcon.PlayerNext, TeakIcon.PlayerDanmakuOn,
            TeakIcon.PlayerDanmakuOff, TeakIcon.PlayerDanmakuSettings, glyphs.like(false), glyphs.like(true),
            TeakIcon.Share)
    }
    val slots = remember {
        FullscreenChromeSlots(
            avatar = { face, modifier ->
                AsyncImage(model = rememberImageRequest(face), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = modifier)
            },
            cover = { cover, modifier ->
                AsyncImage(model = rememberImageRequest(cover), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = modifier)
            },
            danmakuSettings = { items ->
                DanmakuSettingsContent(fullscreen = true, onInteract = {}, danmakuItems = items) {
                    DanmakuCloudRulesEntry(onInteract = {})
                }
            },
            comments = { info, paneWidth, modifier ->
                // 全屏评论面板复用详情页那套评论页；这里必须换 key，
                // 换集/换稿件时评论列表、楼中楼都要跟着重建。
                val comments = info.comments
                androidx.compose.runtime.key(comments.aid, comments.bvid) {
                    // 面板是黑底，评论子树必须跟着深色走，否则正文会取到浅色主题的黑字。
                    FullscreenCommentTheme {
                        // 面板只有四百多 dp 宽，评论页的「评论 N」大标题和 96dp 底部留白在这儿只会挤掉正文。
                        androidx.compose.foundation.layout.Box(modifier) {
                            CommentScreen(
                                request = CommentScreenRequest(
                                    aid = comments.aid,
                                    upMid = comments.upMid,
                                    title = info.title,
                                    bvid = comments.bvid,
                                    commentOid = comments.aid.toString(),
                                    commentType = 1,
                                ),
                                onBack = {},
                                showCommentCount = false,
                                layout = CommentScreenLayout(
                                    bare = true, topInset = 6.dp, bottomPadding = 20.dp,
                                    flatList = true,
                                    // 面板右侧贴着刘海/挖孔：默认的状态栏 padding 正好把首条评论让出来。
                                    immersiveStatusBar = false,
                                    // 楼中楼是独立窗口，顶边默认读「播放器底边」；全屏时那是整屏高度，
                                    // 面板会被压成 1px 高，表现为点了没反应。这里钉死从屏幕顶开始、宽同面板。
                                    threadPlayerBottom = 0.dp,
                                    threadPaneWidth = paneWidth,
                                ),
                            )
                        }
                    }
                }
            },
            // 楼中楼和主列表共享输入栏，覆盖层不会另建输入框。
            commentComposer = { modifier ->
                FullscreenCommentTheme { CommentReplyBar(modifier = modifier) }
            },
            // 顶栏右侧的网络/电量：订阅方是这个 composable，离开全屏（宿主移出组合）即自动注销。
            deviceStatus = { FullscreenDeviceStatusSlot(deviceStatusFlow) },
        )
    }
    return FullscreenChromeAssembly(FullscreenAppearance(BrandPink, icons,
        settings.showFullscreenActions, settings.showViewerCount, settings.showFullscreenTime), slots)
}

/** 把系统网络/电量投影成顶栏徽标；状态没变时不会触发重组。 */
@Composable
private fun FullscreenDeviceStatusSlot(flow: kotlinx.coroutines.flow.Flow<AndroidDeviceStatus>): FullscreenDeviceStatus {
    val status by flow.collectAsState(initial = AndroidDeviceStatus())
    return FullscreenDeviceStatus(
        network = when {
            status.wifi -> FullscreenNetwork.WiFi
            status.cellular -> FullscreenNetwork.Cellular
            else -> null
        },
        batteryPercent = status.batteryPercent,
        charging = status.charging,
    )
}
