package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.feature.library.application.*
import com.aritxonly.teakui.chrome.TeakTopGlassButton
import com.aritxonly.teakui.chrome.teakGlassGlyphColor
import com.aritxonly.teakui.navigation.TeakBatchAction
import com.aritxonly.teakui.navigation.TeakBatchActionBar
import com.aritxonly.teakui.navigation.TeakMorphMenuAnchor
import com.aritxonly.teakui.navigation.TeakMorphMenuState
import com.aritxonly.teakui.TeakMenuItem

@Composable
fun LibraryTopActions(menuState: TeakMorphMenuState) {
    val LibraryPageBus = LocalPageChromeState.current

    com.aritxonly.teakui.chrome.TeakToolGroup {
        TeakTopGlassButton(onClick = { LibraryPageBus.requestSearch() }) {
            LibrarySearchGlyph()
        }
        // 省略号现在走 BiliPai 同款形变菜单：按钮被吸进玻璃，菜单从按钮位置长出来。
        TeakMorphMenuAnchor(menuState) { onClick ->
            TeakTopGlassButton(onClick = onClick) {
                LibraryThreeDotsGlyph()
            }
        }
    }
}

@Composable
fun LibraryMorphMenuContent(mode: Int, dismiss: (after: () -> Unit) -> Unit) {
    val LibraryPageBus = LocalPageChromeState.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var enabled by androidx.compose.runtime.remember(mode) { androidx.compose.runtime.mutableStateOf(libraryAutoContinue(context, mode)) }

    TeakMenuItem(
        text = "自动续播",
        selected = enabled,
        onClick = { dismiss { enabled = !enabled; setLibraryAutoContinue(context, mode, enabled) } },
    )

    TeakMenuItem(
        text = "回到顶部",
        onClick = { dismiss { LibraryPageBus.requestScrollTop() } },
    )
    TeakMenuItem(
        text = "批量管理",
        onClick = { dismiss { LibraryPageBus.requestBatch() } },
    )
}

@Composable
fun LibraryBatchOverlay() {
    val LibraryPageBus = LocalPageChromeState.current

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.BottomEnd,
    ) {
        TeakBatchActionBar(
            visible = LibraryPageBus.batchVisible,
            selectedCount = LibraryPageBus.batchCount,
            actions = buildList {
                // 全选只覆盖已加载的行，不再翻页，所以没有「加载中」这个中间态。
                add(TeakBatchAction("all", "全选"))
                add(
                    TeakBatchAction(
                        "delete",
                        "删除",
                        enabled = LibraryPageBus.batchCount > 0,
                        danger = true,
                    ),
                )
                if (LibraryPageBus.batchCanTransfer) {
                    add(
                        TeakBatchAction(
                            "move",
                            "移动到",
                            enabled = LibraryPageBus.batchCount > 0,
                        ),
                    )
                    add(
                        TeakBatchAction(
                            "copy",
                            "复制到",
                            enabled = LibraryPageBus.batchCount > 0,
                        ),
                    )
                }
                add(TeakBatchAction("cancel", "取消"))
            },
            onAction = { LibraryPageBus.sendBatchAction(it.key) },
            modifier = Modifier
                .navigationBarsPadding()
                .padding(end = 16.dp, bottom = 14.dp),
        )
    }
}

@Composable
internal fun LibrarySearchGlyph() {
    top.yukonga.miuix.kmp.basic.Icon(
        imageVector = teakIcons.Search,
        contentDescription = "搜索",
        tint = teakGlassGlyphColor(),
        modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize),
    )
}

@Composable
internal fun LibraryThreeDotsGlyph() {
    top.yukonga.miuix.kmp.basic.Icon(
        imageVector = teakIcons.More,
        contentDescription = "更多",
        tint = teakGlassGlyphColor(),
        modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize),
    )
}
