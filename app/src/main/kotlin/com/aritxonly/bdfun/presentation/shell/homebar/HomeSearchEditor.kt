package com.aritxonly.bdfun.ui


import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
internal fun androidx.compose.foundation.layout.RowScope.HomeSearchEditor(search: HomeTopBarSearch, actions: HomeTopBarActions) {
    val searchResultsVisible = search.resultsVisible
    val searchQuery = search.query
    val onQueryChange = actions.onQueryChange
    val onSubmitSearch = actions.onSubmitSearch
    val focusRequester = remember { FocusRequester() }
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    var hasShownResults by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf(TextFieldValue(searchQuery, TextRange(searchQuery.length))) }
    val currentEditor = if (editor.text == searchQuery) editor else {
        TextFieldValue(searchQuery, TextRange(searchQuery.length))
    }
    SideEffect { if (editor.text != searchQuery) editor = currentEditor }
    LaunchedEffect(searchResultsVisible, search.focusRequested) {
        if (searchResultsVisible) {
            hasShownResults = true
            // 提交搜索后进入结果页：主动退出输入框并收起输入法。
            focusManager.clearFocus()
            keyboard?.hide()
        } else if (search.focusRequested || (!hasShownResults && search.autoFocus)) {
            if (search.focusRequested) {
                editor = TextFieldValue(searchQuery, TextRange(searchQuery.length))
            }
            runCatching { focusRequester.requestFocus() }
            keyboard?.show()
            if (search.focusRequested) actions.onFocusRequestConsumed()
        }
    }
    BasicTextField(
        value = currentEditor,
        onValueChange = { value ->
            editor = value
            if (value.text != searchQuery) onQueryChange(value.text)
        },
        singleLine = true,
        textStyle = ComposerTextStyle.copy(
            color = MiuixTheme.colorScheme.onBackground,
        ),
        cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch() }),
        modifier = Modifier.weight(1f).focusRequester(focusRequester),
        decorationBox = { innerTextField ->
            if (searchQuery.isEmpty()) {
                Text(
                    text = search.placeholder,
                    color = MiuixTheme.colorScheme.onBackgroundVariant,
                    style = ComposerTextStyle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            innerTextField()
        },
    )
}
