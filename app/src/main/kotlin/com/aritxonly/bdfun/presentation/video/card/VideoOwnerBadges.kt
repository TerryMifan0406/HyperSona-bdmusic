package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem

@Composable
internal fun VideoOwnerBadges(video: VideoItem) {
    if (video.recommendationEpisodeId == 0L || video.ownerMid > 0L) {
        UpBadge()
        Spacer(Modifier.width(5.dp))
    }
}
