package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalDensity
import com.aritxonly.teakui.chrome.TeakMotion

@Composable
internal fun rememberCommentThreadProgress(visible: Boolean, animationsEnabled: Boolean = TeakMotion.enabled): State<Float> =
    animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = if (!animationsEnabled) snap() else if (visible) {
            tween(288, easing = CubicBezierEasing(0.22f, 0.56f, 0.28f, 1f))
        } else {
            tween(248, easing = CubicBezierEasing(0.38f, 0f, 0.34f, 1f))
        },
        label = "commentThreadProgress",
    )

/** 展开窗口继续跟随播放器底边。 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun CommentThreadSheet(
    input: CommentThreadInput, viewport: CommentThreadViewport, navigation: CommentThreadNavigation,
    runtime: CommentPageRuntime,
    /** 和主评论区同一套左右留白：视频详情是平铺列表（4dp），其它入口 12dp。 */
    flatList: Boolean = false,
    animationsEnabled: Boolean = true,
    fullscreenProgress: State<Float>? = null,
) {
    val thread = rememberCommentThreadRuntime(input)
    DisposableEffect(runtime, thread.controller) {
        runtime.threadController = thread.controller
        onDispose { if (runtime.threadController === thread.controller) runtime.threadController = null }
    }
    val state by key(thread.controller) { thread.controller.state.collectAsState() }
    val page = LocalVideoPageState.current
    val navBottom = rememberNavigationBarBottom()
    // 只有输入法真的占了高度才算「键盘弹起」：部分 ROM/模拟器会报 isImeVisible=true 但 inset 为 0，
    // 这时若按键盘态去掉导航栏留白，输入框会压到导航栏底下（楼中楼改成页内覆盖层后尤其明显）。
    val imeVisible = WindowInsets.isImeVisible &&
        WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val overlayHost = LocalCommentThreadOverlayHost.current
    val mount = remember { CommentThreadMountStateHolder() }
    LaunchedEffect(Unit) { mount.mounted = true }
    val progress = (fullscreenProgress ?: rememberCommentThreadProgress(input.visible && mount.mounted, animationsEnabled)).value
    // 让玻璃采样层保持到楼中楼完全移出可见区域。
    SideEffect {
        page.commentThreadVisible = input.visible || progress > 0.005f
        overlayHost?.backdropProgress = progress
    }
    DisposableEffect(page, overlayHost) {
        onDispose {
            page.commentThreadVisible = false
            overlayHost?.backdropProgress = 0f
        }
    }
    if (!input.visible && progress <= 0.005f) return
    val connection = rememberCommentThreadCollapseConnection(page)
    val allReplies = remember(input.replies, input.sortHot, state.extra, state.deleted) {
        mergeThreadReplies(orderThreadReplies(input.replies, input.sortHot), state.extra, state.deleted)
    }
    CommentThreadEffects(thread, input, viewport, allReplies, state.latestLocalRpid, state.localRevision, navigation)
    // 展开页里的根评论、回复行共用同一个高亮目标；定位失败时也能退化到根评论。
    androidx.compose.runtime.CompositionLocalProvider(
        LocalCommentParticles provides runtime.menu.particle,
        LocalCommentFlashTarget provides CommentFlashTarget(
            thread.transient.flashRpid, thread.transient.flashSeq,
        ),
    ) {
        CommentThreadDialog(
            runtime = runtime,
            content = ThreadSheetContent(input.comment, allReplies, state.extra.size, input.loading, input.end,
                input.sortHot),
            layout = ThreadSheetLayout(progress, viewport.minTopPx, viewport.playerBottomDp, viewport.paneWidth,
                imeVisible, navBottom, flatList),
            transient = thread.transient, listState = thread.listState, playerCollapseConnection = connection,
            callbacks = ThreadSheetCallbacks({
                thread.transient.consumedFocusRpid = 0L
                navigation.onDismiss()
            }, navigation.onToggleSort, thread::toggleLike),
            animationsEnabled = animationsEnabled,
        )
    }
}
