package com.aritxonly.bdfun.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

@Composable
internal fun videoDetailScreenPorts(): VideoDetailScreenPorts {
    val page = LocalVideoPageState.current
    val collection by page.dependencies.localCollection.state.collectAsState()
    return VideoDetailScreenPorts(rememberVideoDetailStatePorts(), rememberVideoCollapseHost(), page.automaticQuality,
        publishBvid = { page.currentBvid = it }, load = rememberVideoDetailLoadPorts(),
        effects = videoDetailEffectPorts(), actionHost = videoDetailActionHost(),
        slots = VideoDetailScreenSlots(
            layout = { frame ->
                VideoScreenLayout(frame.request, frame.presentation, frame.events, frame.pager, frame.inlineLayout,
                    frame.holders, frame.content, frame.actions, frame.scope)
            },
            sheets = { ui, interaction, actions -> VideoDetailSheets(ui, interaction, actions) },
        ),
        localCollectionFor = { bvid ->
            val local = collection.takeIf { it.items.size > 1 && it.items.any { item -> item.bvid == bvid } }
                ?: com.aritxonly.bdfun.core.application.LocalVideoCollection()
            local.items to local.title
        },
    )
}
