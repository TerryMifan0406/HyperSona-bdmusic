package com.aritxonly.bdfun.account

import android.content.Context
import android.text.Html
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Port of lx-music-mobile's cross-platform source toggle (`getOtherSource` + `findMusic`).
 * Searches the other supported platforms for the same song, without applying the user's
 * VIP filter, and caches the ranked candidates per track.
 */
internal object MusicSourceFallback {
    private const val TAG = "MusicSourceFallback"
    private const val MAX_CACHE = 10
    private const val OTHER_SOURCE_SEARCH_TIMEOUT_MS = 12_000L
    private const val DEFAULT_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .build()
    private val KW_MINFO = Regex("""level:(\w+),bitrate:(\d+),format:(\w+),size:([\w.]+)""")
    private val cache = object : LinkedHashMap<String, List<MusicSourceCandidate>>(16, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, List<MusicSourceCandidate>>?,
        ): Boolean = size > MAX_CACHE
    }

    fun key(provider: HyperSonaProvider, track: HyperSonaTrack): String =
        "${provider.name}:${track.id}:${track.title}:${track.artist}"

    suspend fun candidates(
        context: Context,
        provider: HyperSonaProvider,
        track: HyperSonaTrack,
    ): List<MusicSourceCandidate> {
        val cacheKey = key(provider, track)
        synchronized(cache) { cache[cacheKey]?.let { return it } }
        val keyword = "${track.title} ${track.artist}".trim()
        if (keyword.isBlank()) return emptyList()
        val backend = HyperSonaAuthBackend.get(context.applicationContext)
        val providers = HyperSonaProvider.entries.filter { it != provider }
        val results = withTimeoutOrNull(OTHER_SOURCE_SEARCH_TIMEOUT_MS) {
            coroutineScope {
                val tasks = providers.associateWith { candidateProvider ->
                    async {
                        runCatching { backend.search(candidateProvider, keyword, applyVipFilter = false) }
                            .onFailure { Log.w(TAG, "search failed provider=$candidateProvider: ${it.message}") }
                            .getOrDefault(emptyList())
                    }
                }
                // LX Music searches 酷我/咪咕 as well; songs like 玉置浩二《夜色》 only exist there.
                val kwTask = async {
                    runCatching { searchKuwo(keyword) }
                        .onFailure { Log.w(TAG, "search failed source=kw: ${it.message}") }
                        .getOrDefault(emptyList())
                }
                val mgTask = async {
                    runCatching { searchMigu(keyword) }
                        .onFailure { Log.w(TAG, "search failed source=mg: ${it.message}") }
                        .getOrDefault(emptyList())
                }
                val rankedPlatforms = tasks.mapValues { (_, task) -> task.await() }
                val external = linkedMapOf<String, List<LxFallbackTrack>>()
                kwTask.await().takeIf { it.isNotEmpty() }?.let { external["kw"] = it }
                mgTask.await().takeIf { it.isNotEmpty() }?.let { external["mg"] = it }
                rankedPlatforms to external
            }
        } ?: run {
            Log.w(TAG, "other source search timed out provider=$provider track=${track.id}")
            null
        }
        val ranked = if (results == null) {
            emptyList()
        } else {
            MusicSourceMatchPolicy.rank(
                sourceProvider = provider,
                title = track.title,
                artist = track.artist,
                album = track.album,
                durationMs = track.durationMs,
                results = results.first,
                externalResults = results.second,
            )
        }
        if (ranked.isNotEmpty()) {
            synchronized(cache) { cache[cacheKey] = ranked }
        }
        Log.d(
            TAG,
            "candidates provider=$provider track=${track.id} found=${ranked.size} " +
                "-> ${ranked.map { c -> c.provider?.let { "${it.name}:${c.track.id}" } ?: "${c.lxSource}:${c.track.id}" }}",
        )
        return ranked
    }

    private suspend fun searchKuwo(keyword: String): List<LxFallbackTrack> = withContext(Dispatchers.IO) {
        val url = "https://search.kuwo.cn/r.s".toHttpUrl().newBuilder()
            .addQueryParameter("client", "kt")
            .addQueryParameter("all", keyword)
            .addQueryParameter("pn", "0")
            .addQueryParameter("rn", "30")
            .addQueryParameter("uid", "794762570")
            .addQueryParameter("ver", "kwplayer_ar_9.2.2.1")
            .addQueryParameter("vipver", "1")
            .addQueryParameter("show_copyright_off", "1")
            .addQueryParameter("newver", "1")
            .addQueryParameter("ft", "music")
            .addQueryParameter("cluster", "0")
            .addQueryParameter("strategy", "2012")
            .addQueryParameter("encoding", "utf8")
            .addQueryParameter("rformat", "json")
            .addQueryParameter("vermerge", "1")
            .addQueryParameter("mobi", "1")
            .addQueryParameter("issubtitle", "1")
            .build()
        val body = fetchText(url.toString(), referer = "http://www.kuwo.cn/") ?: return@withContext emptyList()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext emptyList()
        val rows = root.optJSONArray("abslist") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until rows.length()) {
                val item = rows.optJSONObject(i) ?: continue
                val songmid = item.optString("MUSICRID").removePrefix("MUSIC_").trim()
                    .ifBlank { item.optString("DC_TARGETID").trim() }
                if (songmid.isBlank()) continue
                val title = decodeHtml(item.optString("SONGNAME").ifBlank { item.optString("NAME") }).trim()
                if (title.isBlank()) continue
                val artist = decodeHtml(item.optString("ARTIST")).replace("&", "、").trim()
                val album = decodeHtml(item.optString("ALBUM")).trim()
                val albumId = item.optString("ALBUMID").trim()
                val seconds = item.optString("DURATION").toLongOrNull() ?: 0L
                val types = JSONArray()
                val typeMap = JSONObject()
                val parsedTypes = mutableListOf<Pair<String, String>>()
                for (segment in item.optString("N_MINFO").split(';')) {
                    val match = KW_MINFO.matchEntire(segment.trim()) ?: continue
                    val key = when (match.groupValues[2]) {
                        "4000" -> "flac24bit"
                        "2000" -> "flac"
                        "320" -> "320k"
                        "128" -> "128k"
                        else -> continue
                    }
                    val size = match.groupValues[4]
                    parsedTypes += key to size
                    typeMap.put(key, JSONObject().put("size", size.uppercase(Locale.ROOT)))
                }
                for ((key, size) in parsedTypes.asReversed()) {
                    types.put(JSONObject().apply {
                        put("type", key)
                        put("size", size)
                    })
                }
                val musicInfo = JSONObject().apply {
                    put("name", title)
                    put("singer", artist)
                    put("source", "kw")
                    put("songmid", songmid)
                    put("albumId", albumId)
                    put("interval", formatPlayTime(seconds))
                    put("albumName", album)
                    put("lrc", JSONObject.NULL)
                    put("img", JSONObject.NULL)
                    put("otherSource", JSONObject.NULL)
                    put("types", types)
                    put("_types", typeMap)
                    put("typeUrl", JSONObject())
                }
                add(
                    LxFallbackTrack(
                        source = "kw",
                        track = HyperSonaTrack(
                            id = songmid,
                            title = title,
                            artist = artist,
                            album = album,
                            durationMs = seconds.takeIf { it > 0 }?.times(1000),
                            isVip = false,
                        ),
                        musicInfo = musicInfo,
                    ),
                )
            }
        }
    }

    private suspend fun searchMigu(keyword: String): List<LxFallbackTrack> = withContext(Dispatchers.IO) {
        val time = System.currentTimeMillis().toString()
        val deviceId = "963B7AA0D21511ED807EE5846EC87D20"
        val sign = md5("${keyword}6cdc72a439cef99a3418d2a78aa28c73yyapp2d16148780a1dcc7408e06336b98cfd50${deviceId}${time}")
        val url = "https://jadeite.migu.cn/music_search/v3/search/searchAll".toHttpUrl().newBuilder()
            .addQueryParameter("isCorrect", "0")
            .addQueryParameter("isCopyright", "1")
            .addQueryParameter(
                "searchSwitch",
                """{"song":1,"album":0,"singer":0,"tagSong":1,"mvSong":0,"bestShow":1,"songlist":0,"lyricSong":0}""",
            )
            .addQueryParameter("pageSize", "20")
            .addQueryParameter("text", keyword)
            .addQueryParameter("pageNo", "1")
            .addQueryParameter("sort", "0")
            .addQueryParameter("sid", "USS")
            .build()
        val body = fetchText(
            url.toString(),
            referer = "https://music.migu.cn/",
            headers = mapOf(
                "uiVersion" to "A_music_3.6.1",
                "deviceId" to deviceId,
                "timestamp" to time,
                "sign" to sign,
                "channel" to "0146921",
                "User-Agent" to "Mozilla/5.0 (Linux; U; Android 11.0.0; zh-cn; MI 11 Build/OPR1.170623.032) AppleWebKit/534.30 (KHTML, like Gecko) Version/4.0 Mobile Safari/534.30",
            ),
        ) ?: return@withContext emptyList()
        val root = runCatching { JSONObject(body) }.getOrNull() ?: return@withContext emptyList()
        if (root.optString("code") != "000000") return@withContext emptyList()
        val resultList = root.optJSONObject("songResultData")?.optJSONArray("resultList")
            ?: return@withContext emptyList()
        val ids = mutableSetOf<String>()
        buildList {
            for (i in 0 until resultList.length()) {
                val group = resultList.optJSONArray(i) ?: continue
                for (j in 0 until group.length()) {
                    val item = group.optJSONObject(j) ?: continue
                    val songId = item.optString("songId").trim()
                    val copyrightId = item.optString("copyrightId").trim()
                    if (songId.isBlank() || copyrightId.isBlank() || !ids.add(copyrightId)) continue
                    val title = decodeHtml(item.optString("name")).trim()
                    if (title.isBlank()) continue
                    val singers = item.optJSONArray("singerList")
                    val artist = buildList {
                        if (singers != null) for (k in 0 until singers.length()) {
                            singers.optJSONObject(k)?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
                        }
                    }.joinToString("、")
                    val album = decodeHtml(item.optString("album")).trim()
                    val albumId = item.optString("albumId").trim()
                    val seconds = item.optString("duration").toLongOrNull() ?: 0L
                    var img = item.optString("img3").ifBlank { item.optString("img2") }
                        .ifBlank { item.optString("img1") }
                    if (img.isNotBlank() && !img.startsWith("http://") && !img.startsWith("https://")) {
                        img = "http://d.musicapp.migu.cn$img"
                    }
                    val types = JSONArray()
                    val typeMap = JSONObject()
                    val formats = item.optJSONArray("audioFormats")
                    if (formats != null) for (k in 0 until formats.length()) {
                        val format = formats.optJSONObject(k) ?: continue
                        val key = when (format.optString("formatType")) {
                            "PQ" -> "128k"
                            "HQ" -> "320k"
                            "SQ" -> "flac"
                            "ZQ24" -> "flac24bit"
                            else -> continue
                        }
                        val size = format.optString("asize").ifBlank { format.optString("isize") }
                        val sizeText = formatSize(size.toLongOrNull() ?: 0L)
                        types.put(JSONObject().apply {
                            put("type", key)
                            put("size", sizeText)
                        })
                        typeMap.put(key, JSONObject().put("size", sizeText))
                    }
                    val musicInfo = JSONObject().apply {
                        put("name", title)
                        put("singer", artist)
                        put("albumName", album)
                        put("albumId", albumId)
                        put("songmid", songId)
                        put("copyrightId", copyrightId)
                        put("source", "mg")
                        put("interval", formatPlayTime(seconds))
                        put("img", img.takeIf { it.isNotBlank() } ?: JSONObject.NULL)
                        put("lrc", JSONObject.NULL)
                        put("lrcUrl", item.optString("lrcUrl"))
                        put("mrcUrl", item.optString("mrcurl"))
                        put("trcUrl", item.optString("trcUrl"))
                        put("otherSource", JSONObject.NULL)
                        put("types", types)
                        put("_types", typeMap)
                        put("typeUrl", JSONObject())
                    }
                    add(
                        LxFallbackTrack(
                            source = "mg",
                            track = HyperSonaTrack(
                                id = songId,
                                title = title,
                                artist = artist,
                                album = album,
                                durationMs = seconds.takeIf { it > 0 }?.times(1000),
                                coverUrl = img.takeIf { it.isNotBlank() },
                                isVip = false,
                            ),
                            musicInfo = musicInfo,
                        ),
                    )
                }
            }
        }
    }

    private fun fetchText(url: String, referer: String, headers: Map<String, String> = emptyMap()): String? {
        val builder = Request.Builder().url(url).header("User-Agent", DEFAULT_UA)
        if (referer.isNotBlank()) builder.header("Referer", referer)
        headers.forEach { (name, value) -> builder.header(name, value) }
        return httpClient.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) return null
            response.body?.string()
        }
    }

    private fun decodeHtml(value: String): String = runCatching {
        Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString()
    }.getOrDefault(value)

    private fun formatPlayTime(totalSeconds: Long): String {
        val seconds = totalSeconds.coerceAtLeast(0L)
        return "%02d:%02d".format(Locale.ROOT, seconds / 60, seconds % 60)
    }

    private fun formatSize(bytes: Long): String {
        if (bytes <= 0L) return ""
        return when {
            bytes >= 1024L * 1024L -> String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0))
            bytes >= 1024L -> String.format(Locale.ROOT, "%.2f KB", bytes / 1024.0)
            else -> "$bytes B"
        }
    }

    private fun md5(value: String): String =
        MessageDigest.getInstance("MD5").digest(value.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
