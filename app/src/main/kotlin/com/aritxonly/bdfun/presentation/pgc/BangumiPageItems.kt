package com.aritxonly.bdfun.presentation.pgc

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.core.model.pgc.BangumiCard
import com.aritxonly.bdfun.presentation.pgc.BangumiPageStateHolder
import com.aritxonly.bdfun.presentation.common.FullBleedRow
import com.aritxonly.bdfun.presentation.common.discover.DiscoverErrorState
import com.aritxonly.bdfun.presentation.common.discover.DiscoverSectionTitle
import com.aritxonly.bdfun.ui.FeedCardShape
import com.aritxonly.bdfun.ui.TeakLoading
import com.aritxonly.bdfun.ui.rememberImageRequest
import kotlinx.coroutines.launch
import com.aritxonly.bdfun.ui.reuseMediaCardLayer
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 第一项固定是「最近追番/最近追剧」：即使列表为空/还在加载也保留这一节，
 *  这样网格的第 0 项永远不变，进页面就锚在顶部，不会因为数据晚到被带到榜单上。 */
internal fun LazyGridScope.bangumiFollowSection(
    state: BangumiPageStateHolder,
    context: android.content.Context,
    sidePadding: androidx.compose.ui.unit.Dp = 10.dp,
    title: String = "最近追番",
    endPadding: androidx.compose.ui.unit.Dp = sidePadding,
) {
    item(key = "pgc-follow", span = { GridItemSpan(maxLineSpan) }) {
        Column {
            BangumiSectionTitle(title)
            if (state.following.isNotEmpty()) {
                FullBleedRow(
                    sidePadding = sidePadding,
                    endPadding = endPadding,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalPadding = 1.dp,
                ) {
                    items(state.following, key = { it.seasonId }) { item ->
                        Box(Modifier.width(104.dp)) {
                            BangumiCardItem(item) { openBangumi(context, item.seasonId) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

internal fun LazyGridScope.bangumiPageStateItems(
    state: BangumiPageStateHolder,
    scope: kotlinx.coroutines.CoroutineScope,
) {
    if (state.cards.isEmpty() && state.loading) {
        item(key = "pgc-loading", span = { GridItemSpan(maxLineSpan) }) {
            com.aritxonly.teakui.chrome.TeakLoadingArea()
        }
    }
    state.error?.let { message ->
        if (state.cards.isNotEmpty()) return@let
        item(key = "pgc-error", span = { GridItemSpan(maxLineSpan) }) {
            DiscoverErrorState(message) {
                state.retry()
                scope.launch { state.refresh() }
            }
        }
    }
}

/** 番剧卡片：3:4 长封面，「xx万追番」在封面左下，UP 主位置换成「全xx话」。 */
@Composable
internal fun BangumiCardItem(item: BangumiCard, onClick: () -> Unit) {
    val colors = MiuixTheme.colorScheme
    Column(
        modifier = Modifier
            .reuseMediaCardLayer()
            .clip(FeedCardShape)
            .background(colors.surfaceContainer)
            .clickable(interactionSource = null, indication = null, onClick = onClick),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(3f / 4f)
                .background(colors.surfaceContainerHigh),
        ) {
            AsyncImage(
                model = rememberImageRequest(item.cover),
                contentDescription = item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(56.dp)
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0x99000000)))),
            )
            if (item.followText.isNotBlank()) {
                Text(
                    text = item.followText,
                    color = Color.White,
                    fontSize = 10.sp,
                    lineHeight = 11.sp,
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 5.dp),
                )
            }
            // 角标统一在右上；接口给了其它角标时优先显示它，顶掉大会员。
            val textBadge = item.badge.takeIf { it.isNotBlank() && !it.contains("会员") }
            if (textBadge != null) BangumiTextBadge(textBadge)
            else if (item.vip) BangumiVipBadge()
        }
        Column(Modifier.padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp)) {
            Text(
                text = item.title,
                color = colors.onBackground,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                fontSize = 12.5.sp,
                lineHeight = 16.5.sp,
                modifier = Modifier.heightIn(min = 33.dp),
            )
            Spacer(Modifier.height(2.dp))
            // 固定高度：没有「全x话」的卡片也留出同样空间，保证一排卡片底边齐平。
            Box(Modifier.height(18.dp), contentAlignment = Alignment.CenterStart) {
                if (item.indexShow.isNotBlank()) {
                    Text(
                        text = item.indexShow,
                        color = colors.onBackgroundVariant,
                        fontSize = 10.5.sp,
                        lineHeight = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** 与个人主页完全同款：品牌粉胶囊 + 白字。 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.BangumiVipBadge() {
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .clip(CircleShape)
            .background(BrandPink)
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text("大会员", color = Color.White, fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1)
    }
}

/** 接口 badge（如「独家」）：与大会员角标同一套胶囊，只按文案换底色，避免两套样式。 */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.BangumiTextBadge(text: String) {
    Box(
        modifier = Modifier
            .align(Alignment.TopEnd)
            .padding(6.dp)
            .clip(CircleShape)
            .background(bangumiBadgeColor(text))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    ) {
        Text(text, color = Color.White, fontSize = 8.5.sp, lineHeight = 11.sp, maxLines = 1)
    }
}

/** 标签色按文案匹配：独家橙、限时免费红、新作蓝、超前紫，其余用青绿，避免灰色。 */
private fun bangumiBadgeColor(text: String): Color = when {
    text.contains("独家") -> Color(0xFFE65100)
    text.contains("限免") || text.contains("免费") -> Color(0xFFC62828)
    text.contains("新作") -> Color(0xFF1565C0)
    text.contains("超前") -> Color(0xFF6A1B9A)
    text.contains("会员") -> BrandPink
    else -> Color(0xFF00897B)
}

/**
 * 打开番剧/影视：带 season_id（可选 ep_id）进视频详情页。
 *
 * 详情页自己按季拉一次 `/pgc/view/web/season`，再按 ep_id 选首播/续看集；
 * 这里如果先把 season 拉一遍只为取首集 bvid，老番（上千集）会白白多下载一整季。
 * 动态卡能拿到具体 EP 时一定要把 ep_id 带上，否则详情页只能回退到用户续看/第一集。
 */
internal fun openBangumi(context: android.content.Context, seasonId: Long, epId: Long = 0L) {
    if (seasonId <= 0L) return
    // 快照只用来占位入口标识；标题/封面/剧集在详情返回后替换。
    val snapshot = com.aritxonly.bdfun.core.model.video.VideoItem(
        bvid = "",
        aid = 0L,
        title = "",
        cover = "",
        ownerName = "",
        ownerFace = "",
        ownerMid = 0L,
        play = 0L,
        danmaku = 0L,
        duration = 0,
        pubdate = 0L,
    )
    runCatching {
        context.startActivity(
            com.aritxonly.bdfun.navigation.createRouteIntent(
                context,
                com.aritxonly.bdfun.core.navigation.Route.Video(
                    bvid = "",
                    aid = 0L,
                    snapshot = snapshot,
                    seasonId = seasonId,
                    epId = epId,
                ),
            ),
        )
    }.onFailure {
        android.widget.Toast.makeText(context, "无法打开番剧", android.widget.Toast.LENGTH_SHORT).show()
    }
}


/** 番剧打开动作：不再需要请求首集，直接带 seasonId 进详情页。 */
@androidx.compose.runtime.Composable
internal fun rememberBangumiOpener(context: android.content.Context): (Long) -> Unit =
    androidx.compose.runtime.remember(context) {
        { seasonId: Long -> openBangumi(context, seasonId) }
    }
