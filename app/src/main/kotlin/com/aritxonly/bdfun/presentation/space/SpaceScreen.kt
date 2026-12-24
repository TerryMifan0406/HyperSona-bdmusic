package com.aritxonly.bdfun

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
internal fun SpaceScreen(
    runtime: SpaceScreenRuntime,
    onTitleChange: (String) -> Unit, onBarBlurFractionChange: (Float) -> Unit,
    onBannerDarkChange: (Boolean) -> Unit, chrome: SpaceChromeState,
    dynamicMenu: SpaceDynamicMenuState,
) {
    val context = LocalContext.current
    val content = runtime.content
    val contentActions = SpaceContentActions(runtime, context)
    SpaceContentEffects(runtime, contentActions, onTitleChange, onBannerDarkChange)
    val scroll = rememberSpaceScrollContext(content)
    val scrollActions = SpaceScrollActions(content, scroll, runtime.scope)
    val progress = SpaceScrollProgress(rememberSpaceBarBlur(scroll), rememberSpaceTabAnchor(scroll))
    SpaceScrollMaterialEffects(scroll, progress, onBarBlurFractionChange)
    SpaceChromeBinding(content, scroll, progress, chrome, scrollActions)
    SpacePaginationEffects(runtime, scroll, contentActions)
    SpacePagerSyncEffects(content, scroll, scrollActions)
    val actions = SpaceScreenActions(context, scrollActions::selectTab, contentActions::loadCollection,
        contentActions::loadArticles, contentActions::playAll, contentActions::videoOrder, contentActions::follow,
        scrollActions::applyPageDrag, contentActions::like, contentActions::likeSearched,
        SpaceFeedMenuActions(dynamicMenu::open, dynamicMenu::longPress, contentActions::report))
    SpaceScreenBody(content, scroll.layout, actions)
}
