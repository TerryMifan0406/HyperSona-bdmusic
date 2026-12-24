package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.openInAppWebPage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.video.RecommendationReason
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.navigation.TeakMorphMenuItem
import kotlinx.coroutines.launch

/**
 * 视频页「相关推荐」的更多菜单：和首页推荐完全同步（BV、稍后再看、不感兴趣、拉黑）。
 *
 * 相关推荐没有 feed 的 dislikeReasons，这里按首页对非 App 推荐的兜底口径提交 reason 1；
 * 拉黑复用评论内容仓储的黑名单接口，和首页「拉黑 UP」同一条路径。
 */
@Composable
internal fun rememberRelatedVideoMorphItems(): (VideoItem) -> List<TeakMorphMenuItem> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return remember(context, scope) {
        { video ->
            listOf(
                TeakMorphMenuItem(text = video.bvid) {
                    val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
                    clipboard?.setPrimaryClip(android.content.ClipData.newPlainText("BV 号", video.bvid))
                    toast(context, "已复制 BV 号")
                },
                TeakMorphMenuItem(text = "添加至稍后再看") {
                    scope.launch {
                        val result = AppGraph.videoActions.watchLater(video.aid)
                        toast(context, if (result is Outcome.Failure) "添加失败，请稍后重试" else "已添加至稍后再看")
                    }
                },
                TeakMorphMenuItem(text = "不感兴趣", danger = true) {
                    scope.launch {
                        val result = AppGraph.recommendationActions.dislike(video, RecommendationReason(1, ""))
                        toast(context, if (result is Outcome.Failure) "操作失败，请重试" else "将为您减少相关推荐")
                    }
                },
                TeakMorphMenuItem(
                    text = "拉黑 ${video.ownerName}",
                    enabled = video.ownerMid > 0L,
                    danger = true,
                ) {
                    scope.launch {
                        val result = AppGraph.blockUser(video.ownerMid)
                        toast(context, if (result is Outcome.Failure) "拉黑失败，请稍后重试" else "已拉黑 ${video.ownerName}")
                    }
                },
                TeakMorphMenuItem(text = "举报", enabled = video.aid > 0, danger = true) {
                    openVideoReport(context, video.aid)
                },
            )
        }
    }
}

internal fun openVideoReport(context: android.content.Context, aid: Long) {
    if (aid <= 0) return
    runCatching {
        openInAppWebPage(context, "https://www.bilibili.com/appeal/?avid=$aid")
    }.onFailure { toast(context, "无法打开举报页面") }
}

private fun toast(context: android.content.Context, message: String) {
    android.widget.Toast.makeText(context, message, android.widget.Toast.LENGTH_SHORT).show()
}
