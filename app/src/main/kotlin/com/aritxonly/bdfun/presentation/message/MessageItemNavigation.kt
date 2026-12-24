package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.navigateToVideoAtComment
import com.aritxonly.bdfun.navigateToFeed
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.common.messageOr
import com.aritxonly.bdfun.core.model.message.MessageItem
import kotlinx.coroutines.launch
import com.aritxonly.bdfun.feature.message.application.MessageOpenTarget
import com.aritxonly.bdfun.feature.message.application.messageOpenTarget
import com.aritxonly.bdfun.feature.message.application.normalizeMessageLink

internal fun openMessageItem(
    item: MessageItem, kind: MessageFeedKind,
    controller: com.aritxonly.bdfun.feature.message.application.MessageFeedStateHolder,
    scope: kotlinx.coroutines.CoroutineScope, context: android.content.Context,
) {
    com.aritxonly.bdfun.data.LogCollector.record(
        "MSGOPEN",
        "id=${item.id} business=${item.businessId} aid=${item.aid} bvid=${item.bvid} " +
            "root=${item.rootRpid} target=${item.targetRpid} source=${item.sourceRpid} " +
            "uri=${item.nativeUri} kind=$kind",
    )
    val resolved = normalizeMessageLink(item)
    val target = messageOpenTarget(resolved, kind)
    if (target is MessageOpenTarget.Feed) {
        val dynamicId = target.id
        if (dynamicId == null && target.albumId == null) {
            context.showToast("这条消息未提供可打开的动态链接")
            return
        }
        scope.launch {
            try {
                val dynamic = when (val result = controller.dynamic(dynamicId, target.albumId)) {
                    is Outcome.Success -> result.value ?: error("动态已删除或暂不可用")
                    is Outcome.Failure -> error(result.error.messageOr("动态加载失败"))
                }
                navigateToFeed(context, dynamic, commentRoot = target.rootRpid, commentTarget = target.targetRpid)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e }
            catch (e: Exception) { context.showToast(e.message ?: "动态加载失败") }
        }
        return
    }
    if (target == MessageOpenTarget.MissingVideo) {
        context.showToast("这条消息没有可打开的视频")
        return
    }
    target as MessageOpenTarget.Video
    navigateToVideoAtComment(
        context = context,
        aid = resolved.aid,
        bvid = resolved.bvid,
        title = item.title,
        rootRpid = target.rootRpid,
        targetRpid = target.targetRpid,
        seekMs = item.seekMs,
    )
}
