package com.aritxonly.bdfun.ui

import android.text.Selection
import android.text.Spannable
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.doOnLayout

@Composable
internal fun DescriptionSelectionText(
    body: String, color: Color, modifier: Modifier, onSelectionClosed: () -> Unit,
) {
    val close = rememberUpdatedState(onSelectionClosed)
    val lineHeightPx = with(LocalDensity.current) { 18.sp.roundToPx() }
    AndroidView(modifier = modifier, factory = { context ->
        TextView(context).apply {
            textSize = 12f
            lineHeight = lineHeightPx
            includeFontPadding = false
            setPadding(0, 0, 0, 0)
            setTextColor(color.toArgb())
            setTextIsSelectable(true)
            setText(body, TextView.BufferType.SPANNABLE)
            showSoftInputOnFocus = false
            customSelectionActionModeCallback = object : ActionMode.Callback {
                override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                    post {
                        val content = text as? Spannable ?: return@post
                        Selection.setSelection(content, 0, content.length)
                        mode.invalidateContentRect()
                    }
                    return true
                }

                override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = false
                override fun onActionItemClicked(mode: ActionMode, item: MenuItem) = false
                override fun onDestroyActionMode(mode: ActionMode) { close.value() }
            }
            doOnLayout {
                requestFocus()
                val content = text as? Spannable
                if (content != null) Selection.setSelection(content, 0, content.length)
                performLongClick()
            }
        }
    })
}
