package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.teakui.icons.AppGlyph
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoCollectionHeader(title: String, count: Int, currentIndex: Int, onClick: () -> Unit) {
    val tapFeedback = com.aritxonly.teakui.theme.rememberTeakTapFeedback()
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null) { tapFeedback(); onClick() }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(teakIcons.Playlist, colors.onBackground, size = 18.dp)
        Spacer(Modifier.width(8.dp))
        Text("合集 · $title", color = colors.onBackground, fontSize = 13.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(6.dp))
        CollectionPulse(colors.onBackgroundVariant)
        Spacer(Modifier.width(4.dp))
        Text("${currentIndex + 1}/$count", color = colors.onBackgroundVariant, fontSize = 11.sp,
            maxLines = 1, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End)
        Spacer(Modifier.width(4.dp))
        AppGlyph(teakIcons.ChevronForward, colors.onBackgroundVariant, size = 17.dp)
    }
}
