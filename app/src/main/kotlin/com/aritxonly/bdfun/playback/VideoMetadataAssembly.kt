package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.bdfun.openInAppWebPage

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import coil.compose.AsyncImage
import com.aritxonly.bdfun.BrandPink
import com.aritxonly.bdfun.navigateToVideoByBvid
import com.aritxonly.bdfun.navigateToSpace

internal class VideoMetadataAssembly(val appearance: VideoMetadataAppearance, val slots: VideoMetadataSlots)

/** 图片、资源及链接策略沿用app实现，视频模块只负责原有正文布局与交互。 */
@Composable
internal fun rememberVideoMetadataAssembly(): VideoMetadataAssembly {
    val context = LocalContext.current
    val glyphs = teakIcons.drawables
    val icons = remember(glyphs) {
        VideoActionIcons(
            like = glyphs.like(true),
            dislike = glyphs.dislike(true),
            coin = glyphs.CoinsFilled,
            favorite = glyphs.StarFilled,
            share = TeakIcon.Share,
        )
    }
    val slots = remember(context) {
        VideoMetadataSlots(
            avatar = { face, modifier ->
                AsyncImage(model = rememberImageRequest(face), contentDescription = null,
                    contentScale = ContentScale.Crop, modifier = modifier)
            },
            metric = { play, color, size -> MetricGlyph(play = play, color = color, size = size) },
            links = { text, linkColor, mentions ->
                val titles = rememberBiliLinkTitles(text)
                val linkContext = LocalContext.current
                VideoDescriptionLinks(titles to mentions) { segment ->
                    linkifyText(segment, linkColor, titles,
                        onOpenVideo = { navigateToVideoByBvid(linkContext, it) },
                        mentions = mentions,
                        onOpenUser = { navigateToSpace(linkContext, it) },
                        onOpen = { openInAppWebPage(linkContext, it) })
                }
            },
            copyText = { text ->
                context.copyToClipboard("BV 号", text)
                context.showToast("已复制")
            },
            activity = context.findHostActivity(),
        )
    }
    return VideoMetadataAssembly(VideoMetadataAppearance(BrandPink, icons), slots)
}
