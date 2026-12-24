package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.cast.CastRequestState
import com.aritxonly.bdfun.core.domain.VideoStreamRequest
import kotlinx.coroutines.launch

/** 换稿、分 P 或清晰度时取消旧请求，避免把前一条视频投给电视。 */
@Composable
internal fun rememberCastRequest(media: VideoMediaInput, cid: Long, ui: VideoPlayerUiStateHolder): () -> Unit =
    key(media.bvid, cid, media.info, media.quality, ui) {
        val context = LocalContext.current
        val preloader = LocalVideoPageState.current.dependencies.portrait.preloader
        val scope = rememberCoroutineScope()
        val resolver = remember(media.detail) {
            OnDemandStream(media.info?.fallbackUrl) {
                val detail = media.detail
                if (detail == null || cid <= 0L || media.info?.qualities.isNullOrEmpty()) null
                else preloader.fallback(VideoStreamRequest(detail, media.quality?.id ?: 80, cid))
            }
        }
        DisposableEffect(resolver) {
            ui.requestCompatibility = {
                scope.launch {
                    val url = resolver.resolve()
                    if (url == null) context.showToast("播放失败，请尝试切换清晰度")
                    else {
                        ui.compatibilityUrl = url
                        ui.usingFallback.value = true
                        context.showToast("当前清晰度播放失败，已切换到兼容画质")
                    }
                }
            }
            onDispose {
                ui.requestCompatibility = null
                ui.compatibilityUrl = null
            }
        }
        val cast: () -> Unit = {
            scope.launch {
                val url = resolver.resolve()
                if (url == null) context.showToast("未获取到可投屏的音视频地址")
                else CastRequestState.request(url)
            }
        }
        cast
    }
