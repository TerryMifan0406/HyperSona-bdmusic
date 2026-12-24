package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.TeakMotion
import com.aritxonly.teakui.chrome.TeakListDivider

@Composable
internal fun CommentThreadList(render: CommentThreadRender) {
    val content = render.content
    val allReplies = content.allReplies
    val end = content.end
    val loading = content.loading
    val callbacks = render.callbacks
    val runtime = render.runtime
    val listState = render.listState
    val playerCollapseConnection = render.connection
    val headerHeight = 46.dp
    val fullscreen = LocalFullscreenCommentPanel.current
    val horizontalPadding = commentListHorizontalPadding(render.layout.flatList)
    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .then(if (fullscreen) Modifier.padding(top = headerHeight) else Modifier)
            .nestedScroll(playerCollapseConnection),
        contentPadding = PaddingValues(
            start = horizontalPadding,
            end = horizontalPadding,
            top = if (fullscreen) 8.dp else headerHeight + 8.dp,
            // 输入框统一用主评论区那个、画在楼中楼之上：列表尾部必须始终给它让位。
            bottom = 88.dp,
        ),
    ) {
        item(key = "thread-op") {
            CommentThreadParentCard(content.comment, content.comment, runtime, callbacks)
        }

        item(key = "thread-head") {
            CommentThreadSortRow(content, callbacks.onToggleSort, flatList = render.layout.flatList)
        }

        itemsIndexed(allReplies, key = { _, r -> r.rpid }) { index, reply ->
            val placement = if (TeakMotion.enabled) Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null)
                else Modifier
            Column(placement) {
                CommentThreadReplyCard(reply, content.comment, runtime, callbacks)
                if (render.layout.flatList && index < allReplies.lastIndex) {
                    TeakListDivider(Modifier.fillMaxWidth(), horizontalInset = 12.dp)
                }
            }
        }

        if (loading) {
            item(key = "thread-loading") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    TeakLoading(size = 34.dp)
                }
            }
        }
    }
}
