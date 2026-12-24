package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.source.MediaSource
import com.aritxonly.bdfun.core.application.PlaybackDashSource
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.exoplayer.dash.DefaultDashChunkSource

/** 仅清单从内存读取，音视频分片仍用原有缓存、请求头和备用线路。 */
internal fun createDashMediaSource(dash: PlaybackDashSource, data: DataSource.Factory): MediaSource? {
    if (dash.manifest.isBlank()) return null
    val manifest = DataSource.Factory { ByteArrayDataSource(dash.manifest.toByteArray()) }
    return DashMediaSource.Factory(DefaultDashChunkSource.Factory(data), manifest).createMediaSource(
        MediaItem.Builder()
            .setUri(Uri.parse("memory:///video.mpd"))
            .setMimeType(MimeTypes.APPLICATION_MPD)
            .build(),
    )
}
