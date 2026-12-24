package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 选中框的固定高度：选项再多再少，粉色框都是这个尺寸。 */
internal val OptionRowHeight = 40.dp

@Composable
internal fun SpeedPanel(
    playback: FullscreenPlaybackState,
    actions: FullscreenActions,
    onClose: () -> Unit,
    accentColor: Color,
    portrait: Boolean,
) {
    if (portrait) {
        val spacing = 4.dp
        val height = OptionRowHeight * FullscreenSpeeds.size + spacing * (FullscreenSpeeds.size - 1) + 20.dp
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            PanelCard(title = "倍速", maxContentHeight = height, modifier = Modifier.fillMaxWidth()) {
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    val rowHeight = ((maxHeight - spacing * (FullscreenSpeeds.size - 1)) / FullscreenSpeeds.size)
                        .coerceIn(1.dp, OptionRowHeight)
                    SpeedOptions(playback, actions, onClose, accentColor, Modifier, Arrangement.spacedBy(spacing), rowHeight)
                }
            }
        }
    } else PanelCard(title = "倍速") {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            SpeedOptions(playback, actions, onClose, accentColor,
                Modifier.verticalScroll(rememberScrollState()).heightIn(min = maxHeight), Arrangement.SpaceEvenly)
        }
    }
}

@Composable
private fun SpeedOptions(
    playback: FullscreenPlaybackState, actions: FullscreenActions, onClose: () -> Unit, accentColor: Color,
    modifier: Modifier, arrangement: Arrangement.Vertical,
    rowHeight: androidx.compose.ui.unit.Dp = OptionRowHeight,
) {
    Column(
        modifier = Modifier.fillMaxWidth().then(modifier),
        verticalArrangement = arrangement,
    ) {
        FullscreenSpeeds.forEach { speed ->
            val active = kotlin.math.abs(speed - playback.speed) < 0.001f
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(rowHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent,
                    )
                    .clickable(interactionSource = null, indication = null) {
                        actions.onSpeedSelected(speed)
                        onClose()
                    }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "${trimSpeed(speed)}×",
                    color = if (active) accentColor else Color.White,
                    fontSize = 16.sp,
                    fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                )
                Spacer(Modifier.weight(1f))
                if (active) CheckGlyph(accentColor)
            }
        }
    }
}
