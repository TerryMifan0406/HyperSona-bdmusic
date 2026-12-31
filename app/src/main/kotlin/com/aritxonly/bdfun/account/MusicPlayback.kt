package com.aritxonly.bdfun.account

import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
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
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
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
    val playbackErrorText: String? = null,
    val playbackErrorTick: Long = 0L,
    /** 底部小弹窗通知（如官方线路 VIP 歌曲试听 5 秒后自动跳过）。 */
    val playbackNoticeText: String? = null,
    val playbackNoticeTick: Long = 0L,
    /** 定时关闭剩余毫秒；0 表示未开启。 */
    val sleepTimerRemainingMs: Long = 0L,
) {
    val current: MusicQueueItem? get() = queue.getOrNull(index)
}

/** App-scoped Media3 engine shared by playlist rows, the mini player and the full player. */
object MusicPlayback {
    private const val TAG = "MusicPlayback"
    private const val REPEAT_OFF = 0
    private const val REPEAT_ALL = 1
    private const val REPEAT_ONE = 2
    private const val PLAYBACK_MODE_PREFS = "music_playback"
    private const val KEY_SHUFFLE = "shuffle"
    private const val KEY_REPEAT_MODE = "repeat_mode"
    private const val OFFICIAL_VIP_PREVIEW_MS = 5_000L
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
    private var officialVipPreviewJob: Job? = null
    private var bluetoothPauseCallback: AudioDeviceCallback? = null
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
        ensureBluetoothPauseMonitor(context.applicationContext)
        player = created
    }

    /**
     * 蓝牙输出断开时自动暂停。监听挂在进程级播放单例上，不随通知服务销毁而失效；
     * 只在真正有蓝牙输出被移除且已无其它蓝牙输出时触发，A2DP 切 SCO 不会误暂停。
     */
    @Synchronized
    private fun ensureBluetoothPauseMonitor(context: Context) {
        if (bluetoothPauseCallback != null) return
        val audioManager = context.getSystemService(AudioManager::class.java) ?: return
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                handleAudioDevicesRemoved(context, audioManager, removedDevices)
            }
        }
        runCatching {
            audioManager.registerAudioDeviceCallback(callback, mainHandler)
        }.onSuccess {
            bluetoothPauseCallback = callback
        }
    }

    private fun handleAudioDevicesRemoved(
        context: Context,
        audioManager: AudioManager,
        removedDevices: Array<out AudioDeviceInfo>,
    ) {
        val removedBluetoothOutput = removedDevices.any { isBluetoothAudioOutputType(it.type) }
        if (!removedBluetoothOutput) return
        val shouldPause = shouldPauseMusicOnBluetoothDisconnect(
            enabled = BluetoothPlaybackPauseSetting.isEnabled(context),
            playing = mutableState.value.playing,
            removedBluetoothOutput = true,
            bluetoothOutputRemaining = hasConnectedBluetoothOutput(audioManager),
        )
        if (!shouldPause) return
        Log.d(TAG, "bluetooth audio output disconnected, pausing playback")
        pause()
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
        val engine = player
        if (engine == null) {
            val snapshot = mutableState.value
            if (snapshot.index in snapshot.queue.indices) playIndex(snapshot.index)
            return
        }
        val shouldPlay = !mutableState.value.playing
        if (shouldPlay) engine.play() else engine.pause()
        publish(isPlaying = shouldPlay)
    }

    /** MediaSession/系统媒体按钮的「播放」只负责开始或继续，不能被空闲状态误切回暂停。 */
    fun play() {
        val engine = player
        if (engine == null) {
            val snapshot = mutableState.value
            if (snapshot.index in snapshot.queue.indices) playIndex(snapshot.index)
            return
        }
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
    fun playIndex(index: Int) = playIndex(index, skipAttempts = 0)

    private fun playIndex(index: Int, skipAttempts: Int) {
        if (!::appContext.isInitialized) return
        val snapshot = mutableState.value
        val requestedItem = snapshot.queue.getOrNull(index) ?: return
        val engine = engine(appContext)
        officialVipPreviewJob?.cancel()
        officialVipPreviewJob = null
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
        val pendingQueue = snapshot.queue.toMutableList().also { queue ->
            val current = queue.getOrNull(index) ?: return
            queue[index] = if (current.isLocal) current else current.copy(url = "")
        }
        mutableState.value = snapshot.copy(
            queue = pendingQueue,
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
            playbackErrorText = null,
        )
        playbackScope.launch {
            if (requestedItem.isLocal) {
                val localPath = requestedItem.localPath
                if (localPath.isNullOrBlank()) {
                    val nextIndex = nextIndexForAutoSkip(mutableState.value, index, skipAttempts)
                    if (nextIndex != null) {
                        playIndex(nextIndex, skipAttempts + 1)
                        return@launch
                    }
                    abandonPlayback(engine, "无法播放本地文件")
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
            val resolution = resolveMusicSource(requestedItem.provider, requestedItem.track, requestedQuality)
            if (requestId != playRequestId) return@launch
            val resolved = resolution.source
            // Never fall back to a stale queue URL: an earlier LX-resolved URL must not
            // keep playing after the source was deleted or the switch was turned off.
            val usingOfficialRoute = !LxSourceManager.isEnabled(appContext)
            if (resolved == null || resolved.url.isBlank()) {
                val reason = resolution.error ?: "无法获取播放地址"
                val nextIndex = nextIndexForAutoSkip(mutableState.value, index, skipAttempts)
                if (usingOfficialRoute && requestedItem.track.isVip) {
                    notifyPlayback(
                        if (nextIndex != null) "VIP 歌曲官方线路无法播放，已自动跳过"
                        else "VIP 歌曲官方线路无法播放",
                    )
                }
                if (nextIndex != null) {
                    Log.d(TAG, "auto skip provider=${requestedItem.provider} track=${requestedItem.track.id} reason=$reason next=$nextIndex")
                    playIndex(nextIndex, skipAttempts + 1)
                    return@launch
                }
                abandonPlayback(engine, reason)
                return@launch
            }
            val item = requestedItem.copy(url = resolved.url)
            val currentQueue = mutableState.value.queue.toMutableList().also { it[index] = item }
            mutableState.value = mutableState.value.copy(
                queue = currentQueue,
                actualQuality = resolved.quality,
                qualityCodec = resolved.codec,
                qualityBitrate = resolved.bitrate,
            )
            val prepared = engine.prepare(item.toPlaybackMedia())
            if (prepared is com.musicfusion.playback.api.PlaybackResult.Failure) {
                val nextIndex = nextIndexForAutoSkip(mutableState.value, index, skipAttempts)
                if (usingOfficialRoute && requestedItem.track.isVip) {
                    notifyPlayback(
                        if (nextIndex != null) "VIP 歌曲官方线路无法播放，已自动跳过"
                        else "VIP 歌曲官方线路无法播放",
                    )
                }
                if (nextIndex != null) {
                    Log.d(TAG, "auto skip provider=${requestedItem.provider} track=${requestedItem.track.id} reason=prepare_failed next=$nextIndex")
                    playIndex(nextIndex, skipAttempts + 1)
                    return@launch
                }
                abandonPlayback(engine, "播放源无法加载")
                return@launch
            }
            engine.play()
            publish(index = index, isPlaying = true, positionMs = 0)
            if (usingOfficialRoute && requestedItem.track.isVip && resolved.isTrial) {
                scheduleOfficialVipPreviewEnd(engine, requestId, requestedItem, index)
            }
            loadLyrics(appContext, item)
        }
    }

    /**
     * Pick the next queue entry after a failed track, stopping after one full pass so a
     * queue of unplayable VIP tracks can never spin forever.
     */
    private fun nextIndexForAutoSkip(snapshot: MusicPlaybackState, currentIndex: Int, skipAttempts: Int): Int? {
        val size = snapshot.queue.size
        if (size <= 1) return null
        if (skipAttempts + 1 >= size) return null
        val index = currentIndex.coerceIn(0, size - 1)
        return when {
            index < size - 1 -> index + 1
            snapshot.repeatMode == REPEAT_ALL -> 0
            else -> null
        }
    }

    private fun vipPreviewSkipEnabled(): Boolean {
        val prefs = appContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        return prefs.getBoolean(com.aritxonly.bdfun.core.domain.VIP_PREVIEW_SKIP_PREF_KEY, true) &&
            !prefs.getBoolean(com.aritxonly.bdfun.core.domain.VIP_TRACK_FILTER_PREF_KEY, false)
    }

    /**
     * Only official trial streams (no VIP playback permission) are candidates for the 5s cap.
     * The setting is read live so turning it off during playback lets the default 30s preview
     * continue; every skipped VIP track resets the failure-skip counter so consecutive VIP
     * tracks each get their own 5s instead of stopping the queue.
     */
    private fun scheduleOfficialVipPreviewEnd(
        engine: PlaybackEngine,
        requestId: Long,
        item: MusicQueueItem,
        index: Int,
    ) {
        officialVipPreviewJob?.cancel()
        officialVipPreviewJob = playbackScope.launch {
            while (isActive) {
                if (requestId != playRequestId || player !== engine) return@launch
                val progress = runCatching { engine.progress() }.getOrNull() ?: return@launch
                if (progress.positionMs >= OFFICIAL_VIP_PREVIEW_MS) {
                    if (!vipPreviewSkipEnabled()) {
                        officialVipPreviewJob = null
                        return@launch
                    }
                    val snapshot = mutableState.value
                    val current = snapshot.current ?: return@launch
                    if (snapshot.index != index || current.provider != item.provider || current.track.id != item.track.id) {
                        return@launch
                    }
                    val nextIndex = nextIndexForAutoSkip(snapshot, index, 0)
                    officialVipPreviewJob = null
                    if (nextIndex != null) {
                        notifyPlayback("VIP 歌曲官方线路仅试听 5 秒，已自动跳过")
                        Log.d(TAG, "official vip auto skip provider=${item.provider} track=${item.track.id} next=$nextIndex")
                        playIndex(nextIndex, 0)
                    } else {
                        notifyPlayback("VIP 歌曲官方线路仅试听 5 秒，已停止播放")
                        Log.d(TAG, "official vip stop provider=${item.provider} track=${item.track.id}")
                        stopPlaybackSilently(engine)
                    }
                    return@launch
                }
                delay(250)
            }
        }
    }

    private fun notifyPlayback(message: String) {
        val latest = mutableState.value
        mutableState.value = latest.copy(
            playbackNoticeText = message,
            playbackNoticeTick = latest.playbackNoticeTick + 1,
        )
    }

    /** Release the engine without surfacing an error toast (used for the 5s VIP preview cap). */
    private fun stopPlaybackSilently(engine: PlaybackEngine) {
        if (player === engine) player = null
        runCatching { engine.release() }
        val latest = mutableState.value
        mutableState.value = latest.copy(
            playing = false,
            positionMs = 0,
            durationMs = latest.current?.track?.durationMs ?: 0L,
            lyricsLoading = false,
        )
    }

    /** Drop the stale previous media so a failed resolution can never resume the old song. */
    private fun abandonPlayback(engine: PlaybackEngine, message: String) {
        if (player === engine) player = null
        runCatching { engine.release() }
        val latest = mutableState.value
        mutableState.value = latest.copy(
            playing = false,
            positionMs = 0,
            durationMs = latest.current?.track?.durationMs ?: 0L,
            lyricsLoading = false,
            playbackErrorText = message,
            playbackErrorTick = latest.playbackErrorTick + 1,
        )
    }
    private data class TrackResolution(val source: ResolvedMusicSource?, val error: String?)

    /**
     * Port of LX Music's URL pipeline: try the selected source first; if it fails, find the
     * same song on another platform (`findMusic` / toggle source) and try to resolve it there.
     * The queue keeps the original track metadata, so UI/cover stay on the original platform
     * while the audio URL can come from the toggled platform.
     */
    private suspend fun resolveMusicSource(
        provider: HyperSonaProvider,
        track: HyperSonaTrack,
        quality: MusicQuality,
    ): TrackResolution {
        val lxEnabled = LxSourceManager.isEnabled(appContext)
        val primary = resolveSingleSource(provider, track, quality)
        if (primary.source != null) return primary
        // 关闭自定义音源接入时严格走原平台线路，不允许跨平台换源绕过平台限制；
        // 开启但没有任何已激活音源时也同样不能偷偷走平台线路。
        if (!lxEnabled || !LxSourceManager.state.value.hasScript) return primary
        val candidates = try {
            MusicSourceFallback.candidates(appContext, provider, track)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "toggle source search failed provider=$provider track=${track.id}: ${error.message}")
            emptyList()
        }
        for (candidate in candidates) {
            val fallback = if (candidate.lxSource != null && candidate.lxMusicInfo != null) {
                resolveExternalLxSource(candidate.lxSource, candidate.track, candidate.lxMusicInfo, quality)
            } else {
                val candidateProvider = candidate.provider ?: continue
                resolveSingleSource(candidateProvider, candidate.track, quality)
            }
            if (fallback.source != null) {
                Log.d(TAG, "toggle source success ${provider.name}:${track.id} -> ${candidate.label}:${candidate.track.id}")
                return fallback
            }
            Log.d(TAG, "toggle source failed ${candidate.label}:${candidate.track.id} error=${fallback.error}")
        }
        return primary
    }

    private suspend fun resolveExternalLxSource(
        source: String,
        track: HyperSonaTrack,
        musicInfo: JSONObject,
        quality: MusicQuality,
    ): TrackResolution {
        val result = try {
            LxSourceManager.resolveExternalPlayback(appContext, source, track, musicInfo, quality)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            LxSourceResolution(error = "自定义音源解析异常")
        }
        return TrackResolution(result.source, result.error ?: "无法通过自定义音源解析播放地址")
    }

    /**
     * The custom-source switch is an exclusive route for the chosen platform:
     * on => all imported LX sources, off => platform API.
     */
    private suspend fun resolveSingleSource(
        provider: HyperSonaProvider,
        track: HyperSonaTrack,
        quality: MusicQuality,
    ): TrackResolution {
        if (LxSourceManager.isEnabled(appContext)) {
            val result = try {
                LxSourceManager.resolvePlayback(appContext, provider, track, quality)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                LxSourceResolution(error = "自定义音源解析异常")
            }
            return TrackResolution(result.source, result.error ?: "无法通过自定义音源解析播放地址")
        }
        val platform = runCatching {
            HyperSonaAuthBackend.get(appContext).resolvePlayback(provider, track, quality)
        }.getOrNull()
        return TrackResolution(platform, if (platform == null) "无法获取播放地址" else null)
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
            val resolved = resolveMusicSource(provider, item.track, quality).source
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

    /**
     * Re-route the currently loaded remote media after the custom-source switch or active source
     * changes. The old engine is released first, so a stale LX-resolved URL can never resume
     * playing while the new route is resolving.
     */
    fun onSourceRoutingChanged(context: Context) {
        if (!::appContext.isInitialized) appContext = context.applicationContext
        val snapshot = mutableState.value
        val item = snapshot.current ?: return
        if (item.isLocal) return
        val oldEngine = player ?: return
        val progress = oldEngine.progress()
        val position = progress.positionMs.takeIf { it > 0 } ?: snapshot.positionMs
        val wasPlaying = progress.isPlaying || snapshot.playing
        officialVipPreviewJob?.cancel()
        officialVipPreviewJob = null
        val requestId = synchronized(this) {
            playRequestId += 1
            lyricRequestId += 1
            activeLyricKey = null
            playRequestId
        }
        if (player === oldEngine) player = null
        runCatching { oldEngine.release() }
        val pendingQueue = snapshot.queue.toMutableList().also { queue ->
            if (snapshot.index in queue.indices) {
                val current = queue[snapshot.index]
                if (!current.isLocal) queue[snapshot.index] = current.copy(url = "")
            }
        }
        mutableState.value = snapshot.copy(
            queue = pendingQueue,
            playing = false,
            positionMs = position,
            playbackErrorText = null,
        )
        playbackScope.launch {
            val resolution = resolveMusicSource(item.provider, item.track, snapshot.quality)
            if (requestId != playRequestId) return@launch
            val usingOfficialRoute = !LxSourceManager.isEnabled(appContext)
            val resolved = resolution.source
            if (resolved == null || resolved.url.isBlank()) {
                val reason = resolution.error ?: "无法获取播放地址"
                if (wasPlaying) {
                    val nextIndex = nextIndexForAutoSkip(mutableState.value, snapshot.index, 0)
                    if (usingOfficialRoute && item.track.isVip) {
                        notifyPlayback(
                            if (nextIndex != null) "VIP 歌曲官方线路无法播放，已自动跳过"
                            else "VIP 歌曲官方线路无法播放",
                        )
                    }
                    if (nextIndex != null) {
                        Log.d(TAG, "auto skip after routing change track=${item.track.id} reason=$reason next=$nextIndex")
                        playIndex(nextIndex, 1)
                        return@launch
                    }
                } else if (usingOfficialRoute && item.track.isVip) {
                    notifyPlayback("VIP 歌曲官方线路无法播放")
                }
                abandonPlayback(engine(appContext), reason)
                return@launch
            }
            val latest = mutableState.value
            val current = latest.current ?: return@launch
            if (current.provider != item.provider || current.track.id != item.track.id) return@launch
            val updated = current.copy(url = resolved.url)
            val queue = latest.queue.toMutableList().also { it[latest.index] = updated }
            val vipNotice = usingOfficialRoute && item.track.isVip
            val officialVipTrial = vipNotice && resolved.isTrial
            // Official trial starts from 0 so it always gets the full 5s before skipping.
            val effectivePosition = if (officialVipTrial) 0L else position
            mutableState.value = latest.copy(
                queue = queue,
                actualQuality = resolved.quality,
                qualityCodec = resolved.codec,
                qualityBitrate = resolved.bitrate,
                positionMs = effectivePosition,
                playing = false,
            )
            val newEngine = engine(appContext)
            val prepared = newEngine.prepare(updated.toPlaybackMedia())
            if (prepared is com.musicfusion.playback.api.PlaybackResult.Failure) {
                if (wasPlaying) {
                    val nextIndex = nextIndexForAutoSkip(mutableState.value, snapshot.index, 0)
                    if (vipNotice) {
                        notifyPlayback(
                            if (nextIndex != null) "VIP 歌曲官方线路无法播放，已自动跳过"
                            else "VIP 歌曲官方线路无法播放",
                        )
                    }
                    if (nextIndex != null) {
                        Log.d(TAG, "auto skip after routing prepare failure track=${item.track.id} next=$nextIndex")
                        playIndex(nextIndex, 1)
                        return@launch
                    }
                } else if (vipNotice) {
                    notifyPlayback("VIP 歌曲官方线路无法播放")
                }
                abandonPlayback(newEngine, "播放源无法加载")
                return@launch
            }
            newEngine.seekTo(effectivePosition)
            if (wasPlaying) newEngine.play()
            publish(positionMs = effectivePosition, isPlaying = wasPlaying)
            if (officialVipTrial) {
                scheduleOfficialVipPreviewEnd(newEngine, requestId, updated, snapshot.index)
            }
            loadLyrics(appContext, updated)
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
            val lyrics = lookupLyrics(context.applicationContext, item)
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

    private suspend fun lookupLyrics(context: Context, item: MusicQueueItem): HyperSonaLyrics? {
        val backend = HyperSonaAuthBackend.get(context)
        val primary = try {
            backend.lyrics(item.provider, item.track)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            com.aritxonly.bdfun.data.LogCollector.record(
                "MUSIC_LYRICS",
                "lookup_exception provider=${item.provider} type=${error.javaClass.simpleName}",
            )
            null
        }
        if (primary != null && (primary.text.isNotBlank() || !primary.translation.isNullOrBlank())) return primary
        val candidates = try {
            MusicSourceFallback.candidates(context, item.provider, item.track)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "toggle lyrics search failed provider=${item.provider} track=${item.track.id}: ${error.message}")
            emptyList()
        }
        for (candidate in candidates) {
            val candidateProvider = candidate.provider ?: continue
            val lyrics = try {
                backend.lyrics(candidateProvider, candidate.track)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            if (lyrics != null && (lyrics.text.isNotBlank() || !lyrics.translation.isNullOrBlank())) {
                Log.d(
                    TAG,
                    "toggle lyrics success ${item.provider.name}:${item.track.id} -> " +
                        "${candidateProvider.name}:${candidate.track.id} chars=${lyrics.text.length}",
                )
                return lyrics
            }
        }
        return primary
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
