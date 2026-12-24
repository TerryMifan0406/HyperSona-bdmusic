package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings

@Composable
internal fun BoxScope.VideoCoverBadges(video: VideoItem, topPadding: Dp = 6.dp) {
    val labels = if ((video.isFollowed || video.reason.isNotBlank()) &&
        LocalSettingsBindings.current.showRecommendationTags
    ) {
        remember(video.reason, video.isFollowed) { recommendationBadgeLabels(video.reason, video.isFollowed) }
    } else {
        emptyList()
    }
    if (labels.isEmpty() && !video.isCharge) return

    Column(
        modifier = Modifier.align(Alignment.TopEnd).padding(top = topPadding, end = 6.dp),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        labels.forEach { label ->
            RoleBadge(
                text = label,
                color = Color(0xFFFF8A00),
                modifier = Modifier.widthIn(max = 100.dp),
                backgroundAlpha = 0.65f,
                textColor = Color.White,
            )
        }
        if (video.isCharge) ChargeBadge()
    }
}

private val recommendationBadgeDivider = Regex("[|｜│丨]")

internal fun recommendationBadgeLabels(reason: String, followed: Boolean): List<String> {
    val text = reason.trim()
    val segments = text.split(recommendationBadgeDivider).map(String::trim).filter(String::isNotEmpty)
    val labels = when {
        text.isEmpty() -> emptyList()
        "竖屏" in segments -> segments.distinct()
        else -> listOf(text)
    }
    return if (followed && "已关注" !in labels && "新关注" !in labels) labels + "已关注" else labels
}
