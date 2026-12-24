package com.aritxonly.bdfun.ui

import androidx.compose.runtime.*

/**
 * 楼中楼窗口的瞬时编辑/高亮状态。
 *
 * 输入框与草稿已统一到主评论区的输入栏（`page.replyTarget` + 页面 composer），
 * 这里只保留楼中楼自己的高亮与菜单无关的展示状态。
 */
internal class CommentThreadPresentationStateHolder {
    var flashRpid by mutableLongStateOf(0L)
    /** 高亮序号；同一条回复再次定位/发送时也要重新闪灰。 */
    var flashSeq by mutableIntStateOf(0)
    var consumedFocusRpid by mutableLongStateOf(0L)
}

internal class CommentThreadMountStateHolder { var mounted by mutableStateOf(false) }
