package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.core.application.emojiCells
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun InlineCommentEmoji(onPick: (String) -> Unit, modifier: Modifier = Modifier,
    backgroundColor: androidx.compose.ui.graphics.Color = MiuixTheme.colorScheme.background, topFade: Boolean = false,
) {
    val dependencies = LocalRichTextDependencies.current
    val scope = rememberCoroutineScope()
    val controller = remember(dependencies, scope) { dependencies.createEmojiPanel(scope) }
    val emotes by controller.state.collectAsState()
    DisposableEffect(controller) { onDispose { controller.close() } }
    LaunchedEffect(controller) { controller.load() }
    val packages = remember(emotes) { emotes.groupBy { it.packageId } }
    var selected by remember { mutableIntStateOf(0) }
    val selectedId = selected.takeIf { it in packages } ?: packages.keys.firstOrNull()
    val items = packages[selectedId].orEmpty()
    Column(modifier.fillMaxWidth().background(backgroundColor)) {
        if (packages.isNotEmpty()) {
            val chipBackground = if (topFade) {
                if (backgroundColor.luminance() > 0.5f) Color(0xFFF0F0F0) else MiuixTheme.colorScheme.surfaceVariant
            } else null
            EmojiPackageTabs(packages, selectedId, chipBackground = chipBackground) { selected = it }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val gap = 6.dp
            val targetWidth = if (items.firstOrNull()?.type == 4) 90.dp
                else if (items.firstOrNull()?.size == 2) 54.dp else 34.dp
            val columns = (((maxWidth - 20.dp) + gap) / (targetWidth * EmoteDisplayScale + gap)).toInt().coerceIn(2, 10)
            val cell = ((maxWidth - 20.dp) - gap * (columns - 1)) / columns
            val largeImages = items.firstOrNull()?.size == 2
            val rowHeight = (if (largeImages) 48.dp else 40.dp) * EmoteDisplayScale
            val imageSize = (if (largeImages) 36.dp else 28.dp) * EmoteDisplayScale
            val layout = EmojiGridLayout(10.dp, 8.dp, gap, columns, cell, maxHeight,
                remember(items) { emojiCells(items) }, rowHeight, imageSize)
            EmojiGridContent(layout, onPick)
            if (topFade) {
                EmojiGridTopFade(backgroundColor)
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(16.dp).background(
                    androidx.compose.ui.graphics.Brush.verticalGradient(listOf(backgroundColor.copy(alpha = 0f), backgroundColor))))
            }
        }
    }
}
