package com.aritxonly.bdfun

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.ui.BackgroundPlayDisc
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.systemMaterial
import com.aritxonly.teakui.material.TeakGlassIconButton
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.AdaptiveDockItem

internal val MainWideNavigationEdgePadding = 20.dp

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainWideNavigation(
    settings: SettingsBindings, tabItems: List<AdaptiveDockItem>, selectedKey: String,
    onBarItem: (AdaptiveDockItem) -> Unit, onBarDrag: (AdaptiveDockItem) -> Unit,
    visual: MainBottomNavigationVisual,
    onSearch: () -> Unit, onOpenVideo: (VideoItem) -> Unit,
    miniPlayerVisible: Boolean = false,
) {
    // B 站布局：唱片直接占右下角搜索键的位置，底部不再有搜索键（搜索走顶部搜索框）。
    // HyperOS 4：搜索键保留，唱片压在它上面。
    val discReplacesSearch = visual.discWide && settings.interfaceStyle == 0
    val discAboveSearch = visual.discWide && settings.interfaceStyle == 2
    Row(
        modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
            .padding(MainWideNavigationEdgePadding)
            .graphicsLayer { alpha = visual.tabBarAlpha }.blockTouches(visual.tabBarCovered),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.aritxonly.teakui.LocalAdaptiveDockHeight provides TeakFloatingTabBarDefaults.CurrentHeight,
        ) {
            com.aritxonly.teakui.AdaptiveDock(tabItems, selectedKey,
                { key -> tabItems.firstOrNull { it.key == key }?.let(onBarItem) },
                onDragSelect = { key -> tabItems.firstOrNull { it.key == key }?.let(onBarDrag) },
                modifier = Modifier.widthIn(max = TeakFloatingTabBarDefaults.MaximumWidth)
                    .homePortraitHold(tabItems.size, enabled = !visual.tabBarCovered),
                selectedColor = visual.barSelectedColor)
        }
        if (miniPlayerVisible) {
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                MusicMiniPlayer(
                    Modifier.fillMaxWidth().height(TeakFloatingTabBarDefaults.CurrentHeight),
                )
            }
            Spacer(Modifier.width(12.dp))
        } else {
            Spacer(Modifier.weight(1f))
        }
        Box(contentAlignment = Alignment.Center) {
            // B 站布局宽屏不保留底部搜索键（搜索只走顶部搜索框），这个位置留给唱片；
            // 没有唱片播放时也保持空位，不再把搜索键塞回来。
            val searchAlpha = if (discReplacesSearch) 0f else 1f
            TeakGlassIconButton(
                onClick = onSearch,
                size = TeakFloatingTabBarDefaults.CurrentHeight,
                modifier = Modifier.graphicsLayer { alpha = searchAlpha }.systemMaterial(interactive = true),
            ) {
                androidx.compose.material3.Icon(teakIcons.Search, contentDescription = "搜索",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(TeakFloatingTabBarDefaults.DetachedIconSize))
            }
            if (visual.discWide) {
                val liftAboveSearch = if (discAboveSearch) {
                    TeakFloatingTabBarDefaults.Height + 8.dp
                } else {
                    0.dp
                }
                BackgroundPlayDisc(
                    settings = settings, dependencies = AppGraph.discDependencies,
                    modifier = Modifier.graphicsLayer {
                        alpha = visual.discSlot
                        translationX = (1f - visual.discSlot) * 70.dp.toPx()
                        translationY = -liftAboveSearch.toPx()
                    },
                    size = TeakFloatingTabBarDefaults.Height,
                ) { onOpenVideo(it) }
            }
        }
    }
}
