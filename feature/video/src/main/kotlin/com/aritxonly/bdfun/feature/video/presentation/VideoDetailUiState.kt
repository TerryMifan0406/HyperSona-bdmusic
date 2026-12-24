package com.aritxonly.bdfun.ui

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf

/** 页面瞬时控制；真实播放、请求和互动状态仍由各应用层容器发布。 */
class VideoDetailUiStateHolder(
    publishFullscreen: (Boolean) -> Unit = {},
    initialFullscreen: Boolean = false,
) {
    /**
     * 全屏状态变化必须同步写给 Activity 页面状态。以前靠 LaunchedEffect 晚一帧发布，
     * 详情渐变和 Tab 会在全屏首帧先闪出来；这里与竖屏模式一样在点击当帧就隐藏。
     */
    val fullscreen: MutableState<Boolean> = PublishedMutableState(initialFullscreen, publishFullscreen)
    val playing = mutableStateOf(false)
    val metaReady = mutableStateOf(false)
    val coinSheet = mutableStateOf(false)
    val favSheet = mutableStateOf(false)
    val halfMoreOpen = mutableStateOf(false)
}

private class PublishedMutableState<T>(
    initial: T,
    private val publish: (T) -> Unit,
) : MutableState<T> {
    private val delegate = mutableStateOf(initial)
    override var value: T
        get() = delegate.value
        set(newValue) {
            if (delegate.value == newValue) return
            delegate.value = newValue
            publish(newValue)
        }
    override fun component1(): T = value
    override fun component2(): (T) -> Unit = { value = it }
}
