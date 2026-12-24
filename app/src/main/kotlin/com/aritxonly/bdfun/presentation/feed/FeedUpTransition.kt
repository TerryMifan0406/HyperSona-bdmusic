package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.feed.FeedItem
import com.aritxonly.bdfun.feature.feed.presentation.FeedState
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.interaction.blockTouches
import com.aritxonly.teakui.search.TeakSearchTransitionDefaults
import com.aritxonly.teakui.search.teakSearchUnderlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * 进入 UP 页的一套视觉参数与动作。
 *
 * 单独打包：主页面为它保留的组合期状态太多，直接铺在参数里会超过尺寸门槛，
 * 也让「转场」这件事只在一个地方解释。
 */
internal class FeedUpVisual(
    val upFocus: Boolean,
    val entryMid: Long?,
    val entrySequence: Int,
    /** 当前分类（all / video / pgc）：UP 页的卡片跟着它过滤。 */
    val tabKey: String,
    /** 0 → 1 的弹簧进度（搜索一镜到底同一条时间线）。 */
    val progress: () -> Float,
    /** UP 页从卡片原位升到顶栏的初始下移距离。 */
    val risePx: Float,
    /** 退让层要画的「切页前那一份列表」及其滚动位置。 */
    val underlayItems: List<FeedItem>,
    val underlayList: LazyStaggeredGridState,
    /** 动态页那张头像卡片用的环：固定停在「全部动态」，和 UP 页的动环是两份状态。 */
    val cardRing: FeedAvatarRingState,
    /** 顶部下拉退出手势：跟手倒放同一套一镜到底。 */
    val pull: FeedUpPullController,
    val enterUp: (Long) -> Unit,
    val exitUp: () -> Unit,
)

/**
 * UP 页顶部下拉退出的手势状态。
 *
 * 进度只有一条：1 = UP 页完整在场，0 = 完全回到动态页。
 * 拖动时直接按位移写进度，松手再决定补完退场还是弹回；
 * 所以慢慢拉是逐帧倒放，快速往下甩则直接播完同一条退场动画。
 */
internal class FeedUpPullController(
    private val scope: CoroutineScope,
    private val progress: () -> Float,
    private val setProgress: (Float) -> Unit,
    private val distancePx: Float,
    private val flingVelocityPx: Float,
    private val spec: AnimationSpec<Float>,
    private val onComplete: suspend () -> Unit,
) {
    var pressed by mutableStateOf(false)
        private set
    private var dragPx = 0f
    private var job: Job? = null

    fun start() {
        job?.cancel()
        pressed = true
        // 支持从动画中途接着拖，不从 0 重新起算。
        dragPx = (1f - progress()) * distancePx
    }

    fun drag(deltaPx: Float) {
        dragPx = (dragPx + deltaPx).coerceIn(0f, distancePx)
        setProgress(feedUpExitProgress(dragPx, distancePx))
    }

    fun end(velocityPx: Float) {
        pressed = false
        if (shouldCompleteFeedUpExit(progress(), velocityPx, flingVelocityPx)) {
            job?.cancel()
            job = scope.launch {
                animate(progress(), 0f, animationSpec = spec) { value, _ -> setProgress(value) }
                onComplete()
            }
        } else {
            animateTo(1f)
        }
    }

    fun cancel() {
        pressed = false
        animateTo(if (progress() > 0f) 1f else 0f)
    }

    /** 供外部（返回键 / 底栏返回）把动画播到目标；不会触发 [onComplete]。 */
    fun animateTo(target: Float) {
        job?.cancel()
        job = scope.launch {
            animate(progress(), target, animationSpec = spec) { value, _ -> setProgress(value) }
        }
    }
}

/**
 * UP 页的进出状态：点头像 → 上移开新页；点「全部动态」/返回键 → 原路退回。
 *
 * 之所以把底层列表冻结一份：`filterTo` 会立刻把 `state.items` 换成目标 UP 的内容，
 * 直接复用会出现「卡片先消失、空白再上移」的闪帧；滚动位置同理（`enterUp` 会把
 * `state.listState` 归零，退让层要停在用户原来看到的位置）。
 */
