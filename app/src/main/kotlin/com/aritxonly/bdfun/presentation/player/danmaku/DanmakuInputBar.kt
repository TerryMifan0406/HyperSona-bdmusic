package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.feature.video.application.FullscreenDanmakuComposerStateHolder
import com.aritxonly.teakui.icons.AppGlyph
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun DanmakuInputBar(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val page = LocalVideoPageState.current
    val viewer = com.aritxonly.bdfun.AppGraph.session.value
    val ui = remember { FullscreenDanmakuComposerStateHolder() }
    val state by ui.state.collectAsState()
    val requester = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    DisposableEffect(ui) { onDispose { ui.close() } }
    val closeTokenAtOpen = remember { page.danmakuInputClose }
    LaunchedEffect(page.danmakuInputClose) {
        if (page.danmakuInputClose != closeTokenAtOpen) onDismiss()
    }
    ComposerImeDismissEffect(editing = true, auxiliary = false, dismiss = onDismiss)
    LaunchedEffect(Unit) { delay(80); runCatching { requester.requestFocus() }; keyboard?.show() }
    fun submit() {
        ui.submitStyled(page.styledDanmakuSender, scope, onDismiss, {
            focus.clearFocus()
            keyboard?.hide()
            onDismiss()
        }, keepOnFailure = true)
    }
    val composer = PlayerDanmakuComposePorts(
        { page.styledDanmakuSender }, viewer?.vip == true,
        viewer != null && viewer.mid > 0 && viewer.mid == page.danmakuOwnerMid,
    )
    val colors = MiuixTheme.colorScheme
    CommentEditorSheet(
        expanded = true, showEmoji = false, bottomRaise = 0.dp, modifier = modifier,
        trigger = {},
        field = {
            Box(Modifier.fillMaxWidth().heightIn(min = 116.dp, max = 160.dp)
                .background(composerSurfaceColor(), ContinuousCornerShape(18.dp))) {
                BasicTextField(
                    value = state.text, onValueChange = ui::edit, singleLine = true,
                    textStyle = ComposerTextStyle.copy(color = colors.onBackground, fontSize = CommentTypography.bodySize, lineHeight = CommentTypography.bodyLineHeight),
                    cursorBrush = SolidColor(BrandPink),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { submit() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(requester).padding(horizontal = 16.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        Box {
                            if (state.text.isEmpty()) Text("发个友善的弹幕见证当下", color = colors.onBackgroundVariant, style = ComposerTextStyle)
                            inner()
                        }
                    },
                )
            }
        },
        collapsedAction = {},
        toolbar = {
            Column(Modifier.fillMaxWidth().heightIn(max = 180.dp).verticalScroll(rememberScrollState())) {
                ComposerInputSettings(ui, composer, colors.onBackgroundVariant)
                Box(Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null,
                    enabled = state.text.isNotBlank() && !state.sending) { submit() }.padding(8.dp),
                    contentAlignment = Alignment.CenterEnd) {
                    AppGlyph(teakIcons.drawables.SendHorizontalFilled, size = 20.dp,
                        tint = if (state.text.isBlank() || state.sending) colors.onBackgroundVariant else BrandPink)
                }
            }
        },
        onPickEmoji = {},
        status = {
            if (state.failed) Text("发送失败，请确认已登录后重试", color = colors.onBackgroundVariant,
                fontSize = 11.sp, modifier = Modifier.padding(start = 16.dp, top = 5.dp))
        },
    )
}
