package com.aritxonly.bdfun.ui

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.library.application.HistoryCategory
import kotlin.math.abs

@Composable
internal fun libraryTabSwipe(
    content: LibraryModeContent,
    layout: LibraryModeLayout,
    category: HistoryCategory,
    selectCategory: (HistoryCategory) -> Unit,
    selectFolder: (Int) -> Unit,
): Modifier {
    val tabsAvailable = when (layout.mode) {
        0 -> content.foldersReady && content.folders.size > 1
        1 -> true
        else -> false
    }
    if (!tabsAvailable || layout.showModeTabs || !layout.isActive || content.batchMode) return Modifier

    val onStep by rememberUpdatedState<(Int) -> Unit> { step ->
        if (layout.mode == 1) {
            HistoryCategory.entries.getOrNull(category.ordinal + step)?.let(selectCategory)
        } else {
            val index = content.folderIndex + step
            if (index in content.folders.indices) selectFolder(index)
        }
    }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return Modifier.pointerInput(layout.mode, rtl) {
        val threshold = 48.dp.toPx()
        var drag = 0f
        detectHorizontalDragGestures(
            onDragStart = { drag = 0f },
            onDragEnd = {
                if (abs(drag) >= threshold) onStep(if ((drag > 0) == rtl) 1 else -1)
            },
            onHorizontalDrag = { _, amount -> drag += amount },
        )
    }
}
