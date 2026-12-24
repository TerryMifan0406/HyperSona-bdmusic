package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AppGlyph

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import com.aritxonly.teakui.navigation.rememberTeakReactionPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.rememberAntialiasedIconPainter
import com.kyant.shapes.Capsule

private val FullscreenActionGlyphSize = 22.dp

@Composable
internal fun BadgeStatAction(
    icon: Painter,
    count: Long,
    accentColor: Color,
    active: Boolean = false,
    yOffset: androidx.compose.ui.unit.Dp = (-7).dp,
    xOffset: androidx.compose.ui.unit.Dp = 0.dp,
    countYOffset: androidx.compose.ui.unit.Dp = 6.dp,
    animatePress: Boolean = false,
    glyphScale: Float = 1f,
    glyphYOffset: androidx.compose.ui.unit.Dp = 0.dp,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val press = if (animatePress) rememberTeakReactionPress(interaction) else null

    Box(
        modifier = Modifier
            .size(width = 34.dp, height = 40.dp)
            .offset(x = xOffset, y = yOffset)
            .clickable(interactionSource = interaction, indication = null) {
                press?.click()
                onClick()
            },
        contentAlignment = Alignment.BottomStart,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            Icon(
                painter = rememberAntialiasedIconPainter(icon),
                contentDescription = null,
                modifier = (press?.visual ?: Modifier)
                    .size(FullscreenActionGlyphSize)
                    .offset(y = glyphYOffset)
                    .graphicsLayer {
                        scaleX = glyphScale
                        scaleY = glyphScale
                    },
                tint = if (active) accentColor else Color.White,
            )
        }
        if (count > 0L) {
            val countText = compactCount(count)
            Text(
                text = countText,
                color = if (active) accentColor else Color.White,
                fontSize = if (countText.length >= 6) 8.sp else 9.5.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = 23.dp, y = countYOffset),
            )
        }
    }
}

@Composable
internal fun IconOnlyAction(
    icon: ImageVector,
    xOffset: androidx.compose.ui.unit.Dp = 0.dp,
    onClick: () -> Unit,
) {

    Box(
        modifier = Modifier
            .size(width = 30.dp, height = 40.dp)
            .offset(x = xOffset, y = (-7).dp)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
        contentAlignment = Alignment.BottomStart,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) {
            AppGlyph(icon, Color.White, size = FullscreenActionGlyphSize)
        }
    }
}

@Composable
internal fun PlayerIconButton(
    onClick: () -> Unit,
    size: androidx.compose.ui.unit.Dp,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
internal fun PlayerTextAction(
    text: String,
    accentColor: Color,
    active: Boolean = false,
    muted: Boolean = false,
    onClick: () -> Unit,
) {

    Text(
        text = text,
        color = when {
            active -> accentColor
            muted -> Color.White.copy(alpha = 0.35f)
            else -> Color.White
        },
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        modifier = Modifier
            .clip(Capsule())
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .padding(horizontal = 3.dp, vertical = 8.dp),
    )
}
