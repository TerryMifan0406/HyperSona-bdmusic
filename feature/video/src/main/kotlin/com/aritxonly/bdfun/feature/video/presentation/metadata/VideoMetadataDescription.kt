package com.aritxonly.bdfun.ui

import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.theme.LocalTeakContentColors
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.core.model.video.VideoDescriptionMention
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun VideoMetadataIdentifier(
    content: VideoMetadataContent, description: VideoDescriptionStateHolder,
    descProgress: Float, slots: VideoMetadataSlots,
) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = com.aritxonly.teakui.theme.rememberTeakTapFeedback()
    val detail = content.detail
    val video = content.video
    val bvid = detail?.bvid ?: video.bvid
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 单独的热区在简介动画之外，折叠时也能直接长按复制。
        Box(
            modifier = Modifier
                .combinedClickable(
                    interactionSource = null,
                    indication = null,
                    onClick = {},
                    onLongClickLabel = "复制 BV 号",
                    onLongClick = { slots.copyText(bvid) },
                )
                .heightIn(min = 28.dp)
                .padding(end = 8.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text = bvid, color = colors.onBackgroundVariant, fontSize = 12.sp)
        }
        Spacer(Modifier.weight(1f))
        if (description.expandable) {
            Box(
                modifier = Modifier
                    .size(width = 34.dp, height = 24.dp)
                    .clip(Capsule())
                    .clickable(
                        interactionSource = null,
                        indication = null,
                    ) { tapFeedback(); description.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                VideoDescriptionChevron(colors.onBackgroundVariant) { descProgress }
            }
        }
    }
}

/** 同一枚 Miuix 展开箭头也用于收起图片查看器里的动态信息。 */
@Composable
fun VideoDescriptionChevron(tint: Color, progress: () -> Float) {
    AppGlyph(
        teakIcons.ChevronForward,
        tint = tint,
        modifier = Modifier.graphicsLayer { rotationZ = 90f + 180f * progress() },
        size = 15.dp,
    )
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun VideoMetadataDescription(
    descText: String?, description: VideoDescriptionStateHolder, slots: VideoMetadataSlots,
    tags: List<com.aritxonly.bdfun.core.model.video.VideoTag> = emptyList(),
    mentions: List<VideoDescriptionMention> = emptyList(),
) {
    val colors = MiuixTheme.colorScheme
    val tapFeedback = com.aritxonly.teakui.theme.rememberTeakTapFeedback()
    var selecting by remember(descText) { mutableStateOf(false) }
    val tagLabels = tags.map { tag ->
        when (tag.type) {
            "bgm" -> "♫ ${tag.name.removePrefix("发现")}"
            "topic" -> "#${tag.name}"
            else -> tag.name
        }
    }
    if (tagLabels.isNotEmpty()) {
        // 有标签时必须有展开入口，即使简介本身只有一行、甚至没有简介。
        androidx.compose.runtime.LaunchedEffect(tagLabels.size) { description.expandable = true }
    }
    if (selecting && descText != null) {
        Spacer(Modifier.height(2.dp))
        androidx.activity.compose.BackHandler { selecting = false }
        DescriptionSelectionText(descText, colors.onBackgroundVariant, Modifier.fillMaxWidth().padding(start = 1.dp)) {
            selecting = false
        }
        if (tagLabels.isNotEmpty()) VideoTagFlow(tagLabels)
        return
    }
    if (descText != null || tagLabels.isNotEmpty()) {
        Spacer(Modifier.height(2.dp))
        // 抬手时从 Final 阶段读取消费状态，让正文里的链接先处理点击。
        // Column 而不是 Box：标签必须排在简介正文下面，不能和正文叠在同一层。
        androidx.compose.foundation.layout.Column(
            Modifier
                .fillMaxWidth()
                .pointerInput(descText, description.expandable, tapFeedback) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        val released = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val change = awaitPointerEvent(PointerEventPass.Final).changes
                                    .firstOrNull { it.id == down.id } ?: break
                                if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) break
                                if (!change.pressed) {
                                    if (!change.isConsumed && !down.isConsumed && description.expandable) {
                                        tapFeedback()
                                        description.toggle()
                                    }
                                    break
                                }
                            }
                            true
                        }
                        if (released == null && descText != null) {
                            do {
                                val change = awaitPointerEvent(PointerEventPass.Initial).changes
                                    .firstOrNull { it.id == down.id } ?: break
                                change.consume()
                            } while (change.pressed)
                            description.expanded = true
                            selecting = true
                        }
                    }
                },
        ) {
            // 标签作为简介的尾部内容传进去，和正文共用同一条高度动画。
            // 收起时一起裁掉，展开时一起长出来，不会再单独 fade/撑开一次。
            CollapsibleDescription(
                text = descText,
                expanded = description.expanded,
                color = colors.onBackgroundVariant,
                onExpandableChange = { description.expandable = true },
                modifier = Modifier.fillMaxWidth().padding(start = 1.dp),
                slots = slots,
                mentions = mentions,
                trailing = if (tagLabels.isNotEmpty()) {
                    { VideoTagFlow(tagLabels) }
                } else null,
            )
        }
    }
}

/** 视频标签：32dp 高灰色胶囊，和简介正文同属一个展开块。 */
@Composable
private fun VideoTagFlow(labels: List<String>) {
    val colors = MiuixTheme.colorScheme
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        labels.forEach { label ->
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(Capsule())
                    .background(colors.surfaceContainerHigh)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = colors.onBackgroundVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 番剧/影视内容类型标签；普通稿件不会有这些分区名。 */
private val pgcTypeLabels = setOf("番剧", "电影", "纪录片", "国创", "电视剧", "综艺")

@Composable
internal fun VideoMetadataCategory(content: VideoMetadataContent) {
    val colors = MiuixTheme.colorScheme
    val detail = content.detail
    // 番剧/影视的 tname 就是内容类型（"番剧"/"电影"……），这不是分区，
    // 挂在简介下面只会多一个看不懂的小标签，所以这些内容不显示。
    val showTname = detail?.tname !in pgcTypeLabels && !detail?.tname.isNullOrBlank()
    // 标签和直播分区/搜索历史同一套灰色胶囊：32dp 高、全圆角、16dp 横向内边距。
    val tags = content.tags.map { tag ->
        when (tag.type) {
            "bgm" -> "♫ ${tag.name.removePrefix("发现")}"
            "topic" -> "#${tag.name}"
            else -> tag.name
        }
    }.ifEmpty { if (showTname) listOf(detail?.tname.orEmpty()) else emptyList() }
    if (tags.isEmpty()) return
    Spacer(Modifier.height(12.dp))
    androidx.compose.foundation.layout.FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        tags.forEach { label ->
            Box(
                modifier = Modifier
                    .height(32.dp)
                    .clip(Capsule())
                    .background(colors.surfaceContainerHigh)
                    .padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = colors.onBackgroundVariant,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
