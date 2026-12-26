package com.aritxonly.bdfun.account

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import com.musicfusion.playback.android.Media3PlaybackEngine
import com.musicfusion.playback.api.MediaSourceType
import com.musicfusion.playback.api.PlaybackEngine
import com.musicfusion.playback.api.PlaybackListener
import com.musicfusion.playback.api.PlaybackMedia
import com.musicfusion.playback.api.PlaybackProgress
import com.musicfusion.playback.api.PlaybackState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.random.Random

data class MusicQueueItem(
    val provider: HyperSonaProvider,
    val track: HyperSonaTrack,
    val url: String,
    val localPath: String? = null,
) {
    val isLocal: Boolean get() = localPath != null
}

data class MusicPlaybackState(
    val queue: List<MusicQueueItem> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: Int = 0,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val lyricInfo: String = "",
    val lyrics: HyperSonaLyrics? = null,
    val lyricsLoading: Boolean = false,
    val quality: MusicQuality = MusicQuality.STANDARD,
    val actualQuality: MusicQuality? = null,
    val qualityCodec: String = "",
    val qualityBitrate: Int = 0,
    val qualityOptions: List<MusicQualityOption> = emptyList(),
    val qualityOptionsLoading: Boolean = false,
    val qualityOptionsFailed: Boolean = false,
    val qualityErrorText: String? = null,
    val qualityErrorTick: Long = 0,
    /** 定时关闭剩余毫秒；0 表示未开启。 */
    val sleepTimerRemainingMs: Long = 0L,
) {
    val current: MusicQueueItem? get() = queue.getOrNull(index)
}

/** App-scoped Media3 engine shared by playlist rows, the mini player and the full player. */
object MusicPlayback {
    private const val REPEAT_OFF = 0
    private const val REPEAT_ALL = 1
    private const val REPEAT_ONE = 2
    private const val PLAYBACK_MODE_PREFS = "music_playback"
    private const val KEY_SHUFFLE = "shuffle"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    @Volatile private var player: PlaybackEngine? = null
    private val lyricScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playbackScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var playRequestId = 0L
    @Volatile private var lyricRequestId = 0L
    @Volatile private var lyricJob: Job? = null
    @Volatile private var activeLyricKey: String? = null
    @Volatile private var qualityOptionsJob: Job? = null
    @Volatile private var qualityOptionsKey: String? = null
    private val lyricCache = mutableMapOf<String, HyperSonaLyrics?>()
    @Volatile private var lyricInfoEnabled = true
    @Volatile private var lastLyricInfoPayload = ""
    private var sleepTimerJob: Job? = null
    private val mutableState = MutableStateFlow(MusicPlaybackState())
    val state: StateFlow<MusicPlaybackState> = mutableState.asStateFlow()

    @Synchronized
    private fun engine(context: Context): PlaybackEngine = player ?: Media3PlaybackEngine(context.applicationContext).also { created ->
        created.addListener(object : PlaybackListener {
            override fun onProgress(progress: PlaybackProgress) {
                publish(positionMs = progress.positionMs, durationMs = progress.durationMs ?: 0, isPlaying = progress.isPlaying)
            }

            override fun onStateChanged(state: PlaybackState) {
                if (state != PlaybackState.COMPLETED) return
                // Defer out of the engine callback so seeking/re-preparing the same ExoPlayer
                // never re-enters Media3 while it is still dispatching STATE_ENDED.
                mainHandler.post { handleCompletion() }
            }
        })
        player = created
    }

    @Volatile private lateinit var appContext: Context

    @Synchronized
    fun play(context: Context, provider: HyperSonaProvider, track: HyperSonaTrack, url: String) =
        playQueue(context, listOf(MusicQueueItem(provider, track, url)), 0)