@Composable
internal fun rememberFeedUpTransition(
    state: FeedState,
    tabKey: String,
    loggedIn: Boolean,
    scope: CoroutineScope,
    /** 同一份一镜到底进度上报给主壳：顶部分段与内容必须共用一条时间线。 */
    onProgress: (Float) -> Unit = {},
): FeedUpVisual {
    val upFocus = state.filterMid != null
    val control = rememberFeedUpControl(state, tabKey, loggedIn, scope, upFocus, onProgress)
    // 卡片顶上边距是「顶栏高 + 8dp」、内部还有 14dp，新顶栏只有 4dp：
    // 把 UP 页整块下移这个差值起步，头像看起来就是从列表里那张卡片升上来的。
    val risePx = with(LocalDensity.current) { (FeedTopBarHeight + 16.dp).toPx() }
    // 转场期间新旧两行头像同时在场：卡片静态环和 UP 页的动环必须是两份状态。
    val cardRing = remember { FeedAvatarRingState() }
    return FeedUpVisual(
        upFocus = upFocus,
        entryMid = control.entryMid,
        entrySequence = control.entrySequence,
        tabKey = tabKey,
        progress = control.progress,
        risePx = risePx,
        underlayItems = control.underlayItems,
        underlayList = control.underlayList,
        cardRing = cardRing,
        pull = control.pull,
        enterUp = control.enterUp,
        exitUp = control.exitUp,
    )
}

private class FeedUpControl(
    val entryMid: Long?,
    val entrySequence: Int,
    val progress: () -> Float,
    val pull: FeedUpPullController,
    val underlayItems: List<FeedItem>,
    val underlayList: LazyStaggeredGridState,
    val enterUp: (Long) -> Unit,
    val exitUp: () -> Unit,
)

/** 退让层、进入/退出动作和下拉跟手控制器；主转场函数只负责几何与分层。 */
@Composable
private fun rememberFeedUpControl(
    state: FeedState,
    tabKey: String,
    loggedIn: Boolean,
    scope: CoroutineScope,
    upFocus: Boolean,
    onProgress: (Float) -> Unit,
): FeedUpControl {
    var entryMid by remember(state) { mutableStateOf(state.filterMid) }
    var entrySequence by remember(state) { mutableIntStateOf(0) }
    var underlayItems by remember { mutableStateOf(state.items) }
    var underlayIndex by remember { mutableIntStateOf(0) }
    var underlayOffset by remember { mutableIntStateOf(0) }
    LaunchedEffect(state.items, upFocus) {
        if (!upFocus) underlayItems = state.items
    }
    // 从「全部动态」进入某个 UP：提交筛选后由 pager 直接组合出目标页。
    val enterUp: (Long) -> Unit = { mid ->
        scope.launch {
            underlayIndex = state.listState.firstVisibleItemIndex
            underlayOffset = state.listState.firstVisibleItemScrollOffset
            state.listState.requestScrollToItem(0)
            entryMid = mid
            entrySequence++
            state.filterTo(mid)
        }
    }
    // 所有退出入口都先清筛选，切回当前分类，并留一份退场预览。
    val exit = suspend {
        state.filterMid?.let { state.seedPreview(it, state.items) }
        state.exitUpFocus(tabKey, loggedIn)
    }
    val exitUp: () -> Unit = { scope.launch { exit() } }
    BackHandler(enabled = upFocus, onBack = exitUp)
    // 和搜索一镜到底同一条弹簧（阻尼 0.97 / stiffness 247）。
    val spec: AnimationSpec<Float> = if (LocalSettingsBindings.current.animationsEnabled) {
        TeakSearchTransitionDefaults.spec()
    } else {
        tween(0)
    }
    var progress by remember { mutableFloatStateOf(if (upFocus) 1f else 0f) }
    // 主壳顶部 segment 不能自己跑一条补间：这里把内容正在用的进度原样上报。
    val reportProgress by rememberUpdatedState(onProgress)
    val readProgress = remember { { progress } }
    LaunchedEffect(readProgress) {
        snapshotFlow { readProgress() }.collect { reportProgress(it) }
    }
    val density = LocalDensity.current
    val distancePx = with(density) { FeedUpExitPullDistance.toPx() }
    val flingPx = with(density) { FeedUpExitFlingVelocity.toPx() }
    val pull = remember(scope, spec, state, tabKey, loggedIn) {
        FeedUpPullController(
            scope = scope,
            progress = { progress },
            setProgress = { progress = it },
            distancePx = distancePx,
            flingVelocityPx = flingPx,
            spec = spec,
            onComplete = exit,
        )
    }
    // 筛选变化（进入/返回键/底栏返回）时补间；手指按着拖拽条时让位给跟手进度。
    LaunchedEffect(upFocus, pull) {
        if (upFocus && pull.pressed) return@LaunchedEffect
        pull.animateTo(if (upFocus) 1f else 0f)
    }
    // 退让层自己的列表状态：UP 页同时在场时不能和它共用一个 LazyStaggeredGridState。
    val underlayList = remember { LazyStaggeredGridState() }
    // 进页那一帧把退让层滚到原列表的位置，否则它从顶部开始、和「上移」对不上。
    LaunchedEffect(upFocus) {
        if (upFocus) underlayList.scrollToItem(underlayIndex, underlayOffset)
    }
    return FeedUpControl(entryMid, entrySequence, readProgress, pull, underlayItems, underlayList, enterUp, exitUp)
}

