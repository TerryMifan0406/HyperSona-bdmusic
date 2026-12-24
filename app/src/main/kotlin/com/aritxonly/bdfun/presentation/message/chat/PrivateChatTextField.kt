package com.aritxonly.bdfun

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
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.unit.dp
import com.aritxonly.bdfun.ui.CommentTypography
import com.aritxonly.bdfun.ui.ComposerTextStyle
import com.aritxonly.bdfun.ui.ComposerEmoteTransformation
import com.aritxonly.bdfun.ui.ComposerEmoteDecoration
import com.aritxonly.bdfun.ui.LocalRichTextDependencies
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun PrivateChatTextField(
    content: PrivateChatComposerContent, actions: PrivateChatComposerActions,
    expanded: Boolean = false, onFocused: () -> Unit = {}, fieldModifier: Modifier = Modifier,
) {
    val draft = content.draft
    val emotes = LocalRichTextDependencies.current.emotes
    LaunchedEffect(emotes) { emotes.ensure() }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var field by remember { mutableStateOf(TextFieldValue(draft, selection = TextRange(draft.length))) }
    LaunchedEffect(draft) {
        if (field.text != draft) field = TextFieldValue(draft, selection = TextRange(draft.length))
    }
    val transformation = remember(field.text, emotes.byText) { ComposerEmoteTransformation(field.text, emotes.byText) }
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 13.dp, bottom = 13.dp, start = 16.dp, end = if (expanded) 16.dp else 72.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicTextField(
            value = field,
            onValueChange = { field = it; actions.onDraftChange(it.text) },
            modifier = fieldModifier.fillMaxWidth().onFocusChanged { if (it.isFocused) onFocused() },
            visualTransformation = transformation,
            onTextLayout = { textLayout = it },
            singleLine = false,
            maxLines = 5,
            textStyle = ComposerTextStyle.copy(color = colors.onBackground, fontSize = if (expanded) CommentTypography.bodySize else ComposerTextStyle.fontSize, lineHeight = if (expanded) CommentTypography.bodyLineHeight else ComposerTextStyle.lineHeight),
            cursorBrush = SolidColor(colors.primary),
            decorationBox = { inner ->
                ComposerEmoteDecoration(transformation, textLayout, field.selection.end, placeholder = {
                    if (field.text.isEmpty()) {
                        Text(
                            text = "发个消息聊聊呗",
                            color = colors.onBackgroundVariant,
                            style = ComposerTextStyle,
                            maxLines = 1,
                        )
                    }
                }, inner = inner)
            },
        )
    }
}
