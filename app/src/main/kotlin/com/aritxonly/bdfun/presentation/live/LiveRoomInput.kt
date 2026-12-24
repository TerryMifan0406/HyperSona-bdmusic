package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings
import com.aritxonly.teakui.material.teakMediaControlMaterial
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.icons.AppGlyph
import com.kyant.shapes.Capsule

@Composable
internal fun liveInputBottomRaise() =
    if (LocalSettingsBindings.current.bottomBarRaise) TeakChromeDefaults.RaisedBottomBarExtra else 0.dp

@Composable
internal fun BoxScope.LiveInputBar(
    onSend: (String) -> Unit,
    onLike: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val inputState = remember { LiveInputStateHolder() }
    var text by inputState::text
    var editing by remember { mutableStateOf(false) }
    var emoji by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun close() { editing = false; emoji = false; focus.clearFocus(); keyboard?.hide() }
    fun send() {
        val value = text.trim()
        if (value.isEmpty()) return
        onSend(value)
        text = ""
        close()
    }
    BackHandler(enabled = editing, onBack = ::close)
    ComposerImeDismissEffect(editing, emoji, ::close)
    LaunchedEffect(editing, emoji) {
        if (editing && !emoji) {
            withFrameNanos { }
            runCatching { requester.requestFocus() }
            keyboard?.show()
        }
    }
    FullscreenCommentTheme {
        CommentEditorScrim(editing, emoji, ::close)
        CommentEditorSheet(
            expanded = editing, showEmoji = emoji, bottomRaise = liveInputBottomRaise(), modifier = modifier,
            trigger = {
                Box(Modifier.fillMaxWidth().height(44.dp).teakMediaControlMaterial(Capsule(), Color.Black.copy(alpha = 0.48f))
                    .clip(Capsule())
                    .clickable(interactionSource = null, indication = null) { editing = true }
                    .padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                    Text("发一条友善的弹幕", color = Color.White.copy(alpha = 0.45f), style = ComposerTextStyle)
                }
            },
            collapsedAction = {
                Box(Modifier.size(44.dp).teakMediaControlMaterial(CircleShape, Color.Black.copy(alpha = 0.48f)).clip(CircleShape)
                    .clickable(onClick = onLike), contentAlignment = Alignment.Center) {
                    AppGlyph(teakIcons.drawables.like(false), size = 18.dp,
                        tint = Color.White.copy(alpha = 0.85f), contentDescription = "点赞")
                }
            },
            field = {
                Box(Modifier.fillMaxWidth().heightIn(min = 116.dp, max = 160.dp)
                    .background(composerSurfaceColor(), ContinuousCornerShape(18.dp))) {
                    BasicTextField(value = text, onValueChange = { text = it }, singleLine = true,
                        textStyle = ComposerTextStyle.copy(color = Color.White), cursorBrush = SolidColor(BrandPink),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(requester).padding(16.dp),
                        decorationBox = { inner -> Box {
                            if (text.isEmpty()) Text("发一条友善的弹幕", color = Color.White.copy(alpha = 0.45f), style = ComposerTextStyle)
                            inner()
                        } })
                }
            },
            toolbar = {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    ComposerIconButton(kind = ComposerIcon.Emoji, tint = Color.White.copy(alpha = 0.75f), onClick = {
                        emoji = !emoji
                        if (emoji) keyboard?.hide()
                    })
                    Spacer(Modifier.weight(1f))
                    ComposerPublishButton("发送", text.isNotBlank(), ::send)
                }
            },
            onPickEmoji = { text += it }, status = {},
        )
    }
}

internal tailrec fun Context.findLiveActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is ContextWrapper -> baseContext.findLiveActivity()
    else -> null
}
