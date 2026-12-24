package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.hyperDarkColors
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun rememberVideoDetailTailSlots(): VideoDetailTailSlots = remember {
    VideoDetailTailSlots(
        sheetHeight = { rememberVideoSheetMaxHeight(LocalVideoPageState.current.playerBottomPx, false) },
        cover = { cover, modifier ->
            AsyncImage(model = rememberImageRequest(cover), contentDescription = null,
                contentScale = ContentScale.Crop, modifier = modifier)
        },
        relatedRow = { item, onClick -> RelatedRow(item = item, onClick = onClick) },
        collectionRow = { episode, active, onClick ->
            val item = com.aritxonly.bdfun.core.model.video.VideoItem(
                episode.bvid, episode.aid, episode.title, episode.cover, "", "", 0L,
                episode.play, episode.danmaku, episode.duration, episode.pubdate,
            )
            val background = if (active) MiuixTheme.colorScheme.primary.copy(alpha = 0.10f)
                else androidx.compose.ui.graphics.Color.Transparent
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier
                    .background(background, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
            ) {
                CompositionLocalProvider(LocalVideoCardMorphMenu provides null) {
                    RelatedRow(item, onClick, metaLabel = if (episode.pubdate > 0) formatDate(episode.pubdate) else "未知日期",
                        horizontalPadding = 0.dp, animateOpen = false)
                }
            }
        },
    )
}

internal val playerEndedRecommendationSlots = PlayerEndedRecommendationSlots(
    relatedRow = { item, onClick ->
        MiuixTheme(colors = hyperDarkColors()) {
            // 整行都用作播放入口，包含署名和原菜单位置。
            CompositionLocalProvider(LocalVideoCardMorphMenu provides null) {
                RelatedRow(item = item, onClick = onClick, horizontalPadding = 0.dp, fromPlaybackEnd = true)
            }
        }
    },
    gridCard = { item, modifier, surface, onClick ->
        PlayerVideoCard(item, modifier, surface, onClick)
    },
)

@Composable
internal fun PlayerVideoCard(
    item: com.aritxonly.bdfun.core.model.video.VideoItem,
    modifier: androidx.compose.ui.Modifier,
    surface: androidx.compose.ui.graphics.Color,
    onClick: () -> Unit,
) {
    MiuixTheme(colors = hyperDarkColors().copy(surfaceContainer = surface)) {
        CompositionLocalProvider(LocalVideoCardMorphMenu provides null) {
            VideoGridCard(video = item, modifier = modifier, onClick = onClick)
        }
    }
}
