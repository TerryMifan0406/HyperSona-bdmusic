package com.musicfusion.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.CodeXml
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Repeat
import com.composables.icons.lucide.Repeat1
import com.composables.icons.lucide.ShieldCheck
import com.composables.icons.lucide.Shuffle
import com.composables.icons.lucide.SkipBack
import com.composables.icons.lucide.SkipForward
import com.musicfusion.ui.design.MfIconSize
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.*

/**
 * The only semantic icon vocabulary exposed to MusicFusion UI code.
 *
 * Screens must use [MfIcon] instead of constructing vectors, paths, glyph text,
 * or Canvas-based symbols. Miuix is always preferred. The Lucide entries are a
 * temporary, explicitly-audited fallback until licensed Lucide Pro source assets
 * are supplied to the project.
 */
enum class MfIconKind {
    PLAY, PAUSE, PREVIOUS, NEXT, HEART, HEART_FILLED, VOLUME, MUTE,
    REPEAT, REPEAT_ONE, SHUFFLE, QUEUE, SEARCH, HOME, HOME_FILLED, LIBRARY, PLAYLIST,
    FAVORITE, CLOSE, MORE, IMPORT, LYRICS, CHEVRON_DOWN, CHEVRON_UP,
    SETTINGS, CHECK, BACK, PLUS, GRID, LIST, SORT, SHARE, DOWNLOAD,
    CHEVRON_RIGHT, MESSAGE, ALBUM, CLOCK, MUSIC, SPEED, PROFILE, REFRESH,
    INFO, SHIELD, PALETTE, DEVICE, CODE, STAR,
}

internal enum class MfIconSource {
    MIUIX,
    LUCIDE_FALLBACK,
}

internal data class MfIconSpec(
    val vector: ImageVector,
    val source: MfIconSource,
)

internal fun MfIconKind.iconSpec(): MfIconSpec = when (this) {
    MfIconKind.PLAY -> MiuixIcons.Regular.Play.miuix()
    MfIconKind.PAUSE -> MiuixIcons.Regular.Pause.miuix()
    MfIconKind.PREVIOUS -> Lucide.SkipBack.lucideFallback()
    MfIconKind.NEXT -> Lucide.SkipForward.lucideFallback()
    MfIconKind.BACK -> MiuixIcons.Regular.ChevronBackward.miuix()
    MfIconKind.CHEVRON_RIGHT -> MiuixIcons.Regular.ChevronForward.miuix()
    MfIconKind.HEART, MfIconKind.FAVORITE -> MiuixIcons.Regular.Favorites.miuix()
    MfIconKind.HEART_FILLED -> MiuixIcons.Regular.FavoritesFill.miuix()
    MfIconKind.VOLUME -> MiuixIcons.Regular.VolumeUp.miuix()
    MfIconKind.MUTE -> MiuixIcons.Regular.VolumeOff.miuix()
    MfIconKind.REPEAT -> Lucide.Repeat.lucideFallback()
    MfIconKind.REPEAT_ONE -> Lucide.Repeat1.lucideFallback()
    MfIconKind.SHUFFLE -> Lucide.Shuffle.lucideFallback()
    MfIconKind.REFRESH -> MiuixIcons.Regular.Refresh.miuix()
    MfIconKind.SPEED -> Lucide.Gauge.lucideFallback()
    MfIconKind.SORT -> MiuixIcons.Regular.Sort.miuix()
    MfIconKind.QUEUE, MfIconKind.PLAYLIST -> MiuixIcons.Regular.Playlist.miuix()
    MfIconKind.SEARCH -> MiuixIcons.Regular.Search.miuix()
    MfIconKind.HOME, MfIconKind.HOME_FILLED -> MiuixIcons.Regular.Home.miuix()
    MfIconKind.LIBRARY, MfIconKind.ALBUM -> MiuixIcons.Regular.Album.miuix()
    MfIconKind.CLOSE -> MiuixIcons.Regular.Close.miuix()
    MfIconKind.MORE -> MiuixIcons.Regular.More.miuix()
    MfIconKind.IMPORT -> MiuixIcons.Regular.Import.miuix()
    MfIconKind.LYRICS -> MiuixIcons.Regular.Notes.miuix()
    MfIconKind.INFO -> MiuixIcons.Regular.Info.miuix()
    MfIconKind.CHEVRON_DOWN -> MiuixIcons.Regular.ExpandMore.miuix()
    MfIconKind.CHEVRON_UP -> MiuixIcons.Regular.ExpandLess.miuix()
    MfIconKind.SETTINGS -> MiuixIcons.Regular.Settings.miuix()
    MfIconKind.CHECK -> MiuixIcons.Regular.Ok.miuix()
    MfIconKind.PLUS -> MiuixIcons.Regular.Add.miuix()
    MfIconKind.GRID -> MiuixIcons.Regular.GridView.miuix()
    MfIconKind.LIST -> MiuixIcons.Regular.ListView.miuix()
    MfIconKind.SHARE -> MiuixIcons.Regular.Share.miuix()
    MfIconKind.DOWNLOAD -> MiuixIcons.Regular.Download.miuix()
    MfIconKind.MESSAGE -> MiuixIcons.Regular.Messages.miuix()
    MfIconKind.CLOCK -> MiuixIcons.Regular.WorldClock.miuix()
    MfIconKind.MUSIC -> MiuixIcons.Regular.Music.miuix()
    MfIconKind.PROFILE -> MiuixIcons.Regular.ContactsCircle.miuix()
    MfIconKind.SHIELD -> Lucide.ShieldCheck.lucideFallback()
    MfIconKind.PALETTE -> MiuixIcons.Regular.Theme.miuix()
    MfIconKind.DEVICE -> MiuixIcons.Regular.ScreenMirroring.miuix()
    MfIconKind.CODE -> Lucide.CodeXml.lucideFallback()
    MfIconKind.STAR -> MiuixIcons.Regular.Favorites.miuix()
}

private fun ImageVector.miuix() = MfIconSpec(this, MfIconSource.MIUIX)

private fun ImageVector.lucideFallback() = MfIconSpec(this, MfIconSource.LUCIDE_FALLBACK)

@Composable
fun MfIcon(
    kind: MfIconKind,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    size: Dp = MfIconSize.medium,
) {
    Icon(
        imageVector = kind.iconSpec().vector,
        contentDescription = contentDescription,
        modifier = modifier.size(size),
        tint = tint,
    )
}

@Composable
fun MfIconButton(
    kind: MfIconKind,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onSurface,
) {
    androidx.compose.material3.IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(40.dp),
    ) {
        MfIcon(
            kind = kind,
            contentDescription = contentDescription,
            tint = if (enabled) tint else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
        )
    }
}
