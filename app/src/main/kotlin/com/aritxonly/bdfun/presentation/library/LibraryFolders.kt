package com.aritxonly.bdfun.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.library.FavoriteFolder
import com.aritxonly.bdfun.feature.library.application.*
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 网格内容边距：标签行要抵消它，才能铺到屏幕左右边缘。 */
private val LibraryGridInset = 12.dp

/**
 * 收藏夹标签：和直播分区同一套 [TeakSlidingChipRow]——胶囊彼此分开，
 * 选中底色用弹簧在它们之间滑动，不再是点谁谁瞬间变色。
 */
@Composable
internal fun LibraryFolderBar(
    folders: List<FavoriteFolder>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
) {
    val selectedId = folders.getOrNull(selectedIndex)?.id
    // 稳定 chips 列表，避免每次重组都让 TeakSlidingChipRow 重新量文字。
    val chips = remember(folders) { folders.map { TeakChip(it.id, "${it.title} ${it.count}") } }
    LibraryChipRow(
        selectedKey = selectedId,
        onSelect = { chip ->
            folders.indexOfFirst { it.id == chip.key }.takeIf { it >= 0 }?.let(onSelect)
        },
        chips = chips,
    )
}

/** 历史页分类胶囊：与收藏夹胶囊同一套滑动指示器，只负责筛选当前已加载的历史条目。 */
@Composable
internal fun LibraryHistoryCategoryBar(
    selected: HistoryCategory,
    onSelect: (HistoryCategory) -> Unit,
) {
    val categories = HistoryCategory.entries
    val chips = remember { categories.map { TeakChip(it.name, it.label) } }
    LibraryChipRow(
        selectedKey = selected.name,
        onSelect = { chip -> categories.firstOrNull { it.name == chip.key }?.let(onSelect) },
        chips = chips,
    )
}

/**
 * 分类标签行：滚动/裁切区域左右各多出网格的 12dp，直接铺到屏幕边缘；
 * 起点用「两倍内容边距」把这段偏移补回来，所以第一枚标签仍停在原来的位置，
 * 只是右侧不再被截在内容区里。
 *
 * 以前用 `bleed = 12.dp` 让组件自己偏移，但那个偏移只把容器整体挪走，
 * 右边界还是停在内容区（比屏幕少 12dp），最后一枚胶囊就被截在那儿。
 */
@Composable
private fun LibraryChipRow(
    chips: List<TeakChip>,
    selectedKey: Any?,
    onSelect: (TeakChip) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val fullWidth = maxWidth + LibraryGridInset * 2
        TeakSlidingChipRow(
            elasticTravel = true,
            chips = chips,
            selectedKey = selectedKey,
            onSelect = onSelect,
            bleed = 0.dp,
            // 容器整体左移了 12dp，起点再补 24dp：净位移 12dp，和原来的首枚标签位置一致。
            contentStartPadding = LibraryGridInset * 2,
            verticalPadding = 6.dp,
            modifier = Modifier.offset(x = -LibraryGridInset).requiredWidth(fullWidth),
        )
    }
}
