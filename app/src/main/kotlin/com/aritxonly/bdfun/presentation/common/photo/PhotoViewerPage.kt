package com.aritxonly.bdfun.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.aritxonly.bdfun.core.common.biliImageThumbUrl
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/** 在形变的首帧之后就发出高清请求。分页在落位时直接复用这一个画笔。 */
@Composable
internal fun rememberOpeningPhoto(request: PhotoViewerRequest, viewport: IntSize): AsyncImagePainter? {
    var started by remember(request) { mutableStateOf(false) }
    LaunchedEffect(request) {
        androidx.compose.runtime.withFrameNanos { }
        started = true
    }
    if (!started || viewport.width <= 0 || viewport.height <= 0) return null
    val url = request.images[request.index]
    val aspect = remember(request) { request.imageAspectRatios[url] ?: PhotoThumbCache.get(url)?.photoAspect() }
    return rememberPhotoDetailPainter(url, aspect, viewport)
}

@Composable
private fun rememberPhotoDetailPainter(url: String, aspect: Double?, viewport: IntSize): AsyncImagePainter {
    val context = androidx.compose.ui.platform.LocalContext.current
    val request = remember(context, url, aspect, viewport) {
        val size = photoDetailWidth(aspect, viewport)
        coil.request.ImageRequest.Builder(context)
            .data(biliImageThumbUrl(url, size))
            .size(
                (viewport.width * 1.6f).toInt().coerceIn(1, 2560),
                (viewport.height * 1.6f).toInt().coerceIn(1, 2560),
            )
            .scale(coil.size.Scale.FIT)
            .crossfade(false)
            .build()
    }
    return rememberAsyncImagePainter(request, contentScale = ContentScale.Fit)
}

internal fun photoDetailWidth(aspect: Double?, viewport: IntSize): Int {
    val ratio = aspect?.takeIf { it.isFinite() && it > 0.0 }
    val fitWidth = if (ratio == null) viewport.width.toDouble() else minOf(viewport.width.toDouble(), viewport.height * ratio)
    val budget = fitWidth * 1.6
    val width = if (ratio == null) budget else minOf(budget, 2560 * ratio)
    return (kotlin.math.ceil(width.coerceIn(240.0, 1920.0) / 240.0).toInt() * 240)
}

private fun android.graphics.Bitmap.photoAspect(): Double? =
    if (width > 0 && height > 0) width.toDouble() / height else null

/** 单页共用一层缩放、平移和旋转，缩略图与高清图在同一坐标系里交接。 */
@Composable
internal fun PhotoViewerPage(
    url: String,
    request: PhotoViewerRequest,
    view: PhotoViewerTransitionState,
    index: Int,
    primary: AsyncImagePainter?,
    onDismiss: () -> Unit,
    onLongPress: (String, Offset) -> Unit,
) {
    val page = remember(url) { PhotoViewerPageState() }
    val preview = remember(url) {
        PhotoThumbCache.get(url) ?: view.morphParams?.bitmap?.takeIf { index == request.index && !view.closing }
    }
    val originalAspect = remember(url, preview) { request.imageAspectRatios[url] ?: preview?.photoAspect() }
    val current = view.pageIndex == index


    val viewport = view.size
    if (viewport.width <= 0 || viewport.height <= 0) return
    var visited by remember(url) { mutableStateOf(false) }
    LaunchedEffect(current) {
        if (current) {
            view.zoom = page.zoom
            visited = true
        }
    }
    val detail = if (index == request.index) primary else if (current || visited) {
        rememberPhotoDetailPainter(url, originalAspect, viewport)
    } else null
    val ready = detail?.state as? AsyncImagePainter.State.Success
    val assetSize = ready?.painter?.intrinsicSize
    val decodedAspect = assetSize?.takeIf {
        it.width.isFinite() && it.height.isFinite() && it.width > 0f && it.height > 0f
    }?.let { it.width / it.height }
    val aspect = originalAspect?.toFloat()?.takeIf { it.isFinite() && it > 0f }
        ?: page.aspect.takeIf { it > 0f } ?: decodedAspect ?: 16f / 9f
    val viewportWidth = viewport.width.toFloat()
    val viewportHeight = viewport.height.toFloat()
    val imageWidth = minOf(viewportWidth, viewportHeight * aspect)
    val imageHeight = imageWidth / aspect
    val density = LocalDensity.current
    PhotoViewerStage(url, page, view, onDismiss, onLongPress) {
        Box(
            Modifier.size(with(density) { imageWidth.toDp() }, with(density) { imageHeight.toDp() })
                .graphicsLayer {
                    val angle = if (current) view.rotation.value else 0f
                    val scale = photoRotationFitScaleAt(angle, imageWidth, imageHeight, viewportWidth, viewportHeight) * page.zoom
                    scaleX = scale
                    scaleY = scale
                    rotationZ = angle
                    translationX = page.pan.x
                    translationY = page.pan.y
                },
        ) {
            PhotoViewerImages(url, page, preview, detail, ready != null, view.animationsEnabled)
        }
    }
}

