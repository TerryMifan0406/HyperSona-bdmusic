package com.aritxonly.bdfun.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.state.ToggleableState
import com.aritxonly.teakui.settings.TeakCheckbox
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.cache.CacheStatus
import com.aritxonly.bdfun.core.model.cache.CachedVideo
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.navigation.LocalTeakMorphMenu
import com.aritxonly.teakui.navigation.TeakMorphMenuItem
import com.aritxonly.teakui.navigation.TeakMorphMenuState


@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CacheRow(
    entry: CachedVideo,
    selection: Boolean?,
    onSelect: () -> Unit,
    video: VideoItem,
    modifier: Modifier,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    val completed = entry.status == CacheStatus.Completed
    val menu = LocalTeakMorphMenu.current
    val anchor = remember(entry.id) { TeakMorphMenuState() }
    val pressAnchor = remember(entry.id) { TeakMorphMenuState() }
    val view = LocalView.current
    val bounds = remember(view) { CardBoundsHolder(view) }
    val press = remember(entry.id) { CardPressPoint() }
    val menuItems = listOf(TeakMorphMenuItem("删除", danger = true, onClick = onDelete))
    val onLongPress: (() -> Unit)? = if (selection == null && menu != null) {
        {
            val point = bounds.value.topLeft + press.value
            menu.show(pressAnchor, menuItems, onDismiss = {}, showAnchorCopy = false, point = point)
        }
    } else null
    Row(
        modifier = modifier
            .fillMaxWidth()
            .onPlaced(bounds::attach)
            .reuseMediaCardLayer(enabled = completed)
            .then(if (onLongPress == null) Modifier else Modifier.pointerInput(entry.id) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                    press.value = down.position
                }
            })
            .combinedClickable(
                interactionSource = null,
                indication = null,
                enabled = completed || selection != null || onLongPress != null,
                onClick = { if (selection != null) onSelect() else if (completed) onOpen() },
                onLongClick = onLongPress,
            )
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        SearchVideoCover(video, 150.dp, (150 * 9f / 16f).dp)
        Spacer(Modifier.width(10.dp))
        CacheRowContent(entry)
        if (selection != null) {
            TeakCheckbox(state = if (selection) ToggleableState.On else ToggleableState.Off, onClick = null, modifier = Modifier.align(Alignment.CenterVertically).padding(start = 8.dp))
        } else VideoCardMoreButton(
            onClick = {},
            modifier = Modifier.align(Alignment.Bottom).padding(start = 2.dp),
            morphState = anchor,
            morphAutoOpen = false,
            onMorphTrigger = { menu?.show(anchor, menuItems, onDismiss = {}) },
        )
    }
}
