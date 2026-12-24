package com.aritxonly.bdfun

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.core.model.video.VideoItem
import com.aritxonly.bdfun.design.TeakVideoActionMenu
import com.aritxonly.bdfun.design.TeakVideoMenuItem
import com.aritxonly.bdfun.ui.TeakBareTheme
import com.aritxonly.bdfun.ui.VideoGridCard

internal fun showVideoActionTest(activity: SettingsActivity, selected: () -> Unit) {
    activity.setContent {
        TeakBareTheme(AppGraph.settings) { _, _ ->
            var anchor by remember { mutableStateOf(Rect.Zero) }
            var open by remember { mutableStateOf(false) }
            Box(Modifier.padding(start = 20.dp, top = 100.dp).width(160.dp)) {
                val video = remember { VideoItem("BV1", 1, "视频卡片", "", "bdFun", "", 1, 0, 0, 60, 0) }
                VideoGridCard(video, onClick = {}, onLongPressRect = { anchor = it; open = true })
            }
            TeakVideoActionMenu(open, anchor, { open = false }, listOf(
                TeakVideoMenuItem("稍后再看") { open = false; selected() },
                TeakVideoMenuItem("举报", danger = true) { open = false },
            ))
        }
    }
}