@Composable
private fun PhotoViewerImages(
    url: String,
    page: PhotoViewerPageState,
    preview: android.graphics.Bitmap?,
    detail: AsyncImagePainter?,
    detailReady: Boolean,
    animationsEnabled: Boolean,
) {
    val fullAlpha = animateFloatAsState(
        if (detailReady) 1f else 0f,
        if (animationsEnabled) tween(120) else androidx.compose.animation.core.snap(),
        label = "photo-detail-fade",
    )
    val showPreview by remember(fullAlpha) { derivedStateOf { fullAlpha.value < 1f } }
    val previewModifier = Modifier.fillMaxSize()
    if (showPreview) {
        if (preview != null) {
            val painter = remember(preview) { BitmapPainter(preview.asImageBitmap()) }
            Image(painter, contentDescription = null, modifier = previewModifier, contentScale = ContentScale.Fit)
        } else if (!detailReady) {
            val thumb = remember(url) { biliImageThumbUrl(url, 720) }
            AsyncImage(
                model = rememberImageRequest(thumb),
                contentDescription = null,
                modifier = previewModifier,
                contentScale = ContentScale.Fit,
                onSuccess = { state ->
                    val drawable = state.result.drawable
                    if (drawable.intrinsicWidth > 0 && drawable.intrinsicHeight > 0) {
                        page.aspect = drawable.intrinsicWidth.toFloat() / drawable.intrinsicHeight
                    }
                },
            )
        }
    }
    if (detailReady && detail != null) {
        Image(detail, contentDescription = null, contentScale = ContentScale.Fit,
            modifier = previewModifier.graphicsLayer { alpha = if (preview == null) 1f else fullAlpha.value })
    }
}