    @Synchronized
    fun playQueue(context: Context, queue: List<MusicQueueItem>, startIndex: Int = 0) {
        appContext = context.applicationContext
        val filterVip = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
            .getBoolean(com.aritxonly.bdfun.core.domain.VIP_TRACK_FILTER_PREF_KEY, false)
        // Remote entries only carry metadata; playIndex resolves their signed URL on demand.
        val playableEntries = queue.mapIndexedNotNull { originalIndex, item ->
            val playable = (item.isLocal || item.url.isNotBlank() || item.track.id.isNotBlank()) &&
                !(filterVip && !item.isLocal && item.track.isVip)
            if (playable) originalIndex to item else null
        }
        if (playableEntries.isEmpty()) return
        val playable = playableEntries.map { it.second }
        val selected = playableEntries.indexOfFirst { it.first == startIndex }.takeIf { it >= 0 }
            ?: playableEntries.indexOfFirst { it.first >= startIndex }.takeIf { it >= 0 }
            ?: playable.lastIndex
        val engine = engine(context)
        lyricInfoEnabled = context.getSharedPreferences("music_lyrics", Context.MODE_PRIVATE)
            .getBoolean("lyric_info_enabled", true)
        val playbackMode = appContext.getSharedPreferences(PLAYBACK_MODE_PREFS, Context.MODE_PRIVATE)
        val shuffle = playbackMode.getBoolean(KEY_SHUFFLE, mutableState.value.shuffle)
        val repeatMode = playbackMode.getInt(KEY_REPEAT_MODE, mutableState.value.repeatMode).coerceIn(REPEAT_OFF, REPEAT_ONE)
        ContextCompat.startForegroundService(context.applicationContext,
            Intent(context.applicationContext, com.aritxonly.bdfun.MusicNotificationService::class.java))
        mutableState.value = MusicPlaybackState(
            queue = playable,
            index = selected,
            shuffle = shuffle,
            repeatMode = repeatMode,
            quality = MusicQualitySettings.defaultQuality(appContext, playable[selected].provider),
            sleepTimerRemainingMs = mutableState.value.sleepTimerRemainingMs,
        )
        playIndex(selected)
    }

    fun toggle() {
        val engine = player ?: return
        val shouldPlay = !mutableState.value.playing
        if (shouldPlay) engine.play() else engine.pause()
        publish(isPlaying = shouldPlay)
    }

    /** MediaSession/系统媒体按钮的「播放」只负责开始或继续，不能被空闲状态误切回暂停。 */
    fun play() {
        val engine = player ?: return
        if (engine.play() is com.musicfusion.playback.api.PlaybackResult.Success) {
            publish(isPlaying = true)
        }
    }

    fun pause() {
        player?.pause()
        publish(isPlaying = false)
    }

