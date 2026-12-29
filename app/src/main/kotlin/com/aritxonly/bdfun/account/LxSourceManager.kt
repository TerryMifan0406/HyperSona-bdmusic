package com.aritxonly.bdfun.account

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Owns imported LX custom sources: persistent history, active source selection, lazy QuickJS
 * initialization and playback URL resolution. Platform playback remains the fallback.
 */
object LxSourceManager {
    private const val PREFS = "lx_music_source"
    private const val MAX_SCRIPT_BYTES = 4 * 1024 * 1024
    private const val INIT_TIMEOUT_MS = 45_000L
    private val initMutex = Mutex()
    private val auxMutex = Mutex()
    private val auxGeneration = AtomicLong(0)
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .callTimeout(45, TimeUnit.SECONDS)
        .build()
    @Volatile private var appContext: Context? = null
    @Volatile private var engine: LxSourceEngine? = null
    @Volatile private var auxiliarySource: AuxiliarySource? = null
    @Volatile private var activeScript: String? = null
    @Volatile private var currentMeta: LxSourceMeta? = null
    @Volatile private var records: List<LxSourceRecord> = emptyList()
    @Volatile private var activeId: String = ""
    private val mutableState = MutableStateFlow(LxSourceState())
    val state: StateFlow<LxSourceState> = mutableState.asStateFlow()
    private val mutableEnabled = MutableStateFlow(false)
    val enabled: StateFlow<Boolean> = mutableEnabled.asStateFlow()

    private data class AuxiliarySource(
        val recordId: String,
        val engine: LxSourceEngine,
        val capabilities: Map<String, LxSourceCapability>,
    )

    fun ensureLoaded(context: Context) {
        val app = context.applicationContext
        if (appContext == null) appContext = app
        if (mutableState.value.loaded) return
        synchronized(this) {
            if (mutableState.value.loaded) return
            val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            // 首次安装默认关闭自定义音源接入，已有用户手动开启的值保持不变。
            mutableEnabled.value = prefs.getBoolean(KEY_ENABLED, false)
            var stored = decodeRecords(prefs.getString(KEY_HISTORY, null))
            if (stored.isEmpty()) stored = migrateLegacy(prefs)
            records = stored
            val storedActive = prefs.getString(KEY_ACTIVE, null)
            activeId = when {
                storedActive == null -> stored.firstOrNull()?.id.orEmpty()
                // 删除当前音源后明确写入空 active_id：即使历史里还有其它音源，也不自动激活。
                storedActive.isEmpty() -> ""
                stored.any { it.id == storedActive } -> storedActive
                else -> stored.firstOrNull()?.id.orEmpty()
            }
            applyActiveScript()
            val active = activeRecord()
            mutableState.value = LxSourceState(
                loaded = true,
                hasScript = active != null,
                name = active?.meta?.name.orEmpty(),
                activeId = activeId,
                history = summarize(records),
            )
        }
    }

    suspend fun importScript(context: Context, rawScript: String, origin: String = ""): LxImportResult {
        ensureLoaded(context)
        // 带完整性校验的音源会对 lx.currentScriptInfo.rawScript 做哈希，必须与导入文件逐字节一致（含 BOM 与末尾换行），
        // 导入时不能 trim 或做任何归一化，否则服务端会返回“脚本完整性验证失败”。
        val script = rawScript
        if (script.isBlank()) return LxImportResult.Failure("音源脚本为空")
        if (script.toByteArray(Charsets.UTF_8).size > MAX_SCRIPT_BYTES) {
            return LxImportResult.Failure("音源脚本超过 4MB 限制")
        }
        val meta = LxSourcePolicy.parseMeta(script)
        val record = LxSourceRecord(
            id = idFor(script), meta = meta, script = script,
            origin = origin, importedAt = System.currentTimeMillis(),
        )
        // 旧版本导入时会裁掉末尾空白/BOM，导致完整性校验失败；重新导入原文件时顺手清掉那条损坏的旧记录。
        val legacyVariants = setOf(script.trim(), script.removePrefix("\uFEFF").trim())
        val updated = listOf(record) + records.filterNot { it.id == record.id || it.script in legacyVariants }
        synchronized(this) {
            records = updated
            activeId = record.id
            activeScript = script
            currentMeta = meta
            writeHistory(requireContext(), records, activeId)
            mutableState.value = LxSourceState(
                loaded = true, hasScript = true, name = meta.name, initializing = true,
                activeId = activeId, history = summarize(records),
            )
        }
        return initialize(context, force = true)
    }

