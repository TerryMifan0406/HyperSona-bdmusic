package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.BdFunContainerRadius
import com.aritxonly.bdfun.feature.settings.presentation.designThemeMode
import com.aritxonly.bdfun.navigateToVideo
import com.aritxonly.bdfun.PageBottomShade
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.appMaterialColors
import com.aritxonly.bdfun.feature.settings.presentation.SettingsBindings
import com.aritxonly.bdfun.hyperDarkColors
import com.aritxonly.bdfun.hyperLightColors
import com.aritxonly.teakui.chrome.TeakPageChrome
import com.aritxonly.teakui.chrome.TeakRootPage
import com.aritxonly.teakui.chrome.TeakRootBar
import com.aritxonly.teakui.chrome.TeakRootBarSlots
import com.aritxonly.teakui.chrome.TeakRootTransition
import com.aritxonly.teakui.chrome.TeakRootOverlays
import com.aritxonly.teakui.chrome.TeakPageScrollState
import com.aritxonly.teakui.navigation.TeakFloatingTabBarDefaults
import com.aritxonly.teakui.TeakUITheme

/**
 * 独立 Activity 的统一外壳：主题 + 玻璃页面 chrome（顶栏 / 返回键 / backdrop）。
 *
 * 页面 chrome 本体已抽到 `TeakUI` 的 [TeakRootPage]，
 * 这里只负责把 App 的主题、色板和字号注入进去。
 *
 * [backRevealed] 传 null 表示跟随页面滚动；视频页传 false（纯箭头）。
 */
@Composable
internal fun TeakActivityScaffold(
    settings: SettingsBindings, onBack: () -> Unit,
    options: ActivityPageOptions = ActivityPageOptions(),
    disc: ActivityDiscOptions = ActivityDiscOptions(),
    slots: ActivityPageSlots = ActivityPageSlots(), pageState: TeakPageScrollState? = null,
    content: @Composable () -> Unit,
) {
    val backRevealed = options.backRevealed
    val showBackButton = options.showBackButton
    val title = options.title
    val limitContentWidth = options.limitContentWidth
    val showTopBar = options.showTopBar
    val showScrollTop = options.showScrollTop
    val titleAlwaysVisible = options.titleAlwaysVisible
    val barBlurFraction = options.barBlurFraction
    val topBarGlyphColor = options.topBarGlyphColor
    val contentUnderlayProgress = options.underlay.progress
    val contentUnderlayAlpha = options.underlay.alpha
    val contentUnderlayBlur = options.underlay.blur
    val topBarAlpha = options.underlay.topBarAlpha
    val searchTitle = options.underlay.searchTitle
    val showBackgroundDisc = disc.showBackgroundDisc
    val discLift = disc.discLift
    val discEndPadding = disc.discEndPadding
    val topBarLeading = slots.topBarLeading
    val topBarCenter = slots.topBarCenter
    val topBarActions = slots.topBarActions
    val overlay = slots.overlay
    val topOverlay = slots.topOverlay
    val menuOverlay = slots.menuOverlay
    // 唱片抬到页面底部控件上方时，占用的就是「回到顶部」那一格。
    val discLifted = showBackgroundDisc && discLift > 0.dp && settings.showDiscAfterVideo &&
        settings.exitVideoControl == 1 && BackgroundPlayback.active &&
        !com.aritxonly.teakui.chrome.isWideFoldTopBar()
    PageChromeScope {
    TeakBareTheme(settings) { _, materialColors ->
        TeakRootPage(
            bar = TeakRootBar(
                title = title, onBack = onBack, show = showTopBar, showBack = showBackButton,
                backRevealed = backRevealed, titleAlwaysVisible = titleAlwaysVisible,
                blurFraction = barBlurFraction, materialProgress = options.topBarMaterialProgress,
                glyphColor = topBarGlyphColor, slots = TeakRootBarSlots(
                    leading = topBarLeading, center = topBarCenter, actions = topBarActions,
                ),
            ),
            transition = TeakRootTransition(
                progress = contentUnderlayProgress, alpha = contentUnderlayAlpha, blur = contentUnderlayBlur,
                topBarAlpha = topBarAlpha, searchTitle = searchTitle,
                searchTitleProgress = options.underlay.searchTitleProgress,
            ),
            overlays = TeakRootOverlays(
                content = {
                    if (slots.bottomShade) PageBottomShade(settings)
                    // 唱片抬到页面底部控件上方时会和「回到顶部」抢同一块位置；
                    // 统一把按钮顶到唱片之上，而不是把唱片翻到左下角。
                    if (showScrollTop) ScrollTopButton(
                        settings,
                        bottomObstruction = if (discLifted) discLift + DiscSize else 0.dp,
                    )
                    overlay()
                    BackgroundDiscOverlay(settings, showBackgroundDisc, discLift, discEndPadding)
                },
                menu = {
                    menuOverlay()
                    if (!options.customMorphMenuHost) com.aritxonly.teakui.navigation.LocalTeakMorphMenu.current?.let {
                        com.aritxonly.teakui.navigation.TeakMorphMenuOverlay(it)
                    }
                },
                top = topOverlay,
            ),
            pageState = pageState ?: com.aritxonly.teakui.chrome.rememberTeakPageScrollState(),
            backgroundColor = materialColors.background,
            contentModifier = Modifier.background(materialColors.background).smartRefresh(settings.smartRefresh),
            limitContentWidth = limitContentWidth,
            content = content,
        )
    }
    }
}

