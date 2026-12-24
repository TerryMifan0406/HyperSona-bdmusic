package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.aritxonly.teakui.chrome.TeakComposerBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun composerSurfaceColor(): Color {
    val colors = MiuixTheme.colorScheme
    return if (colors.onBackground.luminance() > 0.5f) colors.surfaceContainer else Color.White
}

/** 固定底部触发器，编辑面板单独跟随系统输入法 inset。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CommentEditorSheet(
    expanded: Boolean, showEmoji: Boolean, bottomRaise: Dp, modifier: Modifier = Modifier,
    trigger: @Composable () -> Unit,
    field: @Composable () -> Unit,
    collapsedAction: @Composable () -> Unit,
    toolbar: @Composable () -> Unit,
    onPickEmoji: (String) -> Unit,
    status: @Composable () -> Unit,
    header: @Composable () -> Unit = {},
) {
    val density = LocalDensity.current
    val surface = composerSurfaceColor()
    val ime = with(density) { WindowInsets.ime.getBottom(density).toDp() }
    val target = with(density) { WindowInsets.imeAnimationTarget.getBottom(density).toDp() }
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    var keyboardHeight by remember { mutableStateOf(260.dp) }
    var retained by remember { mutableStateOf(false) }
    var hadDockedIme by remember { mutableStateOf(false) }
    var editorHeight by remember { mutableIntStateOf(0) }
    SideEffect {
        if (expanded) retained = true else if (ime <= nav) retained = false
        if (!expanded || showEmoji) hadDockedIme = false else if (ime > nav) hadDockedIme = true
        if (!showEmoji && target > nav + 40.dp) keyboardHeight = target
    }
    val progress = if (showEmoji && expanded) 1f else
        ((ime - nav) / (keyboardHeight - nav).coerceAtLeast(1.dp)).coerceIn(0f, 1f)
    val closing = !expanded || (!showEmoji && hadDockedIme && target <= nav)
    Box(modifier.fillMaxWidth()) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            TeakComposerBackground()
            Row(Modifier.fillMaxWidth().padding(bottom = nav + bottomRaise, start = 12.dp, end = 12.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { trigger() }
                Spacer(Modifier.width(8.dp))
                collapsedAction()
            }
        }
        if (expanded || (retained && ime > nav)) {
            Column(Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                .graphicsLayer { if (closing) translationY = editorHeight * (1f - progress) }
                .clip(TopContinuousCornerShape(22.dp))
                .background(surface)
                .clickable(interactionSource = null, indication = null) {}
                .padding(bottom = if (showEmoji && expanded) nav else maxOf(ime, nav))) {
                Column(Modifier.fillMaxWidth().onSizeChanged { editorHeight = it.height }.padding(vertical = 8.dp)) {
                    header()
                    Column(Modifier.padding(horizontal = 6.dp)) {
                        field()
                        toolbar()
                        status()
                    }
                }
                if (showEmoji && expanded) {
                    InlineCommentEmoji(onPickEmoji, Modifier.height((maxOf(keyboardHeight, ime) - nav).coerceAtLeast(160.dp)),
                        backgroundColor = surface, topFade = true)
                }
            }
        }
    }
}
