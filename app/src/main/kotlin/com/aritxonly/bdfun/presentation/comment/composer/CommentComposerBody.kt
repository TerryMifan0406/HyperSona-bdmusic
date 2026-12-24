package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.chrome.TeakChromeDefaults
import com.aritxonly.teakui.chrome.TeakComposerBackground
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentComposerBody(
    content: CommentComposerContent, actions: CommentComposerActions,
    material: CommentComposerMaterial, modifier: Modifier, expandedVideoStyle: Boolean, showSyncToDynamic: Boolean,
    collapsedAction: (@Composable () -> Unit)?,
    field: @Composable (Boolean) -> Unit,
) {
    if (expandedVideoStyle) {
        val raise = if (com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.bottomBarRaise)
            TeakChromeDefaults.RaisedBottomBarExtra else 0.dp
        CommentEditorSheet(
            expanded = content.snapshot.editing, showEmoji = content.snapshot.showEmoji, bottomRaise = raise,
            modifier = modifier,
            trigger = { ComposerTrigger("发一条友善的评论", actions::openEditor) },
            field = { field(true) },
            header = {
                val query = content.snapshot.inlineMentionQuery
                InlineCommentMentionArea(query != null, query.orEmpty(), actions::selectMention)
            },
            collapsedAction = collapsedAction ?: {
                val iconTint = if (MiuixTheme.colorScheme.onBackground.luminance() > 0.5f) Color.White else Color.Black
                com.aritxonly.teakui.material.TeakGlassIconButton(
                    onClick = actions::toggleEmojiFromBar, size = 46.dp,
                    recipe = material.recipe, backdrop = material.backdrop,
                ) {
                    com.aritxonly.teakui.icons.AppGlyph(
                        teakIcons.drawables.FaceGrinning,
                        iconTint, size = 19.dp)
                }
            },
            toolbar = { ExpandedCommentActions(content, actions, showSyncToDynamic) },
            onPickEmoji = actions::pickEmoji,
            status = {
                if (content.snapshot.failed || content.snapshot.uploading) {
                    Text(if (content.snapshot.uploading) "图片上传中…" else "发送失败，请确认已登录后重试",
                        color = MiuixTheme.colorScheme.onBackgroundVariant, fontSize = 11.sp,
                        modifier = Modifier.padding(start = 16.dp, top = 5.dp))
                }
            },
        )
        return
    }
    val showEmoji = content.snapshot.showEmoji
    val uploading = content.snapshot.uploading
    val failed = content.snapshot.failed
    val colors = MiuixTheme.colorScheme
    val density = LocalDensity.current
    val imeBottom = WindowInsets.ime.getBottom(density)
    val imeDp = with(density) { imeBottom.toDp().value }
    val navDp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding().value
    val raiseDp = if (com.aritxonly.bdfun.feature.settings.presentation.LocalSettingsBindings.current.bottomBarRaise) {
        TeakChromeDefaults.RaisedBottomBarExtra.value
    } else {
        0f
    }
    // 跟随系统 IME inset（不做自定义动画）；未开导航条时按设置额外抬高。
    val animatedBottom = if (imeDp > navDp) imeDp else navDp + raiseDp


    Box(modifier = modifier.fillMaxWidth()) {
        TeakComposerBackground()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = animatedBottom.dp, start = 12.dp, end = 12.dp)
                .padding(vertical = 8.dp),
        ) {
            if (showEmoji) {
                EmojiPanel(
                    onPick = actions::pickEmoji,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
            }

            CommentComposerRow(content, actions, material, field, expandedVideoStyle)
            if (failed || uploading) {
                Text(
                    text = if (uploading) "图片上传中…" else "发送失败，请确认已登录后重试",
                    color = if (uploading) colors.onBackgroundVariant else MaterialTheme.colorScheme.error,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 16.dp, top = 5.dp),
                )
            }
        }
    }
}
