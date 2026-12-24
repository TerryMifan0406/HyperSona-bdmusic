package com.aritxonly.bdfun.ui

import androidx.compose.runtime.*
import com.aritxonly.bdfun.core.model.comment.CommentItem
import com.aritxonly.bdfun.feature.comment.application.CommentThreadStateHolder

/** 菜单、展开动画与短暂高亮跟随原评论组合的生命周期。 */
internal class CommentPagePresentationStateHolder {
    var consumedFocusKey by mutableStateOf("")
    var highlightRpid by mutableStateOf(0L)
    /** 高亮序号；同一条评论再次定位时也要重新闪烁。 */
    var flashSeq by mutableIntStateOf(0)
    var replySheetTarget by mutableStateOf<CommentItem?>(null)
    var replySheetVisible by mutableStateOf(false)
    var replySheetFocusRpid by mutableStateOf(0L)
    var threadController: CommentThreadStateHolder? = null

    /**
     * 主评论区「折叠回复」的总开关：默认展开，保持原来的浏览习惯。
     * 折叠后每条一级评论保留进入楼中楼的入口。
     */
    var repliesCollapsed by mutableStateOf(false)
        private set

    fun allRepliesCollapsed(): Boolean = repliesCollapsed

    fun toggleAllReplies() {
        repliesCollapsed = !repliesCollapsed
    }
}