@Composable
private fun PhotoViewerStage(
    url: String,
    page: PhotoViewerPageState,
    view: PhotoViewerTransitionState,
    onDismiss: () -> Unit,
    onLongPress: (String, Offset) -> Unit,
    content: @Composable () -> Unit,
) {
    // 双击：被点到的位置移动到画面中心，倍率和原来一致；缩放/平移一起补间，不会瞬跳。
    val scope = rememberCoroutineScope()
    val gesture = remember(url) { PhotoZoomJob() }
    val onDoubleTap: (Offset) -> Unit = { tap ->
        val center = Offset(view.size.width / 2f, view.size.height / 2f)
        val targetZoom = if (page.zoom > 1.01f) 1f else PhotoDoubleTapZoom
        val targetPan = if (targetZoom <= 1.01f) {
            Offset.Zero
        } else {
            clampPan(doubleTapZoomPan(tap, center, targetZoom), targetZoom, view.size)
        }
        gesture.job?.cancel()
        gesture.job = scope.launch {
            val startZoom = page.zoom
            val startPan = page.pan
            androidx.compose.animation.core.animate(
                initialValue = 0f,
                targetValue = 1f,
                // 与搜索一镜到底同一条速度曲线（阻尼 0.97 / 响应 0.4s 换算的刚度 247）。
                animationSpec = PhotoZoomSpring,
            ) { fraction, _ ->
                page.zoom = startZoom + (targetZoom - startZoom) * fraction
                page.pan = startPan + (targetPan - startPan) * fraction
                view.zoom = page.zoom
            }
            // 收尾精确落到目标，避免 spring 的可见性阈值让最后一帧从 1.00x 猛跳到 1。
            page.zoom = targetZoom
            page.pan = targetPan
            view.zoom = targetZoom
        }
    }
    Box(
        modifier = Modifier
            .fillMaxSize()
            // 手势的 key 只跟页面地址绑定：之前用每帧都在变的裁剪框当 key，
            // 入场动画期间会逐帧销毁重建手势识别器，白掉帧。
            .pointerInput(url) {
                detectTapGestures(
                    // 点画面任意位置都是关闭（不再要求必须点到图片外的空白）。
                    onTap = { onDismiss() },
                    onDoubleTap = { tap -> onDoubleTap(tap) },
                    onLongPress = { tap -> onLongPress(url, tap) },
                )
            }
            .photoZoomGestures(
                onZoom = {
                    page.zoom = it
                    // 拖动关闭的阈值直接读 view.zoom，不能等 LaunchedEffect 下一帧同步。
                    view.zoom = it
                },
                onPan = { page.pan = it },
                currentZoom = { page.zoom },
                currentPan = { page.pan },
                size = { view.size },
            )
            .graphicsLayer {
                // 拖动位移随进度衰减：进度归零时正好落在缩略图上，不会带着偏移落地再跳回去。
                translationY = view.dragY
            },
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { content() }
    }
}

private class PhotoZoomJob(var job: Job? = null)

/** 双击放大倍率：和改版前保持一致。 */
private const val PhotoDoubleTapZoom = 2.5f

/** 双击缩放的速度曲线，和搜索一镜到底的弹簧参数一致（不是搜索页的转场效果）。 */
private val PhotoZoomSpring = spring<Float>(
    dampingRatio = 0.97f,
    stiffness = 247f,
    // 默认 0.01 的可见性阈值会在收起末尾直接吸附到 1，视觉上就是“顿一下”。
    visibilityThreshold = 0.0001f,
)

/** 双指缩放/平移。原始比例下的单指横向拖动不消费，交给 Pager 翻页。 */
private fun Modifier.photoZoomGestures(
    onZoom: (Float) -> Unit,
    onPan: (Offset) -> Unit,
    currentZoom: () -> Float,
    currentPan: () -> Offset,
    size: () -> IntSize,
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        while (true) {
            val event = awaitPointerEvent()
            val pressed = event.changes.count { it.pressed }
            if (pressed >= 2) {
                val next = (currentZoom() * event.calculateZoom()).coerceIn(1f, 4f)
                onZoom(next)
                onPan(if (next > 1.01f) clampPan(currentPan() + event.calculatePan(), next, size()) else Offset.Zero)
                event.changes.forEach { it.consume() }
            } else if (currentZoom() > 1.01f) {
                // 只有真的在拖动才消费事件：一旦无条件 consume，双击/单击会被吞掉，
                // 放大后就再也双击不回去了。
                val delta = event.calculatePan()
                if (delta != Offset.Zero) {
                    onPan(clampPan(currentPan() + delta, currentZoom(), size()))
                    event.changes.forEach { it.consume() }
                }
            }
            if (event.changes.none { it.pressed }) break
        }
    }
}

/** 放大后不让图片被拖出屏幕：允许的最大位移是超出部分的一半。 */
private fun clampPan(pan: Offset, zoom: Float, size: IntSize): Offset {
    if (size.width == 0 || size.height == 0) return pan
    val maxX = abs(size.width * (zoom - 1f)) / 2f
    val maxY = abs(size.height * (zoom - 1f)) / 2f
    return Offset(x = pan.x.coerceIn(-maxX, maxX), y = pan.y.coerceIn(-maxY, maxY))
}
