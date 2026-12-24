package com.aritxonly.bdfun.ui


import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.aritxonly.bdfun.ui.rememberOneTakeAnchor
import com.aritxonly.teakui.material.TeakGlassSurface
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import com.aritxonly.teakui.systemMaterial
import com.aritxonly.teakui.chrome.teakOriginChromeFeedback
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
internal fun androidx.compose.foundation.layout.RowScope.HomeSearchSurface(search: HomeTopBarSearch,
    actions: HomeTopBarActions, material: HomeTopBarMaterial) {
    val wide = material.wide
    val searchWidth = material.searchWidth
    val classic = material.classic
    val searchActive = search.active
    val origin = LocalTeakThemeMode.current == ThemeMode.Origin
    val searchInteraction = material.searchInteraction
    val onSearch = actions.onSearch
    val anchor = rememberOneTakeAnchor()
    val openSearch = actions.onOpenSearchWithAnchor?.let { open -> ({ open(anchor) }) } ?: onSearch
    val anchorModifier = if (!searchActive && actions.onOpenSearchWithAnchor != null) anchor.modifier else Modifier
    val recipe = material.recipe
    val backdrop = material.backdrop
    // 搜索框高度跟返回键玻璃圆面直径一致：返回键多大，胶囊就多高，并排时上下边对齐。
    val searchHeight = TeakChromeDefaults.currentTopBarButtonSize
    // 经典样式：搜索框是平面浅灰胶囊，不叠玻璃高光/阴影。
    if (classic) {
        androidx.compose.foundation.layout.Box(
            modifier = Modifier
                .then(if (wide) Modifier.width(searchWidth) else Modifier.weight(1f))
                .height(searchHeight)
                .then(anchorModifier)
                .background(MiuixTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f), Capsule())
                .then(
                    if (!searchActive) Modifier.teakOriginChromeFeedback().clickable(
                        interactionSource = searchInteraction,
                        indication = null,
                        onClick = openSearch,
                    ) else Modifier,
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            HomeSearchContents(search, actions, material)
        }
        return
    }
    TeakGlassSurface(
        modifier = Modifier
            .then(if (wide) Modifier.width(searchWidth) else Modifier.weight(1f))
            .height(searchHeight)
            .then(anchorModifier)
            .then(
                if (origin) Modifier.systemMaterial(interactive = true) else Modifier,
            )
            .then(
                if (!searchActive) Modifier.clickable(
                    interactionSource = searchInteraction,
                    indication = null,
                    onClick = openSearch,
                ) else Modifier,
            ),
        shape = Capsule(),
        neutralChrome = true,
        flatBackgroundAlpha = com.aritxonly.teakui.material.TeakGlassDefaults.flatBackgroundAlpha(),
        recipe = recipe,
        backdrop = backdrop,
        contentAlignment = Alignment.CenterStart,
    ) {
        HomeSearchContents(search, actions, material)
    }

}
