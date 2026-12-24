package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.shape.CircleShape
import com.aritxonly.bdfun.BrandPink
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.TeakIcons
import com.aritxonly.teakui.icons.lucide.Award
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.bdfun.AppGraph
import com.aritxonly.bdfun.core.common.Outcome
import com.aritxonly.bdfun.data.SearchUser
import com.aritxonly.bdfun.data.VideoItem
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.theme.MiuixTheme

internal fun LazyGridScope.popularSearchUserItems(
    users: List<SearchUser>, onOpenUser: (SearchUser) -> Unit, onOpenVideo: (VideoItem) -> Unit,
) {
    // 首项始终存在且 key 不变：UP 异步到达时，顶部自然展开，已滚动的用户仍由视频 key 锚定。
    item(key = "popular-users", span = { GridItemSpan(maxLineSpan) }) {
        Column(
            modifier = Modifier.padding(top = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (users.isEmpty()) Spacer(Modifier.height(1.dp))
            users.forEachIndexed { index, user ->
                androidx.compose.runtime.key(user.mid) { PopularSearchUser(user, onOpenUser, onOpenVideo, index == users.lastIndex) }
            }
        }
    }
}

@Composable
private fun PopularSearchUser(user: SearchUser, onOpenUser: (SearchUser) -> Unit, onOpenVideo: (VideoItem) -> Unit, last: Boolean) {
    val colors = MiuixTheme.colorScheme
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null) { onOpenUser(user) }, verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp)) {
                AsyncImage(rememberImageRequest(user.face), user.name, Modifier.fillMaxSize().clip(CircleShape))

            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(user.name, color = colors.onBackground, fontSize = 14.sp, lineHeight = 17.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                    if (user.level in 1..6) {
                        Spacer(Modifier.width(4.dp))
                        com.aritxonly.bdfun.UserLevelBadge(user.level, Modifier.size(width = 20.dp, height = 9.dp))
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    com.aritxonly.bdfun.design.UserStatValue(formatCount(user.fans), com.aritxonly.bdfun.design.UserStatKind.Fans, colors.onBackgroundVariant, 11.sp, lineHeight = 14.sp)
                    com.aritxonly.bdfun.design.UserStatValue(formatCount(user.videos), com.aritxonly.bdfun.design.UserStatKind.Videos, colors.onBackgroundVariant, 11.sp, lineHeight = 14.sp)
                }
                if (user.officialDesc.isNotBlank()) Row(verticalAlignment = Alignment.CenterVertically) {
                    AppGlyph(TeakIcons.Award, tint = androidx.compose.ui.graphics.Color(0xFFB8860B),
                        size = with(androidx.compose.ui.platform.LocalDensity.current) { 11.sp.toDp() },
                        modifier = Modifier.offset(x = (-1).dp))
                    Spacer(Modifier.width(3.dp))
                    Text(user.officialDesc, color = colors.onBackgroundVariant, fontSize = 11.sp,
                        lineHeight = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            SearchFollowButton(user)
        }
        if (user.relatedVideos.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                user.relatedVideos.take(3).forEach { video ->
                    Box(Modifier.weight(1f)) {
                        val density = androidx.compose.ui.platform.LocalDensity.current
                        androidx.compose.runtime.CompositionLocalProvider(
                            androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(
                                density.density * (2f / 3f), density.fontScale,
                            ),
                        ) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalGridCardStyle provides GridCardStyle(
                                    // 在原来的 10%/15% 基础上再放大 10%；卡片外框比例由固定行高保持。
                                    textScale = 1.21f,
                                    metricsScale = 1.265f,
                                    showDanmaku = false,
                                ),
                            ) {
                                VideoGridCard(video, { onOpenVideo(video) }, metadata = VideoGridMetadata.Date)
                            }
                        }
                    }
                }
                repeat((3 - user.relatedVideos.size).coerceAtLeast(0)) { Spacer(Modifier.weight(1f)) }
            }
        }
        // 链接行上下留白都按 18dp 对齐，量的是真实可见边缘：
        // 上方是「卡片底边 → 文字」，取 top = 18dp；
        // 下方分两种：后面接下一个 UP 时,行距 12dp + bottom 6dp = 18dp；
        // 最后一个 UP 后面是结果行,行本身还有 6dp 内边距，所以 bottom 取 0,否则会多出 6dp。
        Row(
            Modifier.fillMaxWidth().clickable(interactionSource = null, indication = null) {
                com.aritxonly.bdfun.navigateToSubmissions(context, user.mid)
            }.padding(top = 18.dp, bottom = if (last) 0.dp else 6.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("查看全部${user.videos}个视频", color = colors.onBackgroundVariant, fontSize = 12.sp)
            Spacer(Modifier.width(4.dp))
            AppGlyph(teakIcons.ArrowRight, colors.onBackgroundVariant, size = 12.dp)
        }
    }
}

@Composable
internal fun SearchFollowButton(user: SearchUser) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = MiuixTheme.colorScheme
    var followed by androidx.compose.runtime.saveable.rememberSaveable(user.mid, user.followed) {
        mutableStateOf(user.followed == true)
    }
    var busy by remember(user.mid) { mutableStateOf(false) }
    com.aritxonly.bdfun.design.FollowChip(
        followed = followed, surface = colors.surfaceContainerHigh, accent = BrandPink,
        secondary = colors.onBackgroundVariant, enabled = !busy, onClick = {
            busy = true
        scope.launch {
                val target = !followed
                try {
                    when (AppGraph.videoActions.follow(user.mid, target)) {
                        is Outcome.Success -> followed = target
                        is Outcome.Failure -> android.widget.Toast.makeText(context,
                            "关注操作失败，请检查登录状态", android.widget.Toast.LENGTH_SHORT).show()
                    }
                } finally { busy = false }
            }
        },
    )
}
