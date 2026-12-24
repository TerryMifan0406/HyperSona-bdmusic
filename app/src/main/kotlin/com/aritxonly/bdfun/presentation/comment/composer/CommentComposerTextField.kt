package com.aritxonly.bdfun.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.navigateToSpace
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun CommentComposerTextField(content: CommentComposerContent, actions: CommentComposerActions,
    expanded: Boolean = false) {
    val inputStyle = if (expanded) ComposerTextStyle.copy(fontSize = CommentTypography.bodySize, lineHeight = CommentTypography.bodyLineHeight) else ComposerTextStyle
    val colors = MiuixTheme.colorScheme
    val context = LocalContext.current
    val draft = content.snapshot.draft
    val emotes = LocalRichTextDependencies.current.emotes
    LaunchedEffect(emotes) { emotes.ensure() }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    val pendingPreview = content.pendingPreview
    val focusRequester = content.focusRequester
    val placeholderText = content.replyName?.let { name ->
        val excerpt = content.replyMessage.takeIf { expanded && it.isNotBlank() }
        "回复 @$name：" + excerpt?.let { "（$it）" }.orEmpty()
    } ?: "发一条友善的评论"
    var field by remember { mutableStateOf(TextFieldValue(draft, selection = TextRange(draft.length))) }
    LaunchedEffect(draft) {
        if (field.text != draft) field = TextFieldValue(draft, selection = TextRange(draft.length))
    }
    val mentions = content.snapshot.mentionTokens
    val transformation = remember(field.text, emotes.byText, mentions, colors.primary) {
        ComposerEmoteTransformation(field.text, emotes.byText, mentions, colors.primary)
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                end = if (expanded) 0.dp else (8f + 64f +
                    (if (pendingPreview != null) 30f else 0f)).dp,
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = field,
            onValueChange = { field = actions.editDraft(field, it) },
            visualTransformation = transformation,
            onTextLayout = { textLayout = it },
            singleLine = false,
            maxLines = 5,
            textStyle = inputStyle.copy(color = colors.onBackground),
            cursorBrush = SolidColor(BrandPink),
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(focusRequester)
                .onFocusChanged { actions.focusChanged(it.isFocused) },

            decorationBox = { inner ->
                Box(Modifier.padding(
                    top = if (expanded) 12.dp else 13.dp, bottom = 13.dp,
                    start = 16.dp, end = if (expanded) 16.dp else 0.dp,
                )) {
                    ComposerEmoteDecoration(transformation, textLayout, field.selection.end, placeholder = {
                        if (field.text.isEmpty()) {
                            Text(
                                text = placeholderText,
                                color = if (expanded) colors.onBackgroundVariant
                                else if (com.aritxonly.teakui.theme.LocalTeakControlEmphasis.current) {
                                    colors.onBackground.copy(alpha = 0.78f)
                                } else colors.onBackgroundVariant,
                                // 和输入态使用同一套字体度量，避免一输入文字就像换了个更细的输入框。
                                style = inputStyle,
                                maxLines = if (expanded) 3 else 1,
                            )
                        }
                    }, inner = inner, onMention = { navigateToSpace(context, it) })
                }
            },
        )
    }
}
