package com.aritxonly.bdfun.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.core.model.video.VideoChapter
import top.yukonga.miuix.kmp.basic.Switch

@Composable
internal fun ChaptersPanel(
    chapters: List<VideoChapter>,
    positionMs: Long,
    alwaysVisible: Boolean,
    onAlwaysVisibleChanged: (Boolean) -> Unit,
    onSelect: (Long) -> Unit,
    accentColor: Color,
    playing: Boolean,
) {
    PanelCard(title = "章节", edgeToEdgeContent = true, headerActions = {
        Row(
            modifier = Modifier.padding(start = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("章节进度条常显", color = Color.White, fontSize = 13.sp, modifier = Modifier.padding(end = 8.dp))
            Switch(checked = alwaysVisible, onCheckedChange = onAlwaysVisibleChanged,
                modifier = Modifier.graphicsLayer { scaleX = 0.82f; scaleY = 0.82f })
        }
    }) {
        if (chapters.isEmpty()) {
            Text("该视频暂无章节", color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp,
                modifier = Modifier.padding(
                    horizontal = PanelContentHorizontalInset + 10.dp,
                    vertical = PanelContentVerticalInset + 18.dp,
                ))
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(
                    horizontal = PanelContentHorizontalInset,
                    vertical = PanelContentVerticalInset,
                ),
            ) {
                itemsIndexed(chapters, key = { index, _ -> "chapter-$index" }) { index, chapter ->
                    val active = positionMs >= chapter.startMs && positionMs < chapter.endMs
                    Row(
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .background(if (active) accentColor.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable(interactionSource = null, indication = null) { onSelect(chapter.startMs) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AsyncImage(
                            model = chapter.imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.width(88.dp).height(50.dp).clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.08f)),
                        )
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(chapter.title.ifBlank { "第 ${index + 1} 章" },
                                color = if (active) accentColor else Color.White, fontSize = 14.sp,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Spacer(Modifier.height(2.dp))
                            Text("${formatPlayTime(chapter.startMs)} – ${formatPlayTime(chapter.endMs)}",
                                color = Color.White.copy(alpha = 0.4f), fontSize = 10.sp)
                        }
                        if (active) CollectionPulse(accentColor, playing)
                    }
                }
            }
        }
    }
}