    suspend fun importOnline(context: Context, rawUrl: String): LxImportResult {
        ensureLoaded(context)
        val url = rawUrl.trim()
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            return LxImportResult.Failure("请输入 http/https 链接")
        }
        val script = try {
            fetchScript(url)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return LxImportResult.Failure("在线导入失败：${error.message ?: "无法连接"}")
        }
        return importScript(context, script, url)
    }

    suspend fun activateSource(context: Context, id: String): LxImportResult {
        ensureLoaded(context)
        val record = records.firstOrNull { it.id == id }
            ?: return LxImportResult.Failure("音源不存在或已删除")
        synchronized(this) {
            activeId = record.id
            activeScript = record.script
            currentMeta = record.meta
            writeHistory(requireContext(), records, activeId)
            destroyEngine()
            mutableState.value = mutableState.value.copy(
                hasScript = true, name = record.meta.name, initializing = true,
                initialized = false, error = null, sources = emptySet(), capabilities = emptyMap(),
                activeId = activeId, history = summarize(records),
            )
        }
        return initialize(context, force = true)
    }

    fun deleteSource(context: Context, id: String): Boolean {
        ensureLoaded(context)
        synchronized(this) {
            val target = records.firstOrNull { it.id == id } ?: return false
            records = records.filterNot { it.id == target.id }
            val wasActive = activeId == id
            if (wasActive) {
                destroyEngine()
                // 删除当前音源后不自动激活其它历史音源，避免用户误以为“已删除音源”却仍在走音源。
                activeId = ""
                activeScript = null
                currentMeta = null
            } else {
                destroyAuxiliary(target.id)
            }
            writeHistory(requireContext(), records, activeId)
            if (wasActive) {
                val next = activeRecord()
                mutableState.value = LxSourceState(
                    loaded = true,
                    hasScript = next != null,
                    name = next?.meta?.name.orEmpty(),
                    activeId = activeId,
                    history = summarize(records),
                )
            } else {
                mutableState.value = mutableState.value.copy(
                    activeId = activeId, history = summarize(records),
                )
            }
        }
        return true
    }

    fun setEnabled(context: Context, value: Boolean) {
        ensureLoaded(context)
        if (mutableEnabled.value == value) return
        requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, value).apply()
        mutableEnabled.value = value
    }

    fun clear(context: Context) {
        ensureLoaded(context)
        synchronized(this) {
            destroyEngine()
            records = emptyList()
            activeId = ""
            activeScript = null
            currentMeta = null
            requireContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().apply()
            mutableState.value = LxSourceState(loaded = true)
        }
    }

    suspend fun ensureInitialized(context: Context): Boolean {
        ensureLoaded(context)
        if (mutableState.value.initialized && engine != null) return true
        if (activeScript.isNullOrBlank()) {
            Log.d(TAG, "ensureInitialized skipped: no active script")
            return false
        }
        // 之前的初始化失败可能是网络超时等临时原因，每次播放都应重新尝试，不能永久缓存错误。
        val result = initialize(context, force = false)
        if (result is LxImportResult.Failure) Log.w(TAG, "ensureInitialized failed: ${result.message}")
        return result is LxImportResult.Success
    }

    suspend fun retryInitialize(context: Context): LxImportResult {
        ensureLoaded(context)
        if (activeScript.isNullOrBlank()) return LxImportResult.Failure("尚未导入音源")
        return initialize(context, force = true)
    }

    fun isEnabled(context: Context): Boolean {
        ensureLoaded(context)
        return mutableEnabled.value
    }

    suspend fun resolvePlayback(
        context: Context,
        provider: HyperSonaProvider,
        track: HyperSonaTrack,
        quality: MusicQuality,
    ): LxSourceResolution {
        return try {
            ensureLoaded(context)
            val source = LxSourcePolicy.lxSourceKey(provider)
            if (!mutableEnabled.value) {
                Log.d(TAG, "resolve skipped: switch off provider=$provider")
                return LxSourceResolution()
            }
            val active = activeRecord()
            if (active == null) {
                Log.d(TAG, "resolve failed: no active source records=${records.size}")
                return LxSourceResolution(error = if (records.isEmpty()) "尚未导入自定义音源" else "尚未选择当前音源")
            }
            val candidates = resolveCandidates(active)
            val musicInfo = LxSourcePolicy.buildMusicInfo(source, track)
            var firstError: String? = null
            for ((index, record) in candidates.withIndex()) {
                val result = if (record.id == active.id) {
                    resolveWithActive(context, source, provider.name, track, quality, musicInfo)
                } else {
                    resolveWithFallback(context, record, source, provider.name, track, quality, musicInfo)
                }
                if (result.source != null) return result
                if (index == 0) firstError = result.error
                if (index < candidates.lastIndex) {
                    Log.d(TAG, "resolve fallback: ${record.meta.name.ifBlank { record.id }} failed=${result.error ?: "unknown"}")
                }
            }
            LxSourceResolution(error = firstError ?: "自定义音源解析失败")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "resolve exception provider=$provider: ${error.message}")
            LxSourceResolution(error = "自定义音源解析异常")
        }
    }

    /**
     * Resolve a track found on an extra LX platform (酷我/咪咕) that is not part of
     * HyperSonaProvider. Uses the same active/fallback script chain as normal playback.
     */
    suspend fun resolveExternalPlayback(
        context: Context,
        source: String,
        track: HyperSonaTrack,
        musicInfo: JSONObject,
        quality: MusicQuality,
    ): LxSourceResolution {
        return try {
            ensureLoaded(context)
            if (!mutableEnabled.value) {
                Log.d(TAG, "resolve skipped: switch off external source=$source")
                return LxSourceResolution()
            }
            val active = activeRecord()
            if (active == null) {
                Log.d(TAG, "resolve failed: no active source records=${records.size}")
                return LxSourceResolution(error = if (records.isEmpty()) "尚未导入自定义音源" else "尚未选择当前音源")
            }
            val candidates = resolveCandidates(active)
            var firstError: String? = null
            for ((index, record) in candidates.withIndex()) {
                val result = if (record.id == active.id) {
                    resolveWithActive(context, source, source, track, quality, musicInfo)
                } else {
                    resolveWithFallback(context, record, source, source, track, quality, musicInfo)
                }
                if (result.source != null) return result
                if (index == 0) firstError = result.error
                if (index < candidates.lastIndex) {
                    Log.d(TAG, "resolve fallback: ${record.meta.name.ifBlank { record.id }} failed=${result.error ?: "unknown"}")
                }
            }
            LxSourceResolution(error = firstError ?: "自定义音源解析失败")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w(TAG, "resolve exception external source=$source: ${error.message}")
            LxSourceResolution(error = "自定义音源解析异常")
        }
    }

    private fun resolveCandidates(active: LxSourceRecord): List<LxSourceRecord> {
        val result = mutableListOf(active)
        val cachedId = auxiliarySource?.recordId
        if (!cachedId.isNullOrBlank() && cachedId != active.id) {
            records.firstOrNull { it.id == cachedId }?.let { result += it }
        }
        for (record in records) {
            if (result.none { it.id == record.id }) result += record
        }
        return result
    }

    private suspend fun resolveWithActive(
        context: Context,
        source: String,
        providerLabel: String,
        track: HyperSonaTrack,
        quality: MusicQuality,
        musicInfo: JSONObject,
    ): LxSourceResolution {
        if (activeScript.isNullOrBlank()) {
            Log.d(TAG, "resolve failed: no active source")
            return LxSourceResolution(error = "尚未导入自定义音源")
        }
        if (!ensureInitialized(context)) {
            val reason = mutableState.value.error?.takeIf { it.isNotBlank() }
            Log.d(TAG, "resolve skipped: init unavailable provider=$providerLabel error=$reason")
            return LxSourceResolution(error = reason?.let { "自定义音源初始化失败：$it" } ?: "自定义音源初始化失败")
        }
        val active = engine ?: return LxSourceResolution(error = "自定义音源未就绪")
        return resolveWithEngine(active, mutableState.value.capabilities, source, providerLabel, track, quality, musicInfo, "active")
    }

    private suspend fun resolveWithFallback(
        context: Context,
        record: LxSourceRecord,
        source: String,
        providerLabel: String,
        track: HyperSonaTrack,
        quality: MusicQuality,
        musicInfo: JSONObject,
    ): LxSourceResolution {
        val auxiliary = try {
            ensureAuxiliary(context, record)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: "未知错误"
            return LxSourceResolution(error = "自定义音源初始化失败：$reason")
        }
        val label = "fallback:${record.meta.name.ifBlank { record.id }}"
        return resolveWithEngine(auxiliary.engine, auxiliary.capabilities, source, providerLabel, track, quality, musicInfo, label)
    }

    private suspend fun resolveWithEngine(
        jsEngine: LxSourceEngine,
        capabilities: Map<String, LxSourceCapability>,
        source: String,
        providerLabel: String,
        track: HyperSonaTrack,
        quality: MusicQuality,
        musicInfo: JSONObject,
        label: String,
    ): LxSourceResolution {
        val capability = capabilities[source]
        if (capability == null) {
            Log.d(TAG, "resolve skipped[$label]: source=$source not declared declared=${capabilities.keys}")
            return LxSourceResolution(error = "当前音源不支持该平台")
        }
        if ("musicUrl" !in capability.actions) {
            Log.d(TAG, "resolve skipped[$label]: source=$source has no musicUrl actions=${capability.actions}")
            return LxSourceResolution(error = "当前音源不支持获取播放地址")
        }
        val choice = LxSourcePolicy.chooseQuality(quality, capability.qualities)
        if (choice == null) {
            Log.d(TAG, "resolve skipped[$label]: unsupported quality=$quality available=${capability.qualities}")
            return LxSourceResolution(error = "当前音源不支持所选音质")
        }
        Log.d(TAG, "resolve request[$label] provider=$providerLabel source=$source quality=${choice.lxQuality} trackId=${track.id.take(24)}")
        val url = jsEngine.requestMusicUrl(source, choice.lxQuality, musicInfo)
        if (url == null) {
            Log.w(TAG, "resolve failed[$label]: script returned no url source=$source")
            return LxSourceResolution(error = "自定义音源解析失败")
        }
        if (url.length > 2048) {
            Log.w(TAG, "resolve failed[$label]: url too long source=$source")
            return LxSourceResolution(error = "自定义音源返回地址无效")
        }
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Log.w(TAG, "resolve failed[$label]: invalid url scheme source=$source")
            return LxSourceResolution(error = "自定义音源返回地址无效")
        }
        Log.d(TAG, "resolve success[$label] source=$source quality=${choice.lxQuality} host=${runCatching { java.net.URI(url).host }.getOrNull().orEmpty()}")
        return LxSourceResolution(source = ResolvedMusicSource(url, choice.quality, choice.codec, choice.bitrate))
    }

    private suspend fun ensureAuxiliary(context: Context, record: LxSourceRecord): AuxiliarySource = auxMutex.withLock {
        val existing = auxiliarySource
        if (existing != null && existing.recordId == record.id) return@withLock existing
        existing?.engine?.destroy()
        auxiliarySource = null
        val generation = auxGeneration.get()
        val next = LxSourceEngine(context.applicationContext, record.script, record.meta)
        next.start()
        try {
            val info = next.awaitInit(INIT_TIMEOUT_MS)
            if (auxGeneration.get() != generation) {
                next.destroy()
                throw IllegalStateException("音源已被替换")
            }
            val created = AuxiliarySource(record.id, next, info.sources)
            auxiliarySource = created
            Log.d(TAG, "aux initialize ok id=${record.id} name=${record.meta.name} sources=${info.sources.keys}")
            created
        } catch (error: Exception) {
            next.destroy()
            Log.w(TAG, "aux initialize failed id=${record.id} name=${record.meta.name} reason=${error.message}")
            throw error
        }
    }

    private suspend fun initialize(context: Context, force: Boolean): LxImportResult = initMutex.withLock {
        if (!force && engine != null && mutableState.value.initialized) {
            return LxImportResult.Success(mutableState.value.name, mutableState.value.sources)
        }
        val script = activeScript ?: return LxImportResult.Failure("尚未导入音源")
        val meta = currentMeta ?: LxSourcePolicy.parseMeta(script).also { currentMeta = it }
        destroyEngine()
        mutableState.value = mutableState.value.copy(
            initializing = true, initialized = false, error = null,
            sources = emptySet(), capabilities = emptyMap(),
        )
        val next = LxSourceEngine(context.applicationContext, script, meta)
        engine = next
        next.start()
        return try {
            val info = next.awaitInit(INIT_TIMEOUT_MS)
            if (engine !== next) {
                next.destroy()
                return LxImportResult.Failure("音源已被替换")
            }
            Log.d(TAG, "initialize ok name=${meta.name} sources=${info.sources.keys}")
            mutableState.value = mutableState.value.copy(
                hasScript = true, name = meta.name, initializing = false, initialized = true,
                error = null, sources = info.sources.keys, capabilities = info.sources,
            )
            LxImportResult.Success(meta.name, info.sources.keys)
        } catch (error: Exception) {
            val reason = error.message?.takeIf { it.isNotBlank() } ?: "未知错误"
            val current = engine === next
            if (current) engine = null
            next.destroy()
            if (!current) return LxImportResult.Failure("音源已被替换")
            Log.w(TAG, "initialize failed name=${meta.name} chars=${script.length} reason=$reason")
            mutableState.value = mutableState.value.copy(
                initializing = false, initialized = false, error = reason,
                sources = emptySet(), capabilities = emptyMap(),
            )
            LxImportResult.Failure("音源初始化失败：$reason")
        }
    }

    private suspend fun fetchScript(url: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .header("User-Agent", "Mozilla/5.0")
            .header("Accept", "application/javascript,text/plain,*/*")
            .build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("HTTP ${response.code}")
            val body = response.body ?: throw IOException("响应为空")
            if (body.contentLength() > MAX_SCRIPT_BYTES) throw IOException("音源脚本超过 4MB 限制")
            val source = body.source()
            if (source.request(MAX_SCRIPT_BYTES + 1L)) throw IOException("音源脚本超过 4MB 限制")
            source.readUtf8()
        }
    }

    private fun migrateLegacy(prefs: SharedPreferences): List<LxSourceRecord> {
        val script = prefs.getString(KEY_SCRIPT, null)?.takeIf { it.isNotBlank() } ?: return emptyList()
        val meta = parseSavedMeta(prefs, script)
        val record = LxSourceRecord(
            id = idFor(script), meta = meta, script = script,
            origin = prefs.getString(KEY_ORIGIN, null).orEmpty(),
            importedAt = System.currentTimeMillis(),
        )
        val list = listOf(record)
        prefs.edit()
            .putString(KEY_HISTORY, encodeRecords(list))
            .putString(KEY_ACTIVE, record.id)
            .remove(KEY_SCRIPT).remove(KEY_NAME).remove(KEY_DESCRIPTION)
            .remove(KEY_VERSION).remove(KEY_AUTHOR).remove(KEY_HOMEPAGE).remove(KEY_ORIGIN)
            .apply()
        return list
    }

    private fun parseSavedMeta(prefs: SharedPreferences, script: String): LxSourceMeta {
        val parsed = LxSourcePolicy.parseMeta(script)
        return parsed.copy(
            name = prefs.getString(KEY_NAME, null)?.takeIf { it.isNotBlank() } ?: parsed.name,
            description = prefs.getString(KEY_DESCRIPTION, null).orEmpty(),
            version = prefs.getString(KEY_VERSION, null).orEmpty(),
            author = prefs.getString(KEY_AUTHOR, null).orEmpty(),
            homepage = prefs.getString(KEY_HOMEPAGE, null).orEmpty(),
        )
    }

    private fun decodeRecords(raw: String?): List<LxSourceRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        val byId = linkedMapOf<String, LxSourceRecord>()
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val script = obj.optString("script").takeIf { it.isNotBlank() } ?: continue
                val meta = LxSourcePolicy.parseMeta(script).copy(
                    name = obj.optString("name").ifBlank { LxSourcePolicy.parseMeta(script).name },
                    description = obj.optString("description"),
                    version = obj.optString("version"),
                    author = obj.optString("author"),
                    homepage = obj.optString("homepage"),
                )
                val id = obj.optString("id").ifBlank { idFor(script) }
                byId.put(id, LxSourceRecord(
                    id = id, meta = meta, script = script,
                    origin = obj.optString("origin"),
                    importedAt = obj.optLong("importedAt", 0L),
                ))
            }
        }
        return byId.values.toList()
    }

    private fun encodeRecords(list: List<LxSourceRecord>): String {
        val array = JSONArray()
        for (record in list) {
            array.put(JSONObject().apply {
                put("id", record.id)
                put("name", record.meta.name)
                put("description", record.meta.description)
                put("version", record.meta.version)
                put("author", record.meta.author)
                put("homepage", record.meta.homepage)
                put("script", record.script)
                put("origin", record.origin)
                put("importedAt", record.importedAt)
            })
        }
        return array.toString()
    }

    private fun writeHistory(context: Context, list: List<LxSourceRecord>, active: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_HISTORY, encodeRecords(list))
            .putString(KEY_ACTIVE, active)
            .apply()
    }

    private fun activeRecord(): LxSourceRecord? = records.firstOrNull { it.id == activeId }

    private fun applyActiveScript() {
        val active = activeRecord()
        activeScript = active?.script
        currentMeta = active?.meta
    }

    private fun summarize(list: List<LxSourceRecord>): List<LxSourceSummary> = list.map { it.summary() }

    private fun idFor(script: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(script.toByteArray(Charsets.UTF_8))
        return "lx_" + digest.joinToString("") { "%02x".format(it) }.take(16)
    }

    private fun destroyEngine() {
        val old = engine
        engine = null
        old?.destroy()
        destroyAuxiliary()
    }

    private fun destroyAuxiliary(recordId: String? = null) {
        val old = auxiliarySource
        if (old == null) {
            auxGeneration.incrementAndGet()
            return
        }
        if (recordId != null && old.recordId != recordId) return
        auxGeneration.incrementAndGet()
        auxiliarySource = null
        old.engine.destroy()
    }

    private fun requireContext(): Context = checkNotNull(appContext) { "LxSourceManager 尚未初始化" }

    private const val TAG = "LxSource"
    private const val KEY_HISTORY = "history_v1"
    private const val KEY_ACTIVE = "active_id"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_SCRIPT = "script"
    private const val KEY_NAME = "name"
    private const val KEY_DESCRIPTION = "description"
    private const val KEY_VERSION = "version"
    private const val KEY_AUTHOR = "author"
    private const val KEY_HOMEPAGE = "homepage"
    private const val KEY_ORIGIN = "origin"
}
