package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable

@Composable
internal fun CommentThreadSortRow(
    content: ThreadSheetContent,
    onToggleSort: () -> Unit,
    flatList: Boolean = false,
) {
    CommentSortRow(
        total = content.comment.replyCount + content.extraCount,
        sortHot = content.sortHot,
        onSort = onToggleSort,
        flatList = flatList,
    )
}
