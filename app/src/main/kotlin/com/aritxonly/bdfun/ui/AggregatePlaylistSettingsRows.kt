package com.aritxonly.bdfun.ui

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.animateBounds
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aritxonly.bdfun.account.AggregatePlaylistSettings
import com.aritxonly.bdfun.account.AggregatePlaylistStore
import com.aritxonly.bdfun.core.model.settings.Setting
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.settings.TeakSettingsSwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AggregateDedupSwitchRow(entry: Setting) {
    val context = LocalContext.current
    val settings = remember(context) { AggregatePlaylistSettings(context.applicationContext) }
    var enabled by remember { mutableStateOf(settings.dedupEnabled) }
    val scope = rememberCoroutineScope()
    TeakSettingsSwitchRow(
        title = entry.title,
        description = entry.subtitle.orEmpty(),
        checked = enabled,
        onCheckedChange = { checked ->
            settings.dedupEnabled = checked
            enabled = checked
            if (checked) {
                scope.launch {
                    val removed = withContext(Dispatchers.IO) {
                        AggregatePlaylistStore(context.applicationContext).deduplicateAll()
                    }
                    if (removed > 0) context.showToast("已自动合并 $removed 首重复歌曲")
                }
            }
        },
    )
}

@Composable
internal fun AggregatePlatformPriorityRow(entry: Setting) {
    val context = LocalContext.current
    val settings = remember(context) { AggregatePlaylistSettings(context.applicationContext) }
    var order by remember { mutableStateOf(settings.platformPriority()) }
    val haptics = LocalHapticFeedback.current
    val colors = MiuixTheme.colorScheme
    val boundsTransform = remember {
        BoundsTransform { _, _ ->
            spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow)
        }
    }
    fun move(from: Int, to: Int) {
        if (from !in order.indices || to !in order.indices || from == to) return
        val next = order.toMutableList().also { list ->
            val provider = list.removeAt(from)
            list.add(to, provider)
        }
        order = next
        settings.setPlatformPriority(next)
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            entry.title,
            color = colors.onBackground,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
        )
        Text(
            entry.subtitle.orEmpty(),
            color = colors.onBackgroundVariant,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(top = 3.dp, bottom = 10.dp),
        )
        LookaheadScope {
            val lookaheadScope = this
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                order.forEachIndexed { index, provider ->
                    key(provider) {
                        Row(
                            modifier = Modifier.fillMaxWidth()
                                .animateBounds(
                                    lookaheadScope = lookaheadScope,
                                    boundsTransform = boundsTransform,
                                )
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surfaceContainerHigh)
                                .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${index + 1}",
                                color = colors.primary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.width(22.dp),
                            )
                            Text(
                                AggregatePlaylistSettings.providerLabel(provider),
                                color = colors.onBackground,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f).padding(start = 4.dp),
                            )
                            Box(
                                modifier = Modifier.size(36.dp).clip(CircleShape)
                                    .clickable(enabled = index > 0) { move(index, index - 1) }
                                    .semantics { contentDescription = "上移平台" },
                                contentAlignment = Alignment.Center,
                            ) {
                                AppGlyph(
                                    teakIcons.ExpandMore,
                                    tint = if (index > 0) colors.onBackgroundVariant else colors.onBackgroundVariant.copy(alpha = 0.25f),
                                    modifier = Modifier.rotate(180f),
                                    size = 18.dp,
                                )
                            }
                            Box(
                                modifier = Modifier.size(36.dp).clip(CircleShape)
                                    .clickable(enabled = index < order.lastIndex) { move(index, index + 1) }
                                    .semantics { contentDescription = "下移平台" },
                                contentAlignment = Alignment.Center,
                            ) {
                                AppGlyph(
                                    teakIcons.ExpandMore,
                                    tint = if (index < order.lastIndex) colors.onBackgroundVariant else colors.onBackgroundVariant.copy(alpha = 0.25f),
                                    size = 18.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.padding(top = 2.dp))
    }
}
