package com.aritxonly.bdfun.ui

import androidx.lifecycle.ViewModel
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.video.application.VideoBrowsingStateHolder

internal class VideoBrowsingViewModel : ViewModel() {
    val stateHolder = VideoBrowsingStateHolder()
    var transitionParent: java.lang.ref.WeakReference<com.aritxonly.bdfun.VideoActivity>? = null
    var transitionChildKey: String? = null

    override fun onCleared() {
        stateHolder.clear()
    }
}

internal class VideoBrowsingPageActions(
    val onBack: () -> Unit,
    val onOpenRelated: (VideoItem, Boolean) -> Boolean,
    val hasPreviousVideo: Boolean,
    val isCellular: () -> Boolean,
    val onRemoveVisit: (String) -> Unit,
    val playRelatedTransition: (VideoItem, android.graphics.Rect?, Float, Boolean) -> Unit,
)
