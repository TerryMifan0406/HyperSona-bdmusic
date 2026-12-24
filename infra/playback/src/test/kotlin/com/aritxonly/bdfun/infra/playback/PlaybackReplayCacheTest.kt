package com.aritxonly.bdfun.infra.playback

import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceInputStream
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], manifest = Config.NONE)
// 缓存请求测试不依赖 SQLite 原生实现，避免 Windows 非 ASCII 临时路径导致本地库崩溃。
@SQLiteMode(SQLiteMode.Mode.LEGACY)
class PlaybackReplayCacheTest {
    @Test fun slowReadSwitchesAtUndeliveredOffsetAndRecoversFromFailedBackup() {
        for (failBackup in listOf(false, true)) {
            val original = "https://primary.invalid/slow-$failBackup"
            val backup = "https://backup.invalid/slow-$failBackup"
            com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
            val opens = mutableListOf<Pair<String, Long>>()
            val samples = mutableListOf<Pair<Long, Long>>()
            val upstream = DataSource.Factory {
                val source = ByteArrayDataSource(ByteArray(16) { it.toByte() })
                object : DataSource by source {
                    override fun open(spec: DataSpec): Long {
                        opens.add(spec.uri.toString() to spec.position)
                        if (failBackup && spec.uri.toString() == backup) throw java.io.IOException("backup failed")
                        return source.open(spec)
                    }
                    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMillis(1100))
                        return source.read(buffer, offset, minOf(2, length))
                    }
                }
            }
            val monitor = NetworkSampleListener { _, bytes, elapsed -> samples.add(bytes to elapsed); true }
            val factory = AlternateDataSource.Factory(monitor, upstream)
            val spec = DataSpec.Builder().setUri(original).setPosition(3).setLength(4).build()
            assertArrayEquals(byteArrayOf(3, 4, 5, 6), factory.read(spec))
            assertEquals(listOf(original to 3L, backup to 5L) +
                if (failBackup) listOf(original to 5L) else emptyList(), opens)
            assertEquals(2L, samples.first().first)
            assertEquals(1100L, samples.first().second)
        }
    }

    @Test fun connectionFailureKeepsRangeAndReusesBackupForNextSegment() {
        val urls = mutableListOf<String>()
        val original = "https://primary.invalid/stream"
        val backup = "https://backup.invalid/track?token=a%2Fb"
        com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
        val factory = AlternateDataSource.Factory(DataSource.Factory {
            val source = ByteArrayDataSource(ByteArray(32) { it.toByte() })
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    urls.add(dataSpec.uri.toString())
                    if (urls.last() == original) {
                        throw androidx.media3.datasource.HttpDataSource.HttpDataSourceException.createForIOException(
                            java.net.ConnectException(), dataSpec,
                            androidx.media3.datasource.HttpDataSource.HttpDataSourceException.TYPE_OPEN)
                    }
                    return source.open(dataSpec)
                }
            }
        })
        val range = DataSpec.Builder().setUri(original).setPosition(8).setLength(2).build()
        repeat(2) { assertArrayEquals(byteArrayOf(8, 9), factory.read(range)) }
        assertEquals(listOf(original, backup, backup), urls)
    }

    @Test fun shortRangeResumesButUnknownLengthEndsNormally() {
        val original = "https://primary.invalid/short"
        val backup = "https://backup.invalid/complete"
        com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
        val opens = mutableListOf<Long>()
        val factory = AlternateDataSource.Factory(DataSource.Factory {
            val source = ByteArrayDataSource(ByteArray(16) { it.toByte() })
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    opens.add(dataSpec.position)
                    return source.open(if (dataSpec.uri.toString() == original) dataSpec.subrange(0, 2) else dataSpec)
                }
            }
        })
        val range = DataSpec.Builder().setUri(original).setPosition(3)
        assertArrayEquals(byteArrayOf(3, 4), factory.read(range.build()))
        assertArrayEquals(byteArrayOf(3, 4, 5, 6), factory.read(range.setLength(4).build()))
        assertEquals(listOf(3L, 3L, 5L), opens)
    }

    @Test fun interruptedReadResumesAtFirstUndeliveredByte() {
        val original = "https://primary.invalid/partial"
        val backup = "https://backup.invalid/track?ticket=a%2Fb"
        com.aritxonly.bdfun.core.domain.PlaybackAlternates.register(original, backup)
        val ranges = mutableListOf<Pair<Long, Long>>()
        val factory = AlternateDataSource.Factory(DataSource.Factory {
            val source = ByteArrayDataSource(ByteArray(32) { it.toByte() })
            object : DataSource by source {
                lateinit var spec: DataSpec
                var started = false

                override fun open(dataSpec: DataSpec): Long {
                    spec = dataSpec
                    ranges.add(spec.position to spec.length)
                    return source.open(spec)
                }

                override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                    if (started && spec.uri.toString() == original) {
                        throw androidx.media3.datasource.HttpDataSource.HttpDataSourceException.createForIOException(
                            java.net.SocketTimeoutException(), spec,
                            androidx.media3.datasource.HttpDataSource.HttpDataSourceException.TYPE_READ)
                    }
                    started = true
                    return source.read(buffer, offset, minOf(2, length))
                }
            }
        })
        val range = DataSpec.Builder().setUri(original).setPosition(8).setLength(5).build()
        assertArrayEquals(byteArrayOf(8, 9, 10, 11, 12), factory.read(range))
        assertEquals(listOf(8L to 5L, 10L to 3L), ranges)
    }

    @Test fun replayAndSeekReadBufferedBytesWithoutOpeningTheUpstream() {
        val payload = ByteArray(64) { it.toByte() }
        var upstreamOpens = 0
        val upstream = DataSource.Factory {
            val source = ByteArrayDataSource(payload)
            object : DataSource by source {
                override fun open(dataSpec: DataSpec): Long {
                    upstreamOpens++
                    return source.open(dataSpec)
                }
            }
        }
        val factory = PlaybackReplayCache.wrap(RuntimeEnvironment.getApplication(), upstream)
        val uri = Uri.parse("https://example.invalid/replay-cache-test.m4s")
        val first = DataSpec.Builder().setUri(uri).build()
        val replay = first.buildUpon().setPosition(8).setLength(16).build()

        assertArrayEquals(payload, factory.read(first))
        assertArrayEquals(payload.copyOfRange(8, 24), factory.read(replay))
        assertEquals(1, upstreamOpens)
    }

    private fun DataSource.Factory.read(spec: DataSpec): ByteArray =
        DataSourceInputStream(createDataSource(), spec).use { it.readBytes() }
}