/**
 * 后台播放时，除了播放器页，其他任意页面也保留一张唱片。
 * 位置和首页完全同一份计算；页面有底部控件需要抬升时同理。
 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.BackgroundDiscOverlay(
    settings: SettingsBindings,
    showBackgroundDisc: Boolean,
    discLift: androidx.compose.ui.unit.Dp,
    discEndPadding: androidx.compose.ui.unit.Dp?,
) {
    // 播放控件选「画中画」时由系统小窗接管，不再多停一张唱片。
    if (com.aritxonly.teakui.chrome.isWideFoldTopBar() || !showBackgroundDisc ||
        !settings.showDiscAfterVideo || settings.exitVideoControl != 1 || !BackgroundPlayback.active
    ) return
    val context = LocalContext.current
    val discPlacement = rememberDiscPlacement(settings, stackedInSearch = false)
    val endPadding = discEndPadding ?: discPlacement.endPadding
    BackgroundPlayDisc(
        settings = settings, dependencies = com.aritxonly.bdfun.AppGraph.discDependencies,
        modifier = Modifier
            .align(Alignment.BottomEnd)
            .navigationBarsPadding()
            .padding(end = endPadding)
            .graphicsLayer {
                // 外壳自带 8dp 透明留白，下移后视觉底边和首页一致。
                translationY = discPlacement.bottomOffset.toPx() - discLift.toPx()
            },
        size = discPlacement.size,
    ) { video ->
        navigateToVideo(context, video)
    }
}

/**
 * 只注入主题、不套页面 chrome 的外壳。
 * 开始页 / 引导页要整屏铺自己的背景和顶栏，用这个。
 */
@Composable
fun TeakBareTheme(
    settings: SettingsBindings,
    content: @Composable (dark: Boolean, materialColors: androidx.compose.material3.ColorScheme) -> Unit,
) {
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.darkMode) {
        1 -> false
        2 -> true
        else -> systemDark
    }
    val lightColors = remember(settings.colorStyle) { hyperLightColors() }
    val darkColors = remember(settings.colorStyle) { hyperDarkColors() }
    val materialColors = appMaterialColors(dark)
    androidx.compose.runtime.SideEffect {
        com.aritxonly.teakui.theme.TeakUiStyle.style = settings.interfaceStyle
    }
    TeakUITheme(
        mode = settings.designThemeMode,
        cornerRadius = BdFunContainerRadius,
        dark = dark,
        lightColors = lightColors,
        darkColors = darkColors,
        materialColors = materialColors,
        blurEnabled = settings.blurEnabled,
        refractionEnabled = settings.refractionEnabled,
        fontScale = settings.fontScale,
        hapticsEnabled = settings.vibrationEnabled,
            predictiveBackEnabled = settings.predictiveBackEnabled,
    ) {
        androidx.compose.runtime.CompositionLocalProvider(
            com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings provides settings,
            LocalRichTextDependencies provides com.aritxonly.bdfun.AppGraph.richTextDependencies,
        ) { content(dark, androidx.compose.material3.MaterialTheme.colorScheme) }
    }
}
