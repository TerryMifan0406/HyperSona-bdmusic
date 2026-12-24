package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.teakContainerShape
import com.aritxonly.teakui.theme.TeakUiStyle

import androidx.compose.material3.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.Velocity
import top.yukonga.miuix.kmp.utils.overScrollVertical
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.aritxonly.bdfun.core.model.settings.MineLayout
import com.aritxonly.bdfun.core.model.settings.MineSection
import com.aritxonly.bdfun.feature.mine.application.*
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch

@Composable
internal fun MineScreen(request: MineScreenRequest, navigation: MineNavigation, dependencies: MineDependencies,
    listState: androidx.compose.foundation.lazy.LazyListState) {
    val controller = remember(dependencies, request.profile?.mid, request.sessionRevision) { dependencies.createData(request.profile) }
    val preview = remember(controller) { dependencies.createPreview(request.profile) }
    val recent by dependencies.recent.collectAsState()
    val state by controller.state.collectAsState()
    val previews by preview.state.collectAsState()
    val layout by dependencies.layout.state.collectAsState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(controller, preview) { onDispose { controller.close(); preview.close() } }
    LaunchedEffect(controller) { controller.load() }
    LaunchedEffect(preview, layout.history, layout.favorites, layout.watchLater, lifecycle) {
        if (request.profile != null) lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            preview.load(layout)
            awaitCancellation()
        }
    }
    val scope = rememberCoroutineScope()
    MinePage(request, state.profile ?: request.profile, navigation, dependencies,
        layout, previews, recent.take(3), { kind -> scope.launch { preview.retry(kind) } }, listState)
}

@Composable
private fun MinePage(
    request: MineScreenRequest, shown: com.aritxonly.bdfun.core.model.user.UserProfile?,
    navigation: MineNavigation, dependencies: MineDependencies, layout: MineLayout,
    previews: MinePreviewUiState, recent: List<com.aritxonly.bdfun.core.model.user.SentRecord>, retry: (MinePreviewKind) -> Unit, listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val sections = layout.visibleSections(request.showSentHistory)
    val shape = TeakUiStyle.design.cardShape(teakContainerShape(22.dp))
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        // 避让放进可滚动内容，视口本身铺满窗口，才能滚入状态栏下的渐进模糊层。
        LazyColumn(Modifier.fillMaxSize().overScrollVertical().nestedScroll(MineTopBoundary),
            state = listState, overscrollEffect = null,
            contentPadding = if (wide) PaddingValues(start = 22.dp, top = statusBarTop + 25.dp, end = 22.dp, bottom = 110.dp)
                else PaddingValues(bottom = 110.dp),
            verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.itemSpacing(16.dp, 8.dp))) {
            if (request.profile == null && request.loggedIn && request.sessionLoading) {
                item { Text("正在加载账号资料…", Modifier.padding(24.dp), color = MiuixTheme.colorScheme.onBackgroundVariant) }
            } else if (request.profile == null) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        MineHero(null, navigation, wide)
                        if (wide) MineSettingsCard(navigation.onOpenSettings)
                    }
                }
                if (request.showSentHistory) item { MineContentInset { MineRecent(shape, emptyList(), navigation) } }

            } else if (shown != null) {
                if (wide) item {
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        Column(Modifier.weight(0.45f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            MineHero(shown, navigation, wide = true)
                            MineSettingsCard(navigation.onOpenSettings)
                        }
                        Column(Modifier.weight(0.55f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            sections.forEach { section ->
                                key(section) { MineSectionContent(section, navigation, dependencies, previews, recent, retry) }
                            }
                        }
                    }
                } else {
                    item { MineHero(shown, navigation) }
                    sections.forEach { section ->
                        item(key = section.key) {
                            MineContentInset { MineSectionContent(section, navigation, dependencies, previews, recent, retry) }
                        }
                    }
                }
            }
        }
    }
}

// 在列表消费后、外层 MIUIX 回弹前只截住顶部余量。向上拖动或惯性触底时保留全部余量。
internal object MineTopBoundary : NestedScrollConnection {
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        Offset(0f, available.y.coerceAtLeast(0f))

    override suspend fun onPostFling(consumed: Velocity, available: Velocity) =
        Velocity(0f, available.y.coerceAtLeast(0f))
}

@Composable
private fun MineSectionContent(
    section: MineSection, navigation: MineNavigation, dependencies: MineDependencies,
    previews: MinePreviewUiState, recent: List<com.aritxonly.bdfun.core.model.user.SentRecord>,
    retry: (MinePreviewKind) -> Unit,
) {
    val kind = when (section) {
        MineSection.Shortcuts -> return MineShortcuts(navigation)
        MineSection.Sent -> return MineRecent(TeakUiStyle.design.cardShape(teakContainerShape(22.dp)), recent, navigation)
        MineSection.History -> MinePreviewKind.History
        MineSection.Favorites -> MinePreviewKind.Favorites
        MineSection.WatchLater -> MinePreviewKind.WatchLater
    }
    MinePreviewCard(kind, previews[kind], navigation, dependencies.playbackQueue::set) { retry(kind) }
}

@Composable
private fun MineContentInset(content: @Composable () -> Unit) {
    val inset = TeakUiStyle.design.contentInset(14.dp)
    Box(Modifier.padding(horizontal = inset)) { content() }
}

@Composable
private fun MineShortcuts(navigation: MineNavigation) {
    val classic = TeakUiStyle.isClassic
    Column(verticalArrangement = Arrangement.spacedBy(TeakUiStyle.design.itemSpacing(12.dp, 6.dp))) {
        Text("常用功能", Modifier.padding(horizontal = if (classic) 16.dp else 7.dp), fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onBackgroundVariant)
        MineQuickActions(
            TeakUiStyle.design.cardShape(teakContainerShape(22.dp)),
            navigation,
        )
    }
}
