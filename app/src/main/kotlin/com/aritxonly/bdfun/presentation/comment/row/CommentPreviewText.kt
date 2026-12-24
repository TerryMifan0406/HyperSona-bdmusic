package com.aritxonly.bdfun.ui

import com.aritxonly.bdfun.navigateToSpace
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.comment.CommentItem
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val ReplyMentionPrefix = Regex("^回复\\s*@")

/** 少于这个长度不可能超过两行，直接跳过测量。 */
private const val PreviewMeasureThreshold = 48

private data class PreviewMessage(val text: String, val replyPrefix: Boolean)

/** B 站给楼中楼回复自动拼「 回复 @某人 :」，折叠预览里读成一句话「某某 回复 @某人：…」。 */
private fun previewMessage(raw: String): PreviewMessage {
    val trimmed = raw.trimStart()
    val replyPrefix = trimmed.startsWith("回复 @") || trimmed.startsWith("回复@")
    return PreviewMessage(
        text = if (replyPrefix) " " + trimmed.replaceFirst(ReplyMentionPrefix, "回复 @") else raw,
        replyPrefix = replyPrefix,
    )
}

@Composable
internal fun androidx.compose.foundation.layout.RowScope.CommentPreviewText(
    reply: CommentItem, liked: Boolean, likeCount: Int, actions: CommentPreviewActions,
) {
    val colors = MiuixTheme.colorScheme
    val preview = remember(reply.message) { previewMessage(reply.message) }
    val replyPrefix = preview.replyPrefix
    val style = TextStyle(
        fontSize = CommentTypography.previewBodySize,
        lineHeight = CommentTypography.previewLineHeight,
        fontWeight = FontWeight.Normal,
    )
    val trailingWidth = if (likeCount > 0) 56.sp else 26.sp
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 正文最多两行：超出时按实际宽度量出能放下的字数，自己补省略号。
    // 不能只交给 maxLines，否则行内尾随的点赞会被省略号一起裁掉。
    BoxWithConstraints(Modifier.weight(1f)) {
        val widthPx = with(density) { maxWidth.roundToPx() }
        val shownMessage = remember(preview.text, reply.uname, widthPx, trailingWidth, replyPrefix) {
            previewTruncatedMessage(
                message = preview.text, prefix = reply.uname, prefixColon = !replyPrefix,
                measurer = measurer, style = style, widthPx = widthPx,
                likeWidth = trailingWidth, likeHeight = CommentTypography.previewLineHeight, density = density,
            )
        }
        PreviewRichText(reply, shownMessage, replyPrefix, liked, likeCount, trailingWidth, colors, actions)
    }
}

@Composable
private fun PreviewRichText(
    reply: CommentItem, message: String, replyPrefix: Boolean, liked: Boolean, likeCount: Int,
    trailingWidth: TextUnit, colors: Colors, actions: CommentPreviewActions,
) {
    val context = LocalContext.current
    EmoteText(
        content = EmoteTextContent(
            text = message,
            prefix = reply.uname,
            extraEmotes = reply.emotes,
            mentions = remember(reply.mentions) { reply.mentions.associate { it.name to it.mid } },
            // 被 @ 的人是大会员时，引用目标用主题色（和大会员名字一致），不要灰/黑。
            vipMentions = remember(reply.mentions) { reply.mentions.filter { it.isVip }.map { it.name }.toSet() },
        ),
        style = EmoteTextStyle(
            color = colors.onBackground,
            maxLines = 2,
            // 折叠回复的用户名：大会员保持主题色，普通用户和主评论区用户名同一个灰色。
            prefixColor = if (reply.isVip) colors.primary else colors.onBackgroundVariant,
            fontSize = CommentTypography.previewBodySize,
            lineHeight = CommentTypography.previewLineHeight,
            prefixFontSize = CommentTypography.previewNameSize,
            fontWeight = FontWeight.Normal,
            // 评论区不再用「我的」页那支蓝：普通 @ 跟随用户名灰，大会员 @ 用主题色。
            mentionColor = colors.onBackgroundVariant,
            // 只有正文确实是「 回复 @某人 :」时，开头的 @ 才是引用目标；直接回复楼主的正文不算。
            replyTargetMentionColor = if (replyPrefix) colors.onBackgroundVariant else null,
            vipMentionColor = colors.primary,
            trailingWidth = trailingWidth,
        ),
        modifier = Modifier.fillMaxWidth(),
        decorations = EmoteTextDecorations(
            prefixColon = !replyPrefix,
            prefixBadge = if (reply.isUp) {
                { UpBadge() }
            } else {
                null
            },
            // 点赞仍然跟在最后一个字后面；上面的截断会保证它落在第二行里。
            trailingContent = {
                CommentPreviewLike(liked, likeCount) { actions.onPreviewLike(reply) }
            },
            // 折叠预览里作者名也是入口：点名字直接进主页，和主评论行一致。
            onPrefixClick = if (reply.mid > 0L) {
                { navigateToSpace(context, reply.mid) }
            } else {
                null
            },
        ),
        onMentionClick = { mid ->
            if (mid > 0L) {
                navigateToSpace(context, mid)
            }
        },
        onSeek = actions.onSeek,
    )
}

/**
 * 两行内能放下的正文：把点赞当成行内占位一起参与测量，二分出「正文…＋点赞」正好铺满两行的字数，
 * 这样省略号落在第二行末尾，点赞紧跟在后面（和原来的行内尾随完全一致）。
 */
private fun previewTruncatedMessage(
    message: String, prefix: String, prefixColon: Boolean, measurer: TextMeasurer, style: TextStyle,
    widthPx: Int, likeWidth: TextUnit, likeHeight: TextUnit, density: androidx.compose.ui.unit.Density,
): String {
    if (message.length < PreviewMeasureThreshold) return message
    val colon = if (prefixColon) "：" else ""
    fun fits(count: Int): Boolean {
        val base = prefix + colon + message.take(count) + "…"
        // 末尾补一个占位符，宽度/高度和真实渲染时的点赞按钮一致。
        val text = AnnotatedString(base + "\uFFFC")
        val placeholders = listOf(
            AnnotatedString.Range(
                androidx.compose.ui.text.Placeholder(
                    likeWidth, likeHeight, androidx.compose.ui.text.PlaceholderVerticalAlign.Center,
                ),
                text.length - 1, text.length,
            ),
        )
        val result = measurer.measure(
            text = text, style = style, maxLines = 2, placeholders = placeholders,
            constraints = Constraints(maxWidth = widthPx), density = density,
        )
        return !result.hasVisualOverflow
    }
    if (fits(message.length)) return message
    var low = 0
    var high = message.length
    while (low < high) {
        val mid = (low + high + 1) / 2
        if (fits(mid)) low = mid else high = mid - 1
    }
    return message.take(low) + "…"
}