/**
 * 动态页的两层：底层分类列表（UP 页打开时退让）＋ UP 页本身。
 *
 * 底层用 [teakSearchUnderlay] 上移 106dp、模糊、淡出；UP 页整块从卡片原位升到顶栏，
 * 和搜索一镜到底的搜索页走同一条时间线。退场时同一条进度反向播。
 */
@Composable
internal fun FeedUpLayers(
    state: FeedState,
    statusTop: Dp,
    actions: FeedActions,
    media: FeedMedia,
    up: FeedUpVisual,
    loggedIn: Boolean,
    showRefresh: androidx.compose.runtime.MutableState<Boolean>,
) {
    // alpha 一律是 1 - p：进场从 1 淡到 0，退场从 0 回到 1。
    val scope = rememberCoroutineScope()
    val showUnderlay by remember(up.progress) {
        derivedStateOf { up.progress() < 0.999f }
    }
    val showExit by remember(up.progress) { derivedStateOf { up.progress() > 0.001f } }
    if (!up.upFocus || showUnderlay) {
        val underlayMedia = remember(media, up.upFocus) {
            if (up.upFocus) media.copy(autoPlay = false) else media
        }
        Box(
            Modifier.fillMaxSize()
                // 进场动画期间底下的列表只是残影，不要接点击（它会露出点卡片/点头像）。
                .blockTouches(up.upFocus)
                .teakSearchUnderlay(up.progress, alpha = { 1f - up.progress() }),
        ) {
            val content: @Composable () -> Unit = {
                FeedContent(state, statusTop, actions, underlayMedia, up.cardRing, up.enterUp, up.exitUp,
                    items = if (up.upFocus) up.underlayItems else state.items,
                    listState = if (up.upFocus) up.underlayList else state.listState)
            }
            if (up.upFocus) {
                content()
            } else {
                com.aritxonly.bdfun.feature.home.presentation.AppPullToRefresh(
                    isRefreshing = showRefresh.value && state.refreshing,
                    onRefresh = {
                        scope.launch {
                            showRefresh.value = true
                            try { state.refresh(loggedIn) } finally { showRefresh.value = false }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(top = statusTop + FeedTopBarHeight),
                    content = content,
                )
            }
        }
    }
    // 退场时（upFocus 已为假、进度还没归零）继续留着这一页把它淡出去。
    val entryMid = up.entryMid ?: state.filterMid
    if (entryMid != null && (up.upFocus || showExit)) {
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val progress = up.progress()
                alpha = progress
                translationY = (1f - progress) * up.risePx
            },
        ) {
            key(state, up.entrySequence, entryMid) {
                val sessionRing = remember { FeedAvatarRingState() }
                FeedUpPagerLayout(
                    state = state,
                    ring = sessionRing,
                    statusTop = statusTop,
                    tabKey = up.tabKey,
                    actions = actions,
                    media = media,
                    loggedIn = loggedIn,
                    pull = up.pull,
                    onExitUp = up.exitUp,
                    // 退场中这一页只负责淡出，不能再改筛选/抢手势。
                    interactive = up.upFocus,
                    entryMid = entryMid,
                )
            }
        }
    }
}

/** 零长度的线在 Round cap 下会画出一个圆点疙瘩，短于半个描边宽就直接不画。 */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawSegment(
    color: androidx.compose.ui.graphics.Color, strokePx: Float,
    x1: Float, y1: Float, x2: Float, y2: Float,
) {
    val dx = x2 - x1
    val dy = y2 - y1
    val minLength = strokePx * 0.5f
    if (dx * dx + dy * dy <= minLength * minLength) return
    drawLine(
        color = color,
        start = androidx.compose.ui.geometry.Offset(x1, y1),
        end = androidx.compose.ui.geometry.Offset(x2, y2),
        strokeWidth = strokePx,
        cap = androidx.compose.ui.graphics.StrokeCap.Round,
    )
}
