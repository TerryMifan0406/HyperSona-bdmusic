package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import kotlinx.coroutines.delay

@Composable
fun FullscreenStatusLine(modifier: Modifier = Modifier, alignStart: Boolean = false) {

    val clock by produceState(initialValue = clockText()) {
        while (true) {
            value = clockText()
            delay(15_000)
        }
    }
    Box(modifier = modifier.height(19.dp)) {
        Text(
            text = clock,
            color = Color.White.copy(alpha = 0.95f),
            fontSize = 12.sp,
            modifier = Modifier.align(if (alignStart) Alignment.CenterStart else Alignment.Center),
        )
    }
}

@Composable
fun ViewerGlyph(tint: Color = Color.White.copy(alpha = 0.86f)) {
    AppGlyph(teakIcons.drawables.Users, tint, size = 12.dp)
}
