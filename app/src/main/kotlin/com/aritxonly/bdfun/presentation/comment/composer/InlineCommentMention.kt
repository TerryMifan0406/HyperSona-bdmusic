package com.aritxonly.bdfun.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.core.model.user.SearchUser
import com.aritxonly.teakui.chrome.TeakMotion
import kotlinx.coroutines.delay

@Composable
internal fun InlineCommentMentionArea(visible: Boolean, query: String, onSelect: (String, Long) -> Unit) {
    val animate = TeakMotion.enabled
    AnimatedVisibility(
        visible = visible,
        enter = if (animate) expandVertically(tween(220), expandFrom = Alignment.Bottom) + fadeIn(tween(160)) else EnterTransition.None,
        exit = if (animate) shrinkVertically(tween(180), shrinkTowards = Alignment.Bottom) + fadeOut(tween(120)) else ExitTransition.None,
    ) { InlineCommentMention(query, visible, onSelect) }
}

/** 在评论输入表面内搜索并选择真实用户，查询焦点始终留在键盘中。 */
@Composable
private fun InlineCommentMention(query: String, visible: Boolean, onSelect: (String, Long) -> Unit) {
    val colors = top.yukonga.miuix.kmp.theme.MiuixTheme.colorScheme
    val surface = composerSurfaceColor()
    val search = LocalVideoPageState.current.dependencies.comments.mentionUsers
    var users by remember { mutableStateOf(emptyList<SearchUser>()) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(query, visible) {
        if (!visible) return@LaunchedEffect
        loading = true
        failed = false
        if (query.isNotBlank()) delay(350)
        when (val result = search(query.trim())) {
            is Outcome.Success -> users = result.value
            is Outcome.Failure -> failed = true
        }
        loading = false
    }
    val nameHeight = with(LocalDensity.current) { 18.sp.toDp() }
    Box(Modifier.fillMaxWidth().height(52.dp + nameHeight)) {
        // 22dp 是原来输入区 6dp 加列表 16dp 的起始位置；放在内容里，滚动容器仍铺满面板。
        LazyRow(
            modifier = Modifier.fillMaxSize().drawWithCache {
                val fade = 22.dp.toPx().coerceAtMost(size.width / 2f)
                val endStart = size.width - fade
                val clear = surface.copy(alpha = 0f)
                val start = Brush.horizontalGradient(listOf(surface, clear), endX = fade)
                val end = Brush.horizontalGradient(listOf(clear, surface), startX = endStart, endX = size.width)
                val edgeSize = Size(fade, size.height)
                onDrawWithContent {
                    drawContent()
                    drawRect(start, size = edgeSize)
                    drawRect(end, topLeft = Offset(endStart, 0f), size = edgeSize)
                }
            },
            contentPadding = PaddingValues(start = 22.dp, end = 22.dp, top = 8.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(users, key = { it.mid }) { user ->
                Column(
                    Modifier.width(58.dp).clickable(interactionSource = null, indication = null) {
                        onSelect(user.name, user.mid)
                    },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    AsyncImage(user.face, contentDescription = null, modifier = Modifier.size(38.dp).clip(CircleShape).background(colors.surfaceVariant))
                    Spacer(Modifier.height(2.dp))
                    Text(user.name, color = colors.onBackground, style = TextStyle(fontSize = 11.sp, lineHeight = 16.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (users.isEmpty() && loading) items(5) {
                Box(Modifier.width(58.dp), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.size(38.dp).background(colors.surfaceVariant, CircleShape))
                }
            }
        }
        if (users.isEmpty() && !loading) {
            Text(if (failed) "搜索失败，请重试" else "没有找到用户",
                modifier = Modifier.padding(start = 22.dp, top = 8.dp),
                color = colors.onBackgroundVariant, fontSize = 12.sp)
        }
    }
}
