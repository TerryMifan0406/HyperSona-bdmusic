package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.comment.EmoteItem
import com.aritxonly.teakui.navigation.TeakChip
import com.aritxonly.teakui.navigation.TeakSlidingChipRow

@Composable
internal fun EmojiPackageTabs(packages: Map<Int, List<EmoteItem>>, selected: Int?, chipBackground: Color? = null,
    onSelect: (Int) -> Unit) {
    val chips = remember(packages) {
        packages.entries.mapIndexed { index, (id, items) ->
            TeakChip(id, items.first().packageName.ifBlank { "表情 ${index + 1}" })
        }
    }
    TeakSlidingChipRow(
        chips = chips,
        selectedKey = selected ?: 0,
        onSelect = { onSelect(it.key as Int) },
        contentStartPadding = 10.dp,
        verticalPadding = 4.dp,
        elasticTravel = true,
        chipBackgroundColor = chipBackground,
    )
}
