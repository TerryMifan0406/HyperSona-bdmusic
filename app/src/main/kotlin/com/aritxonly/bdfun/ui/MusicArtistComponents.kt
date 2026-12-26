package com.aritxonly.bdfun.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.aritxonly.bdfun.account.HyperSonaArtist
import com.aritxonly.bdfun.account.HyperSonaTrack
import com.aritxonly.teakui.icons.AppGlyph
import com.aritxonly.teakui.icons.AdaptiveTeakUIIcons.Companion.current as teakIcons
import com.aritxonly.teakui.icons.lucide.ChevronDown
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.Locale

@Composable
internal fun ArtistHero(
    artist: HyperSonaArtist,
    songTotal: Int,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    var entered by remember(artist.id) { mutableStateOf(false) }
    LaunchedEffect(artist.id) { entered = true }
    val avatarScale by animateFloatAsState(
        targetValue = if (entered) 1f else 0.86f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 360f),
        label = "artist_avatar_scale",
    )
    val avatarAlpha by animateFloatAsState(
        targetValue = if (entered) 1f else 0f,
        animationSpec = tween(durationMillis = 320),
        label = "artist_avatar_alpha",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(26.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.92f))
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(116.dp)
                .graphicsLayer {
                    scaleX = avatarScale
                    scaleY = avatarScale
                    alpha = avatarAlpha
                }
                .clip(CircleShape)
                .background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (!artist.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artist.avatarUrl,
                    contentDescription = "${artist.name}头像",
                    modifier = Modifier.fillMaxSize().padding(3.dp).clip(CircleShape),
                    contentScale = ContentScale.Crop,
                )
            } else {
                AppGlyph(
                    teakIcons.ContactsCircle,
                    tint = colors.onBackgroundVariant,
                    size = 52.dp,
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = artist.name.ifBlank { "未知歌手" },
            color = colors.onBackground,
            fontSize = 24.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        if (!artist.alias.isNullOrBlank()) {
            Text(
                text = artist.alias,
                color = colors.onBackgroundVariant,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ArtistStatChip(
                icon = teakIcons.Play,
                text = "${compactCount(songTotal.toLong())} 首歌曲",
            )
            artist.albumCount?.takeIf { it > 0 }?.let { count ->
                ArtistStatChip(
                    icon = teakIcons.Album,
                    text = "${compactCount(count.toLong())} 张专辑",
                )
            }
            artist.followers?.takeIf { it > 0L }?.let { count ->
                ArtistStatChip(
                    icon = teakIcons.Community,
                    text = "${compactCount(count)} 粉丝",
                )
            }
        }
    }
}

@Composable
private fun ArtistStatChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
) {
    val colors = MiuixTheme.colorScheme
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(colors.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppGlyph(icon, tint = colors.onBackgroundVariant, size = 13.dp)
        Spacer(Modifier.width(4.dp))
        Text(
            text = text,
            color = colors.onBackgroundVariant,
            fontSize = 12.sp,
            maxLines = 1,
        )
    }
}

@Composable
internal fun ArtistBioCard(
    description: String,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    var expanded by remember(description) { mutableStateOf(false) }
    val expandable = description.length > 90
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "artist_bio_chevron",
    )
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(colors.surfaceContainer.copy(alpha = 0.92f))
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppGlyph(teakIcons.Info, tint = colors.primary, size = 16.dp)
            Spacer(Modifier.width(6.dp))
            Text(
                text = "歌手简介",
                color = colors.onBackground,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = description.trim(),
            color = colors.onBackgroundVariant,
            fontSize = 13.sp,
            lineHeight = 20.sp,
            maxLines = if (expanded || !expandable) Int.MAX_VALUE else 4,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.animateContentSize(tween(durationMillis = 240)),
        )
        if (expandable) {
            Row(
                modifier = Modifier
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 2.dp)
                    .semantics { contentDescription = if (expanded) "收起简介" else "展开简介" },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (expanded) "收起" else "展开",
                    color = colors.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                AppGlyph(
                    icon = teakIcons.lucide.ChevronDown,
                    tint = colors.primary,
                    size = 16.dp,
                    modifier = Modifier.graphicsLayer { rotationZ = chevronRotation },
                )
            }
        }
    }
}

@Composable
internal fun ArtistSongRow(
    track: HyperSonaTrack,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val cover = track.coverUrl?.takeIf(String::isNotBlank)
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .background(colors.surfaceContainer.copy(alpha = 0.68f))
            .padding(horizontal = 10.dp, vertical = 9.dp)
            .semantics { contentDescription = "播放 ${track.title}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(46.dp)
                .clip(RoundedCornerShape(11.dp))
                .background(colors.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (cover != null) {
                AsyncImage(
                    model = cover,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                AppGlyph(teakIcons.Playlist, tint = colors.onBackgroundVariant, size = 22.dp)
            }
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(
                text = track.title.ifBlank { "未知歌曲" },
                color = colors.onBackground,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = listOf(track.album, track.artist)
                    .filter(String::isNotBlank)
                    .joinToString(" · ")
                    .ifBlank { "未知歌手" },
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        track.durationMs?.takeIf { it > 0L }?.let { duration ->
            Spacer(Modifier.width(8.dp))
            Text(
                text = formatTrackDuration(duration),
                color = colors.onBackgroundVariant,
                fontSize = 12.sp,
            )
        }
    }
}

private fun compactCount(value: Long): String {
    fun oneDecimal(raw: Double): String =
        String.format(Locale.US, "%.1f", raw).removeSuffix(".0")
    return when {
        value >= 100_000_000L -> oneDecimal(value / 100_000_000.0) + "亿"
        value >= 10_000L -> oneDecimal(value / 10_000.0) + "万"
        else -> value.toString()
    }
}

private fun formatTrackDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1_000).coerceAtLeast(0)
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
