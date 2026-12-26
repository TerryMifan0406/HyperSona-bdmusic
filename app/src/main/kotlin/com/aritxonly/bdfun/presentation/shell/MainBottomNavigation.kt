package com.aritxonly.bdfun


import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.size
import com.aritxonly.teakui.AdaptiveDockItem
import com.aritxonly.teakui.theme.TeakUiStyle
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.teakui.interaction.blockTouches

@Composable
internal fun androidx.compose.foundation.layout.BoxScope.MainBottomNavigation(
    settings: SettingsBindings, dark: Boolean, wideNavigation: Boolean, searchVisible: Boolean,
    tabItems: List<AdaptiveDockItem>, selectedKey: String,
    onBarItem: (AdaptiveDockItem) -> Unit, onBarDrag: (AdaptiveDockItem) -> Unit,
    onSearch: () -> Unit, onOpenVideo: (VideoItem) -> Unit,
    onBottomSearch: () -> Unit,
    miniPlayerVisible: Boolean = false,
) {
    val visual = rememberMainBottomNavigationVisual(settings, dark, wideNavigation, searchVisible, tabItems.size)
    if (visual.tabBarAlpha > 0.01f) {
        MainBottomNavigationShade(settings, wideNavigation, visual.tabBarAlpha)
        if (wideNavigation) {
            if (TeakUiStyle.current.layout.edgeNavigation) {
                // 经典样式在宽屏上也保持贴边底栏，不用悬浮胶囊和单独搜索钮。
                ClassicTabBar(
                    items = tabItems,
                    selectedKey = selectedKey,
                    onItemSelected = onBarItem,
                    selectedContentColor = visual.barSelectedColor,
                    showDivider = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .graphicsLayer { alpha = visual.tabBarAlpha }
                        .blockTouches(visual.tabBarCovered),
                )
            } else {
                MainWideNavigation(
                    settings, tabItems, selectedKey, onBarItem, onBarDrag, visual, onSearch, onOpenVideo,
                    miniPlayerVisible = miniPlayerVisible,
                )
            }
        } else if (TeakUiStyle.current.layout.edgeNavigation) {

            // 经典样式：底栏贴着屏幕底边，上方一条分割线，不做悬浮胶囊。
            ClassicTabBar(
                items = tabItems,
                selectedKey = selectedKey,
                onItemSelected = onBarItem,
                selectedContentColor = visual.barSelectedColor,
                showDivider = true,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer { alpha = visual.tabBarAlpha }
                    .blockTouches(visual.tabBarCovered),
            )
        } else {
            MainFloatingNavigation(settings, tabItems, selectedKey, onBarItem, onBarDrag, visual, onBottomSearch, onOpenVideo)
        }
        // HyperOS 4 窄屏把唱片叠进搜索键，不再额外占 bottom-end 的位置。
        // 宽屏的唱片由 MainWideNavigation 画在搜索键里/上面。
        val discStackedInSearch = settings.interfaceStyle == 2 && !wideNavigation && !TeakUiStyle.isClassic
        if (!visual.discWide && !discStackedInSearch && visual.discSlot > 0.01f) {
            MainNavigationDisc(settings, visual, onOpenVideo)
        }
    }
}
