package com.aritxonly.bdfun.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.key
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.graphics.Bitmap
import android.graphics.Rect
import com.aritxonly.teakui.material.LocalTeakBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

/**
 * 当前窗口内的图片查看器宿主。
 *
 * 和 Telegram 的 PhotoViewer 一样直接画在窗口最上层，不创建 Dialog；入场/退场用
 * 列表里的位图负责形变，控件与高清请求独立启动，动画落位后再组合分页。
 *
 * 楼中楼这类独立 Dialog 会在自己的内容里再包一层本宿主，查看器画在弹窗自己的窗口里。
 */
@Composable
internal fun PhotoViewerRoot(
    animationsEnabled: Boolean,
    state: PhotoViewerStateHolder = remember { PhotoViewerStateHolder() },
    content: @Composable () -> Unit,
) {
    val view = remember { PhotoViewerTransitionState() }
    view.animationsEnabled = animationsEnabled
    val openDurationMs = if (animationsEnabled) PhotoViewerMotion.OpenDurationMs else 0L
    val closeDurationMs = if (animationsEnabled) PhotoViewerMotion.CloseDurationMs else 0L
    val viewerBackdrop = rememberLayerBackdrop {
        drawRect(androidx.compose.ui.graphics.Color.Black)
        drawContent()
    }

    // 查看器状态只在 Host 里读取：打开大图时只重组 Host，不带着整页 content() 一起重组。
    // 这是首次打开卡顿里最容易被忽略的一块：页面越大，宿主重组越贵。
    Box(
        Modifier.fillMaxSize()
            .onSizeChanged { view.size = it },
    ) {
        // 底层页面：打开时随进度放大一点点，关闭时按同样倍数缩回；
        // 跟手拖动时再缩到 0.9。
        Box(
            modifier = Modifier.fillMaxSize().graphicsLayer {
                val scale = photoBackdropScaleAt(view.progress.value, view.dismissProgress)
                scaleX = scale
                scaleY = scale
            },
        ) {
            CompositionLocalProvider(LocalPhotoViewer provides state) { content() }
        }
        PhotoViewerHostWithSource(state, view, openDurationMs, closeDurationMs, viewerBackdrop)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PhotoViewerHostWithSource(
    state: PhotoViewerStateHolder, view: PhotoViewerTransitionState, openDurationMs: Long, closeDurationMs: Long,
    viewerBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
) {
    // 缩略图所在的页面拥有主题、材质和页脚依赖。独立 Dialog 保留自己的 View、焦点和窗口坐标。
    val source = view.displayed?.source
    val locals = if (source != null && source.owner === LocalView.current) source.locals else currentCompositionLocalContext
    CompositionLocalProvider(locals) {
        PhotoViewerHost(state, view, openDurationMs, closeDurationMs, viewerBackdrop)
    }
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.PhotoViewerHost(
    state: PhotoViewerStateHolder,
    view: PhotoViewerTransitionState,
    openDurationMs: Long,
    closeDurationMs: Long,
    viewerBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
) {
    // 提前创建形变 View：首次打开时只改尺寸和启动动画，不再现场 inflate/类加载，
    // 这是首次打开卡顿里最确定的一笔。空闲时保持 1dp 且不可见。
    val morphView = rememberPhotoMorphView(view)
    PhotoViewerMorphEffect(state, view, openDurationMs, closeDurationMs)
    BindMorphAnimation(view, morphView)
    val request = view.displayed
    val morphActive = request != null && view.morphParams != null && (!view.settled || view.morphCovering)
    if (request != null) {
        BackHandler { state.close() }
        if (!view.settled) {
            Box(Modifier.fillMaxSize().pointerInput(state) {
                detectTapGestures { if (!view.closing) state.close() }
            })
        }
        key(request) {
            BindPhotoRotation(view)
            val primary = rememberOpeningPhoto(request, view.size)
            if (view.settled || (view.closing && !view.morphDrawn)) {
                PhotoViewerSettledLayer(request, view, state, viewerBackdrop, primary)
            }
            PhotoMorphCoverEffect(view, morphView)
        }
    }
    AndroidView(
        factory = { morphView },
        modifier = if (morphActive) Modifier.fillMaxSize() else Modifier.size(1.dp).graphicsLayer { alpha = 0f },
    )
    if (request != null && !view.closing) PhotoViewerChrome(request, view, state::close)
}

@Composable
private fun rememberPhotoMorphView(
    view: PhotoViewerTransitionState,
): PhotoMorphView {
    val context = LocalContext.current
    return remember(context) {
        PhotoMorphView(context).apply {
            onProgress = {
                view.progress.floatValue = it
                // 形变层真正画出第一帧后，才允许撤掉下面的 Compose 查看器，避免中间露一帧页面。
                view.morphDrawn = true
            }
            onFinished = {
                if (view.closing) {
                    clearImage()
                    view.displayed = null
                    view.progress.floatValue = 0f
                    view.morphParams = null
                    view.morphCovering = false
                    view.closing = false
                    view.morphDrawn = false
                    view.resetTransient()
                } else {
                    view.settled = true
                    view.progress.floatValue = 1f
                    view.closing = false
                }
            }
        }
    }
}

@Composable
private fun BindPhotoRotation(view: PhotoViewerTransitionState) {
    val rotation = remember(view.pageIndex) { Animatable(0f) }
    val quarter = view.rotationQuarter
    LaunchedEffect(rotation, quarter, view.animationsEnabled) {
        val target = quarter * 90f
        if (view.animationsEnabled) rotation.animateTo(target, tween(220))
        else rotation.snapTo(target)
    }
    val rotationState = remember(rotation) { rotation.asState() }
    androidx.compose.runtime.SideEffect { view.rotation = rotationState }
}

/** 监听打开/关闭请求；退场先保留 Compose 层，等形变层画出首帧再撤。 */
@Composable
private fun PhotoViewerMorphEffect(
    state: PhotoViewerStateHolder,
    view: PhotoViewerTransitionState,
    openDurationMs: Long,
    closeDurationMs: Long,
) {
    val incoming = state.request
    LaunchedEffect(incoming) {
        val request = incoming
        val current = view.displayed
        when {
            request != null && request !== current -> {
                // 上一次拖动关闭可能留下位移/缩放；不重置会让再次打开时位置和背景都不对。
                view.footerExpandedOnOpen = request.footerExpandedOnOpen
                view.resetTransient()
                view.closing = false
                view.morphDrawn = false
                view.displayed = request
                view.pageIndex = request.index
                view.settled = false
                view.progress.floatValue = 0f
                view.startMorph(request, request.index, open = true, openDurationMs)
            }
            request == null && current != null -> {
                view.settled = false
                // 退出时先保留 Compose 查看器，等形变层画出第一帧再撤；
                // 否则 AndroidView 重新布局的那一两帧会先露出底层页面，看起来就是闪一下。
                view.closing = true
                view.morphDrawn = false
                // 查看器退出时菜单不能继续挂在自己的录制层上：先撤掉菜单与背板录制，
                // 再走形变回落，否则会看到一帧没有采样源的玻璃面板（闪一下）。
                view.menuVisible = false
                view.startMorph(current, view.pageIndex, open = false, closeDurationMs)
            }
        }
    }
}

/** session 变化后启动；start() 里会等到 View 真正铺满窗口再开始，避免在 1dp 预热点上跑动画。 */
@Composable
private fun BindMorphAnimation(
    view: PhotoViewerTransitionState,
    morphView: PhotoMorphView,
) {
    LaunchedEffect(view.morphSession) {
        val params = view.morphParams
        if (params == null) {
            morphView.cancel()
            return@LaunchedEffect
        }
        morphView.start(
            params.bitmap,
            params.origin,
            params.radius,
            params.open,
            startFrom = params.startFrom,
            durationMs = params.duration,
            dragOffsetY = params.dragOffsetY,
            startDim = params.startDim,
        )
    }
}

/** Compose 用同一张预览图接住形变层，两帧后交回绘制。 */
@Composable
private fun PhotoMorphCoverEffect(view: PhotoViewerTransitionState, morphView: PhotoMorphView) {
    LaunchedEffect(view.settled, view.morphCovering) {
        if (!view.settled || !view.morphCovering) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        morphView.fadeOut {
            view.morphCovering = false
            view.morphParams = null
            morphView.clearImage()
        }
    }
}

@Composable
private fun PhotoViewerSettledLayer(
    request: PhotoViewerRequest,
    view: PhotoViewerTransitionState,
    state: PhotoViewerStateHolder,
    viewerBackdrop: top.yukonga.miuix.kmp.blur.LayerBackdrop,
    primary: coil.compose.AsyncImagePainter?,
) {
    // 和 Telegram 一样画在同一个窗口里；楼中楼有自己的宿主层。
    CompositionLocalProvider(LocalTeakBackdrop provides viewerBackdrop) {
        Box(
            Modifier.fillMaxSize().then(
                if (view.menuVisible) Modifier.layerBackdrop(viewerBackdrop) else Modifier,
            ),
        ) {
            PhotoViewerOverlay(
                request = request,
                view = view,
                onDismiss = state::close,
                primary = primary,
                onPageChanged = {
                    if (view.pageIndex != it) {
                        view.pageIndex = it
                        view.rotationQuarter = 0
                    }
                },
            )
        }
    }
}

/** 与 [PhotoViewerMotion] 保持一致，具体时长由打开/关闭方向分别决定。 */


/**
 * 一次打开/关闭过程中的全部瞬时状态。
 *
 * 入场/退场由 [PhotoMorphView] 的单个 ValueAnimator 驱动；progress 只是给底层页面
 * 缩放和 Compose 层读取的镜像，不再用 Compose 动画逐帧重组查看器。
 */
internal class PhotoViewerTransitionState {
    var animationsEnabled by mutableStateOf(true)
    var displayed by mutableStateOf<PhotoViewerRequest?>(null)
    var settled by mutableStateOf(false)
    /** 正在播退场：Compose 查看器要留到形变层画出第一帧。 */
    var closing by mutableStateOf(false)
    /** 形变层是否已经真正绘制过内容。 */
    var morphDrawn by mutableStateOf(false)
    var pageIndex by mutableIntStateOf(0)
    val progress = mutableFloatStateOf(0f)
    var dragY by mutableFloatStateOf(0f)
    var zoom by mutableFloatStateOf(1f)
    var informationVisible by mutableStateOf(true)
    var footerExpandedOnOpen by mutableStateOf(true)
    var size by mutableStateOf(IntSize.Zero)
    var menuVisible by mutableStateOf(false)
    /** 用户手动旋转的第几个 90°：图片查看器不再跟随传感器转向，只认这个值。 */
    var rotationQuarter by mutableIntStateOf(0)
    var rotation: androidx.compose.runtime.State<Float> by mutableStateOf(mutableFloatStateOf(0f))
    var morphParams by mutableStateOf<PhotoMorphParams?>(null)
    var morphSession by mutableIntStateOf(0)
    /** 缩略图继续盖在查看器上，直到原图/缩略图真正画出来，避免中间闪一帧空。 */
    var morphCovering by mutableStateOf(false)

    val dismissProgress: Float
        get() = photoDismissProgress(dragY, size.height.toFloat())

    /** 打开/关闭一次结束后复位手势态，避免下一次打开沿用上次的位移和缩放。 */
    fun resetTransient() {
        dragY = 0f
        zoom = 1f
        informationVisible = footerExpandedOnOpen
        menuVisible = false
        rotationQuarter = 0
        closing = false
        morphDrawn = false
    }

    fun startMorph(
        request: PhotoViewerRequest,
        index: Int,
        open: Boolean,
        durationMs: Long,
    ) {
        val bitmap = PhotoThumbCache.get(request.images.getOrNull(index).orEmpty())
        val origin = request.originFor(index)
        morphSession++
        if (bitmap == null || origin == null || origin.isEmpty || durationMs <= 0L) {
            // 没有缩略图缓存时退回直接显示，至少不要空白或卡在半空。
            morphParams = null
            morphCovering = false
            settled = true
            progress.floatValue = if (open) 1f else 0f
            if (!open) {
                displayed = null
                resetTransient()
            }
            return
        }
        morphCovering = true
        morphParams = PhotoMorphParams(
            bitmap = bitmap,
            origin = Rect(
                origin.left.toInt(),
                origin.top.toInt(),
                origin.right.toInt(),
                origin.bottom.toInt(),
            ),
            radius = request.originRadiusPx,
            open = open,
            duration = durationMs,
            startFrom = if (open) 0f else progress.floatValue,
            // 关闭时把当前拖动位移交给缩略图动画，避免从手指位置跳回屏幕中心再缩回。
            dragOffsetY = if (open) 0f else dragY,
            // 拖动时黑底已经变淡，关闭动画接着这个透明度走，否则会先闪回全黑。
            startDim = if (open) 1f else 1f - dismissProgress,
        )
    }
}

internal data class PhotoMorphParams(
    val bitmap: Bitmap,
    val origin: Rect,
    val radius: Float,
    val open: Boolean,
    val duration: Long,
    val startFrom: Float,
    val dragOffsetY: Float = 0f,
    val startDim: Float = 1f,
)
