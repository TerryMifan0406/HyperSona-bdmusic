package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.core.application.isBiliVideoTextToken
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withLink
import com.aritxonly.bdfun.core.application.collectRichLinks
import com.aritxonly.bdfun.core.application.RichTextHit
import com.aritxonly.bdfun.core.model.video.ResolvedVideoLink
import com.aritxonly.bdfun.core.model.video.VideoDescriptionMention

/**
 * 把正文里的链接染成主题色并变成可点击。
 * B 站视频链接用视频标题替换原文，点击打开 App 内视频页；
 * 其他链接仍显示原始地址并交给浏览器。
 */
internal fun linkifyText(
    text: String,
    linkColor: Color,
    titles: Map<String, ResolvedVideoLink> = emptyMap(),
    onOpenVideo: (String) -> Unit = {},
    mentions: List<VideoDescriptionMention> = emptyList(),
    onOpenUser: (Long) -> Unit = {},
    onOpen: (String) -> Unit,
): AnnotatedString {
    val userLinks = mentions.filter { it.start >= 0 && it.end in it.start + 1..text.length && it.mid > 0 }
        .map { RichTextHit(it.start, it.end, mentionMid = it.mid) }
    val links = collectRichLinks(text).filter { link ->
        userLinks.none { user -> user.start < link.end && link.start < user.end }
    }
    val sorted = (links + userLinks).sortedBy { it.start }
    if (sorted.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        var index = 0
        for (link in sorted) {
            if (link.start < index) continue
            if (link.start > index) append(text.substring(index, link.start))
            val url = link.linkUrl.orEmpty()
            val isVideo = link.video || isBiliVideoTextToken(url)
            val label = when {
                link.mentionMid > 0L -> text.substring(link.start, link.end)
                isVideo -> biliDisplayText(url, titles)
                else -> url
            }
            withLink(
                LinkAnnotation.Clickable(
                    tag = "description-link-${link.start}",
                    styles = TextLinkStyles(style = SpanStyle(color = linkColor)),
                    linkInteractionListener = {
                        when {
                            link.mentionMid > 0L -> onOpenUser(link.mentionMid)
                            isVideo -> {
                                val bvid = titles[url]?.bvid ?: url.takeIf { it.startsWith("BV", ignoreCase = true) }
                                    ?.let { "BV" + it.substring(2) }
                                if (bvid != null) onOpenVideo(bvid) else onOpen(url)
                            }
                            else -> onOpen(url)
                        }
                    },
                ),
            ) {
                append(label)
            }
            index = link.end
        }
        if (index < text.length) append(text.substring(index))
    }
}
