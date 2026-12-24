package com.aritxonly.bdfun.infra.playback

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
object PortraitPrefixCache {
    suspend fun warm(context: Context, url: String, bytes: Int, agent: String) = withContext(Dispatchers.IO) {
        if (android.net.Uri.parse(url).scheme !in listOf("http", "https") || bytes <= 0) return@withContext
        val http = DefaultHttpDataSource.Factory().setUserAgent(agent)
            .setDefaultRequestProperties(mapOf("Referer" to "https://www.bilibili.com/"))
            .setConnectTimeoutMs(2500).setReadTimeoutMs(2500)
        val factory = PlaybackReplayCache.wrap(context, AlternateDataSource.Factory(http)) as? CacheDataSource.Factory ?: return@withContext
        val source = factory.createDataSource()
        val buffer = ByteArray(16384)
        var left = bytes
        try {
            ensureActive()
            source.open(DataSpec.Builder().setUri(url).setLength(bytes.toLong()).build())
            while (left > 0) {
                ensureActive()
                val read = source.read(buffer, 0, minOf(left, buffer.size))
                if (read <= 0) break
                left -= read
            }
        } finally {
            source.close()
        }
    }
}
