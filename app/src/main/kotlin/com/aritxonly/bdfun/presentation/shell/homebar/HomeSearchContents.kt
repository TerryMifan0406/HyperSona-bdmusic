package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons


import com.aritxonly.teakui.chrome.TeakChromeDefaults
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.Role
import com.aritxonly.teakui.LocalTeakThemeMode
import com.aritxonly.teakui.ThemeMode
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
internal fun androidx.compose.foundation.layout.BoxScope.HomeSearchContents(search: HomeTopBarSearch,
    actions: HomeTopBarActions, material: HomeTopBarMaterial) {
    val searchActive = search.active
    val searchResultsVisible = search.resultsVisible
    val searchInteraction = material.searchInteraction
    val onOpenSearchPage = actions.onOpenSearchPage
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = if (searchActive) TeakChromeDefaults.currentTopBarButtonSize else 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = teakIcons.Search,
            contentDescription = "搜索",
            tint = MiuixTheme.colorScheme.onBackgroundVariant,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        if (searchActive) {
            HomeSearchEditor(search, actions)
        } else {
            Text(
                text = "搜索歌手或曲名",
                color = MiuixTheme.colorScheme.onBackgroundVariant,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
    if (searchActive && searchResultsVisible) {
        Box(Modifier.matchParentSize().padding(end = TeakChromeDefaults.currentTopBarButtonSize).clickable(
            interactionSource = searchInteraction, indication = null, onClick = onOpenSearchPage,
        ))
    }
    if (searchActive && search.query.isNotEmpty()) {
        val button = Modifier.align(Alignment.CenterEnd).size(TeakChromeDefaults.currentTopBarButtonSize)
        val glyph: @Composable () -> Unit = {
            Icon(teakIcons.SearchCleanup, "清空搜索", tint = MiuixTheme.colorScheme.onBackgroundVariant,
                modifier = Modifier.size(TeakChromeDefaults.currentTopBarIconSize))
        }
        if (LocalTeakThemeMode.current == ThemeMode.Origin) {
            Box(button.clickable(interactionSource = null, indication = null, role = Role.Button, onClick = actions.onClearQuery),
                contentAlignment = Alignment.Center) { glyph() }
        } else {
            androidx.compose.material3.IconButton(onClick = actions.onClearQuery, modifier = button, content = glyph)
        }
    }
}
