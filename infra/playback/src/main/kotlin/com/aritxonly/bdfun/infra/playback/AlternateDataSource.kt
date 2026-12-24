package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import com.aritxonly.bdfun.core.domain.PlaybackAlternates
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

internal fun interface NetworkSampleListener {
    fun shouldSwitch(uri: Uri, bytes: Long, elapsedMs: Long): Boolean
}

/** 缓存以下切换线路，保留原缓存键和当前 Range。成功后同一播放会话后续分段直接用备用线路。 */
@OptIn(UnstableApi::class)
internal class AlternateDataSource(
    private val upstream: DataSource,
    private val switched: MutableMap<String, Uri>,
    private val monitor: NetworkSampleListener? = null,
) : DataSource by upstream {
    private var retry: DataSpec? = null
    private var origin = ""
    private var readBytes = 0L
    private var currentSpec: DataSpec? = null
    private var sampleUri: Uri? = null
    private var sampleBytes = 0L
    private var sampleElapsed = 0L
    private var proactiveSwitch = false

    override fun open(dataSpec: DataSpec): Long {
        retry = null
        readBytes = 0L
        sampleBytes = 0L
        sampleElapsed = 0L
        proactiveSwitch = false
        currentSpec = dataSpec
        val key = dataSpec.uri.toString()
        origin = key
        sampleUri = dataSpec.uri.takeIf { it.scheme == "http" || it.scheme == "https" }
        val backup = PlaybackAlternates.lookup(key) ?: return upstream.open(dataSpec)
        val previous = switched[key]
        return try {
            upstream.open(if (previous == null) dataSpec else dataSpec.withUri(previous)).also {
                currentSpec = if (previous == null) dataSpec else dataSpec.withUri(previous)
                retry = if (previous == null) dataSpec.withUri(Uri.parse(backup)) else dataSpec
            }
        } catch (error: HttpDataSource.HttpDataSourceException) {
            if (Thread.currentThread().isInterrupted || error.type != HttpDataSource.HttpDataSourceException.TYPE_OPEN) throw error
            try {
                upstream.close()
            } catch (close: IOException) {
                error.addSuppressed(close)
            }
            if (previous != null) {
                switched.remove(key)
                return upstream.open(dataSpec)
            }
            val uri = Uri.parse(backup)
            upstream.open(dataSpec.withUri(uri)).also {
                switched[key] = uri
                currentSpec = dataSpec.withUri(uri)
            }
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (proactiveSwitch && !Thread.currentThread().isInterrupted) switchProactively()
        val alternate = retry
        val failure = try {
            val readStart = android.os.SystemClock.elapsedRealtime()
            val count = upstream.read(buffer, offset, length)
            sampleElapsed += (android.os.SystemClock.elapsedRealtime() - readStart).coerceAtLeast(0)
            if (count > 0) {
                readBytes += count
                sampleBytes += count
                val spec = currentSpec
                if (sampleElapsed >= 1_000 && spec != null) {
                    if (reportSample() && alternate != null) {
                        if (spec.length >= 0 && readBytes >= spec.length) rememberRoute(alternate.uri)
                        else proactiveSwitch = true
                    }
                }
            }
            // 部分 CDN 会提前正常断开。仅在已知 Range 尚未读满时换线，未知长度的 EOF 保持原义。
            if (count != androidx.media3.common.C.RESULT_END_OF_INPUT || alternate == null ||
                alternate.length <= readBytes || Thread.currentThread().isInterrupted) return count
            java.io.EOFException("播放分片未读完")
        } catch (error: HttpDataSource.HttpDataSourceException) {
            if (alternate == null || error.type != HttpDataSource.HttpDataSourceException.TYPE_READ ||
                Thread.currentThread().isInterrupted ||
                (alternate.length >= 0 && readBytes >= alternate.length)) throw error
            error
        }
        // 每次打开最多切换一次。缓存以上保持原请求，备用线路只读未交付的 Range。
        retry = null
        return try {
            upstream.close()
            upstream.open(alternate.subrange(readBytes))
            currentSpec = alternate
            val count = upstream.read(buffer, offset, length)
            rememberRoute(alternate.uri)
            count
        } catch (error: IOException) {
            if (failure !== error) error.addSuppressed(failure)
            throw error
        }
    }

    private fun switchProactively() {
        proactiveSwitch = false
        val alternate = retry ?: return
        val current = currentSpec ?: return
        retry = null
        upstream.close()
        try {
            upstream.open(alternate.subrange(readBytes))
            currentSpec = alternate
            rememberRoute(alternate.uri)
        } catch (failure: IOException) {
            if (Thread.currentThread().isInterrupted) throw failure
            try {
                upstream.close()
                upstream.open(current.subrange(readBytes))
                currentSpec = current
                retry = alternate
            } catch (resume: IOException) {
                resume.addSuppressed(failure)
                throw resume
            }
        }
        sampleElapsed = 0
        sampleBytes = 0
    }

    private fun rememberRoute(uri: Uri) {
        if (uri.toString() == origin) switched.remove(origin) else switched[origin] = uri
    }

    private fun reportSample(): Boolean {
        val uri = sampleUri ?: return false
        val change = monitor?.shouldSwitch(uri, sampleBytes, sampleElapsed) == true
        sampleBytes = 0
        sampleElapsed = 0
        return change
    }

    override fun close() {
        if (sampleElapsed >= 100 && sampleBytes > 0 && reportSample()) {
            retry?.let { rememberRoute(it.uri) }
        }
        sampleUri = null
        retry = null
        currentSpec = null
        proactiveSwitch = false
        upstream.close()
    }

    class Factory(private val monitor: NetworkSampleListener?, private val source: DataSource.Factory) : DataSource.Factory {
        constructor(source: DataSource.Factory) : this(null, source)
        private val switched = ConcurrentHashMap<String, Uri>()
        override fun createDataSource() = AlternateDataSource(source.createDataSource(), switched, monitor)
    }
}
