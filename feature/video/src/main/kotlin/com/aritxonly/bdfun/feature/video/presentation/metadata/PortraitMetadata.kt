package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PortraitMetadata(content: VideoScreenContent, slots: VideoMetadataSlots) {
    val detail = content.read.detail
    val metadata = content.metadata
    val info = VideoMetadataContent(detail, content.video, true, metadata.followers, metadata.videos,
        metadata.onlineCount, metadata.onlineText, metadata.tags)
    val description = remember(content.video.bvid) { VideoDescriptionStateHolder() }
    Column(Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
        VideoMetadataTitle(info)
        VideoMetadataStatistics(info, slots)
        VideoMetadataIdentifier(info, description, if (description.expanded) 1f else 0f, slots)
        VideoMetadataDescription(detail?.desc, description, slots, metadata.tags, detail?.descriptionMentions.orEmpty())
    }
}