    /** 设置倒计时自动暂停（分钟）；0 或负数表示取消。计时在播放器对象内运行，后台/锁屏同样生效。 */
    fun setSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        val totalMs = minutes.coerceAtMost(24 * 60) * 60_000L
        val endAt = android.os.SystemClock.elapsedRealtime() + totalMs
        mutableState.value = mutableState.value.copy(sleepTimerRemainingMs = totalMs)
        sleepTimerJob = playbackScope.launch {
            while (true) {
                val remaining = (endAt - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                if (remaining <= 0L) {
                    finishSleepTimer()
                    return@launch
                }
                mutableState.value = mutableState.value.copy(sleepTimerRemainingMs = remaining)
                kotlinx.coroutines.delay(1_000L)
            }
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        if (mutableState.value.sleepTimerRemainingMs != 0L) {
            mutableState.value = mutableState.value.copy(sleepTimerRemainingMs = 0L)
        }
    }

    private fun finishSleepTimer() {
        sleepTimerJob = null
        player?.pause()
        mutableState.value = mutableState.value.copy(playing = false, sleepTimerRemainingMs = 0L)
    }

    fun next() {
        val snapshot = mutableState.value
        when {
            snapshot.shuffle && snapshot.queue.size > 1 -> playIndex(randomQueueIndex(snapshot))
            snapshot.index < snapshot.queue.lastIndex -> playIndex(snapshot.index + 1)
            snapshot.repeatMode == REPEAT_ALL && snapshot.queue.isNotEmpty() -> playIndex(0)
        }
    }
    fun playIndex(index: Int) {
        val snapshot = mutableState.value
        val requestedItem = snapshot.queue.getOrNull(index) ?: return
        val engine = player ?: return
        lyricJob?.cancel()
        qualityOptionsJob?.cancel()
        qualityOptionsKey = null
        val requestedQuality = MusicQualitySettings.defaultQuality(appContext, requestedItem.provider)
        val requestId = synchronized(this) {
            playRequestId += 1
            lyricRequestId += 1
            activeLyricKey = null
            lastLyricInfoPayload = ""
            playRequestId
        }
        engine.pause()
        mutableState.value = snapshot.copy(
            index = index,
            playing = false,
            positionMs = 0,
            durationMs = requestedItem.track.durationMs ?: 0,
            lyrics = null,
            lyricsLoading = true,
            lyricInfo = "",
            quality = requestedQuality,
            actualQuality = null,
            qualityCodec = "",
            qualityBitrate = 0,
            qualityOptions = emptyList(),
            qualityOptionsLoading = false,
            qualityOptionsFailed = false,
            qualityErrorText = null,
        )
        playbackScope.launch {
            if (requestedItem.isLocal) {
                val localPath = requestedItem.localPath
                if (localPath.isNullOrBlank()) {
                    mutableState.value = mutableState.value.copy(lyricsLoading = false)
                    return@launch
                }
                engine.prepare(requestedItem.toPlaybackMedia())
                engine.play()
                publish(index = index, isPlaying = true, positionMs = 0)
                mutableState.value = mutableState.value.copy(
                    lyrics = null,
                    lyricsLoading = false,
                    lyricInfo = "",
                    qualityOptions = emptyList(),
                    qualityOptionsLoading = false,
                    qualityOptionsFailed = false,
                )
                return@launch
            }
            // HyperSona resolves remote media when a track is selected. Queue
            // entries only carry metadata; an earlier signed URL can expire
            // while another song is playing.
            val resolved = runCatching {
                HyperSonaAuthBackend.get(appContext)
                    .resolvePlayback(requestedItem.provider, requestedItem.track, requestedQuality)
            }.getOrNull()
            if (requestId != playRequestId) return@launch
            val refreshedUrl = resolved?.url
            val item = if (!refreshedUrl.isNullOrBlank()) requestedItem.copy(url = refreshedUrl) else requestedItem
            if (item.url.isBlank()) {
                mutableState.value = mutableState.value.copy(lyricsLoading = false)
                return@launch
            }
            val currentQueue = mutableState.value.queue.toMutableList().also { it[index] = item }
            mutableState.value = mutableState.value.copy(
                queue = currentQueue,
                actualQuality = resolved?.quality,
                qualityCodec = resolved?.codec.orEmpty(),
                qualityBitrate = resolved?.bitrate ?: 0,
            )
            engine.prepare(item.toPlaybackMedia())
            engine.play()
            publish(index = index, isPlaying = true, positionMs = 0)
            loadLyrics(appContext, item)
        }
    }
    private fun handleCompletion() {
        val snapshot = mutableState.value
        if (snapshot.queue.isEmpty() || snapshot.index !in snapshot.queue.indices) {
            publish(isPlaying = false)
            return
        }
        when {
            snapshot.repeatMode == REPEAT_ONE -> {
                val engine = player ?: return
                if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "MUSIC_PLAY",
                        "completion repeatOne index=${snapshot.index} provider=${snapshot.current?.provider?.name}",
                    )
                }
                engine.seekTo(0)
                engine.play()
                publish(isPlaying = true, positionMs = 0)
            }
            snapshot.shuffle && snapshot.queue.size > 1 -> playIndex(randomQueueIndex(snapshot))
            snapshot.index < snapshot.queue.lastIndex -> playIndex(snapshot.index + 1)
            snapshot.repeatMode == REPEAT_ALL -> playIndex(0)
            else -> publish(isPlaying = false)
        }
    }

    fun toggleShuffle() {
        val snapshot = mutableState.value
        if (snapshot.shuffle) {
            publish(shuffle = false)
            persistPlaybackMode(shuffle = false, repeatMode = snapshot.repeatMode)
        } else {
            // 随机播放与循环模式互斥：开启随机时关闭循环。
            publish(shuffle = true, repeatMode = REPEAT_OFF)
            persistPlaybackMode(shuffle = true, repeatMode = REPEAT_OFF)
        }
    }

    fun cycleRepeat() {
        val snapshot = mutableState.value
        if (snapshot.shuffle) {
            // 从随机模式点循环键：退出随机并进入列表循环。
            publish(shuffle = false, repeatMode = REPEAT_ALL)
            persistPlaybackMode(shuffle = false, repeatMode = REPEAT_ALL)
            return
        }
        val next = when (snapshot.repeatMode) {
            REPEAT_OFF -> REPEAT_ALL
            REPEAT_ALL -> REPEAT_ONE
            else -> REPEAT_OFF
        }
        publish(repeatMode = next)
        persistPlaybackMode(shuffle = false, repeatMode = next)
    }

    private fun persistPlaybackMode(shuffle: Boolean, repeatMode: Int) {
        if (!::appContext.isInitialized) return
        appContext.getSharedPreferences(PLAYBACK_MODE_PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_SHUFFLE, shuffle)
            .putInt(KEY_REPEAT_MODE, repeatMode)
            .apply()
    }
    fun previous() {
        val snapshot = mutableState.value
        when {
            snapshot.positionMs > 3_000 -> seek(0)
            snapshot.index > 0 -> playIndex(snapshot.index - 1)
            snapshot.repeatMode == REPEAT_ALL && snapshot.queue.isNotEmpty() -> playIndex(snapshot.queue.lastIndex)
        }
    }
    fun seek(positionMs: Long) {
        player?.seekTo(positionMs.coerceAtLeast(0))
        publish(positionMs = positionMs.coerceAtLeast(0))
    }

    /** Switch the current track's quality, saving it as the provider's default. */
    fun selectQuality(context: Context, quality: MusicQuality) {
        val snapshot = mutableState.value
        val item = snapshot.current ?: return
        if (item.isLocal) return
        val provider = item.provider
        MusicQualitySettings.setDefaultQuality(context, provider, quality)
        if (snapshot.quality == quality && snapshot.actualQuality == quality) return
        val engine = player ?: return
        val progress = engine.progress()
        val position = progress.positionMs.takeIf { it > 0 } ?: snapshot.positionMs
        val wasPlaying = progress.isPlaying || snapshot.playing
        val requestId = synchronized(this) {
            playRequestId += 1
            playRequestId
        }
        engine.pause()
        mutableState.value = snapshot.copy(
            quality = quality,
            actualQuality = null,
            qualityCodec = "",
            qualityBitrate = 0,
            playing = false,
            positionMs = position,
            qualityErrorText = null,
        )
        playbackScope.launch {
            val resolved = runCatching {
                HyperSonaAuthBackend.get(appContext).resolvePlayback(provider, item.track, quality)
            }.getOrNull()
            if (requestId != playRequestId) return@launch
            val latest = mutableState.value
            val current = latest.current ?: return@launch
            if (current.provider != provider || current.track.id != item.track.id) return@launch
            if (resolved == null || resolved.url.isBlank()) {
                if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                    com.aritxonly.bdfun.data.LogCollector.record(
                        "MUSIC_QUALITY",
                        "switch_failed provider=$provider requested=${quality.name}",
                    )
                }
                if (wasPlaying) engine.play()
                mutableState.value = latest.copy(
                    quality = snapshot.quality,
                    actualQuality = snapshot.actualQuality,
                    qualityCodec = snapshot.qualityCodec,
                    qualityBitrate = snapshot.qualityBitrate,
                    playing = wasPlaying,
                    positionMs = position,
                    qualityErrorText = "无法切换到${MusicQualitySettings.label(provider, quality)}",
                    qualityErrorTick = latest.qualityErrorTick + 1,
                )
                return@launch
            }
            if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "MUSIC_QUALITY",
                    "switch provider=$provider requested=${quality.name} actual=${resolved.quality.name} " +
                        "codec=${resolved.codec} bitrate=${resolved.bitrate} positionMs=$position wasPlaying=$wasPlaying",
                )
            }
            val updatedItem = item.copy(url = resolved.url)
            val queue = latest.queue.toMutableList().also { it[latest.index] = updatedItem }
            mutableState.value = latest.copy(
                queue = queue,
                quality = quality,
                actualQuality = resolved.quality,
                qualityCodec = resolved.codec,
                qualityBitrate = resolved.bitrate,
                positionMs = position,
                playing = false,
            )
            engine.prepare(updatedItem.toPlaybackMedia())
            engine.seekTo(position)
            if (wasPlaying) engine.play()
            publish(positionMs = position, isPlaying = wasPlaying)
        }
    }

    /** Apply a changed default quality to the current track when its provider matches. */
    fun applyDefaultQuality(context: Context, provider: HyperSonaProvider, quality: MusicQuality) {
        MusicQualitySettings.setDefaultQuality(context, provider, quality)
        val snapshot = mutableState.value
        val current = snapshot.current ?: return
        if (current.provider == provider && (snapshot.quality != quality || snapshot.actualQuality != quality)) {
            selectQuality(context, quality)
        }
    }

    /** Load the current track's provider-specific available quality list for the player menu. */
    fun refreshQualityOptions(provider: HyperSonaProvider, track: HyperSonaTrack, force: Boolean = false) {
        val key = "${provider.name}:${track.id}"
        val state = mutableState.value
        if (!force && qualityOptionsKey == key && (state.qualityOptions.isNotEmpty() || state.qualityOptionsLoading)) return
        qualityOptionsJob?.cancel()
        qualityOptionsKey = key
        mutableState.value = state.copy(
            qualityOptions = if (force) state.qualityOptions else emptyList(),
            qualityOptionsLoading = true,
            qualityOptionsFailed = false,
        )
        qualityOptionsJob = lyricScope.launch {
            val fetched = runCatching {
                if (!::appContext.isInitialized) return@launch
                HyperSonaAuthBackend.get(appContext).qualityOptions(provider, track)
            }.getOrNull().orEmpty()
            val options = fetched.ifEmpty { MusicQualitySettings.catalog(provider).map { MusicQualityOption(it) } }
            val latest = mutableState.value
            if (latest.current?.provider != provider || latest.current?.track?.id != track.id) return@launch
            mutableState.value = latest.copy(
                qualityOptions = options,
                qualityOptionsLoading = false,
                qualityOptionsFailed = fetched.isEmpty(),
            )
        }
    }

    private fun publishLyrics(item: MusicQueueItem, lyrics: HyperSonaLyrics?) {
        val current = mutableState.value.current
        if (current?.let { it.provider == item.provider && it.track.id == item.track.id } != true) return
        val track = item.track
        val payload = buildLyricInfoPayload(track, lyrics)
        if (com.aritxonly.bdfun.BuildConfig.DEBUG) {
            com.aritxonly.bdfun.data.LogCollector.record(
                "MUSIC_LYRICS",
                "lyric_info provider=${item.provider} chars=${payload.length} " +
                    "hasRawLyric=${payload.contains("\"rawLyric\"")} hasLyric=${payload.contains("\"lyric\":\"[")}",
            )
        }
        lastLyricInfoPayload = payload
        mutableState.value = mutableState.value.copy(
            lyricInfo = payload.takeIf { lyricInfoEnabled }.orEmpty(),
            lyrics = lyrics,
            lyricsLoading = false,
        )
    }

    private fun MusicQueueItem.toPlaybackMedia(): PlaybackMedia {
        val local = localPath
        if (local != null) {
            return PlaybackMedia(
                id = "local:${track.id}",
                title = track.title.ifBlank { "未知歌曲" },
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                sourceType = MediaSourceType.LOCAL_FILE,
                localFilePath = local,
            )
        }
        return PlaybackMedia(
            id = "${provider.name}:${track.id}",
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs,
            mimeType = "audio/mpeg",
            sourceType = MediaSourceType.REMOTE_URL,
            remoteUrl = url,
        )
    }

    fun setLyricInfoEnabled(context: Context, enabled: Boolean) {
        lyricInfoEnabled = enabled
        if (!::appContext.isInitialized) appContext = context.applicationContext
        mutableState.value = mutableState.value.copy(
            lyricInfo = lastLyricInfoPayload.takeIf { enabled }.orEmpty(),
        )
    }

    private fun loadLyrics(context: Context, item: MusicQueueItem) {
        if (item.isLocal) {
            publishLyrics(item, null)
            return
        }
        val key = "${item.provider.name}:${item.track.id}"
        val request = synchronized(this) {
            val hasCachedResult = lyricCache.containsKey(key)
            val cachedLyrics = lyricCache[key]
            val alreadyLoading = activeLyricKey == key && lyricJob?.isActive == true
            if (!alreadyLoading && !hasCachedResult) {
                activeLyricKey = key
                lyricJob?.cancel()
                lyricRequestId++
            }
            Triple(lyricRequestId, hasCachedResult, cachedLyrics) to alreadyLoading
        }
        mutableState.value = mutableState.value.copy(lyricInfo = "", lyrics = null, lyricsLoading = true)
        if (request.first.second) {
            publishLyrics(item, request.first.third)
            return
        }
        if (request.second) return
        val requestId = request.first.first
        lyricJob = lyricScope.launch {
            com.aritxonly.bdfun.data.LogCollector.record(
                "MUSIC_LYRICS",
                "lookup_started provider=${item.provider} trackIdPresent=${item.track.id.isNotBlank()} " +
                    "playbackIdPresent=${!item.track.playbackId.isNullOrBlank()} " +
                    "kugouAudioIdPresent=${!item.track.kugouAlbumAudioId.isNullOrBlank()} " +
                    "durationMs=${item.track.durationMs ?: 0}",
            )
            val lyrics = try {
                HyperSonaAuthBackend.get(context.applicationContext).lyrics(item.provider, item.track)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                com.aritxonly.bdfun.data.LogCollector.record(
                    "MUSIC_LYRICS",
                    "lookup_exception provider=${item.provider} type=${error.javaClass.simpleName}",
                )
                null
            }
            com.aritxonly.bdfun.data.LogCollector.record(
                "MUSIC_LYRICS",
                "lookup_finished provider=${item.provider} available=${lyrics != null} " +
                    "textChars=${lyrics?.text?.length ?: 0}",
            )
            val isLatest = synchronized(this@MusicPlayback) { requestId == lyricRequestId }
            val isCurrent = mutableState.value.current?.let {
                it.provider == item.provider && it.track.id == item.track.id
            } == true
            if (isLatest && isCurrent) {
            // Do not permanently cache a transient provider/network miss. A
            // later visit to this queue item must be allowed to retry, just as
            // HyperSona's graph retries uncached failed lyric lookups.
            if (lyrics != null) synchronized(this@MusicPlayback) { lyricCache[key] = lyrics }
                publishLyrics(item, lyrics)
            }
        }
    }

    /** Called by visible Compose surfaces to keep the seek display current without a second engine. */
    fun syncPosition() {
        val engine = player ?: return
        val progress = engine.progress()
        publish(positionMs = progress.positionMs, durationMs = progress.durationMs ?: 0, isPlaying = progress.isPlaying)
    }

    private fun publish(
        index: Int? = null,
        positionMs: Long? = null,
        durationMs: Long? = null,
        isPlaying: Boolean? = null,
        shuffle: Boolean? = null,
        repeatMode: Int? = null,
    ) {
        val old = mutableState.value
        mutableState.value = old.copy(
            index = index ?: old.index,
            positionMs = positionMs ?: old.positionMs,
            durationMs = durationMs ?: old.durationMs,
            playing = isPlaying ?: old.playing,
            shuffle = shuffle ?: old.shuffle,
            repeatMode = repeatMode ?: old.repeatMode,
        )
    }

    /** HyperSona selects a new queue index when shuffle is enabled, while the
     * visible queue itself remains in its original order. */
    private fun randomQueueIndex(snapshot: MusicPlaybackState): Int {
        if (snapshot.queue.size <= 1) return snapshot.index.coerceAtLeast(0)
        val candidate = Random.nextInt(snapshot.queue.size - 1)
        return if (candidate >= snapshot.index) candidate + 1 else candidate
    }
}
