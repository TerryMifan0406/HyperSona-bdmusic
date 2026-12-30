package com.aritxonly.bdfun.account

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** 本地聚合歌单中的一首歌曲：保留来源平台与完整播放标识，跨设备导入后可继续点播。 */
data class AggregatePlaylistTrack(
    val provider: HyperSonaProvider,
    val track: HyperSonaTrack,
    val addedAtMs: Long = 0L,
) {
    val key: String get() = "${provider.name}:${track.id}"
}

/** 本地聚合歌单，可混合网易云、酷狗、QQ 音乐的歌曲，不写回平台账号。 */
data class AggregatePlaylist(
    val id: String,
    val name: String,
    val tracks: List<AggregatePlaylistTrack> = emptyList(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

data class AggregateAddResult(
    val playlist: AggregatePlaylist,
    val added: Int,
    val skipped: Int,
)

sealed interface AggregateImportResult {
    data class Success(
        val playlist: AggregatePlaylist,
        val importedTracks: Int,
        val skippedTracks: Int,
    ) : AggregateImportResult

    data class Failure(val message: String) : AggregateImportResult
}

/** 聚合歌单的本地持久化与 JSON 导入导出；格式版本化，便于后续扩展到在线同步。 */
class AggregatePlaylistStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val settings = AggregatePlaylistSettings(appContext)

    @Synchronized
    fun playlists(): List<AggregatePlaylist> = parsePlaylists(prefs.getString(KEY_PLAYLISTS, "[]").orEmpty())

    @Synchronized
    fun playlist(playlistId: String): AggregatePlaylist? = playlists().firstOrNull { it.id == playlistId }

    @Synchronized
    fun createPlaylist(rawName: String): AggregatePlaylist? {
        val name = rawName.trim().take(MAX_NAME_LENGTH)
        if (name.isBlank()) return null
        val now = System.currentTimeMillis()
        val playlist = AggregatePlaylist(
            id = "aggregate:${UUID.randomUUID()}",
            name = name,
            createdAtMs = now,
            updatedAtMs = now,
        )
        savePlaylists(playlists() + playlist)
        return playlist
    }

    @Synchronized
    fun addTracks(
        playlistId: String,
        provider: HyperSonaProvider,
        tracks: List<HyperSonaTrack>,
    ): AggregateAddResult? {
        val current = playlists()
        val target = current.firstOrNull { it.id == playlistId } ?: return null
        val now = System.currentTimeMillis()
        val merge = mergeAggregateTracks(
            existing = target.tracks,
            provider = provider,
            incoming = tracks,
            deduplicate = settings.dedupEnabled,
            priority = settings.platformPriority(),
            nowMs = now,
        )
        val updated = target.copy(tracks = merge.tracks, updatedAtMs = now)
        savePlaylists(current.map { if (it.id == playlistId) updated else it })
        return AggregateAddResult(updated, merge.added, merge.skipped)
    }

    /** Re-apply title+artist deduplication to every aggregate playlist. Returns removed track count. */
    @Synchronized
    fun deduplicateAll(): Int {
        val priority = settings.platformPriority()
        val current = playlists()
        var removed = 0
        val now = System.currentTimeMillis()
        val next = current.map { playlist ->
            val deduped = dedupeAggregateTracks(playlist.tracks, priority)
            if (deduped.size == playlist.tracks.size) {
                playlist
            } else {
                removed += playlist.tracks.size - deduped.size
                playlist.copy(tracks = deduped, updatedAtMs = now)
            }
        }
        if (removed > 0) savePlaylists(next)
        return removed
    }

    @Synchronized
    fun removeTracks(playlistId: String, keys: Collection<String>): AggregatePlaylist? {
        val current = playlists()
        val target = current.firstOrNull { it.id == playlistId } ?: return null
        val removed = keys.toSet()
        val updated = target.copy(
            tracks = target.tracks.filterNot { it.key in removed },
            updatedAtMs = System.currentTimeMillis(),
        )
        savePlaylists(current.map { if (it.id == playlistId) updated else it })
        return updated
    }

    /** 删除本地聚合歌单本身，不影响任何平台账号中的在线歌单。 */
    @Synchronized
    fun deletePlaylist(playlistId: String): Boolean {
        val current = playlists()
        val remaining = current.filterNot { it.id == playlistId }
        if (remaining.size == current.size) return false
        savePlaylists(remaining)
        return true
    }

    @Synchronized
    fun exportJson(playlistId: String): String? {
        val playlist = playlists().firstOrNull { it.id == playlistId } ?: return null
        val root = JSONObject()
            .put("schema", SCHEMA)
            .put("version", FORMAT_VERSION)
            .put("exportedAt", System.currentTimeMillis())
            .put("playlist", JSONObject().apply {
                put("name", playlist.name)
                put("createdAtMs", playlist.createdAtMs)
                put("updatedAtMs", playlist.updatedAtMs)
                put("tracks", JSONArray().apply {
                    playlist.tracks.forEach { entry -> put(entry.encode()) }
                })
            })
        return root.toString(2)
    }

    @Synchronized
    fun importJson(raw: String): AggregateImportResult {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return AggregateImportResult.Failure("JSON 文件为空")
        val root = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return AggregateImportResult.Failure("JSON 格式无效，无法解析")
        if (root.optString("schema") != SCHEMA) {
            return AggregateImportResult.Failure("不是 HyperSona 聚合歌单 JSON 文件")
        }
        val version = root.optInt("version", 1)
        if (version !in 1..FORMAT_VERSION) {
            return AggregateImportResult.Failure("歌单文件版本不受支持（v$version）")
        }
        val obj = root.optJSONObject("playlist")
            ?: return AggregateImportResult.Failure("歌单文件缺少 playlist 数据")
        val rawName = obj.optString("name").trim().take(MAX_NAME_LENGTH).ifBlank { "导入的聚合歌单" }
        val array = obj.optJSONArray("tracks") ?: JSONArray()
        val tracks = mutableListOf<AggregatePlaylistTrack>()
        val seen = mutableSetOf<String>()
        var skipped = 0
        for (index in 0 until array.length()) {
            val row = array.optJSONObject(index)
            val decoded = row?.let(::decodeTrack)
            if (decoded == null) {
                skipped++
                continue
            }
            if (!seen.add(decoded.key)) {
                skipped++
                continue
            }
            tracks += decoded
        }
        val importedTracks = if (settings.dedupEnabled) {
            val deduped = dedupeAggregateTracks(tracks, settings.platformPriority())
            skipped += tracks.size - deduped.size
            deduped
        } else {
            tracks
        }
        val current = playlists()
        val now = System.currentTimeMillis()
        val playlist = AggregatePlaylist(
            id = "aggregate:${UUID.randomUUID()}",
            name = uniqueName(rawName, current),
            tracks = importedTracks,
            createdAtMs = now,
            updatedAtMs = now,
        )
        savePlaylists(current + playlist)
        return AggregateImportResult.Success(playlist, importedTracks.size, skipped)
    }

    private fun uniqueName(base: String, existing: List<AggregatePlaylist>): String {
        val names = existing.mapTo(mutableSetOf()) { it.name }
        if (base !in names) return base
        var index = 1
        while (true) {
            val suffix = if (index == 1) "（导入）" else "（导入 $index）"
            val candidate = base.take((MAX_NAME_LENGTH - suffix.length).coerceAtLeast(1)) + suffix
            if (candidate !in names) return candidate
            index++
        }
    }

    private fun savePlaylists(playlists: List<AggregatePlaylist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            array.put(JSONObject().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("createdAtMs", playlist.createdAtMs)
                put("updatedAtMs", playlist.updatedAtMs)
                put("tracks", JSONArray().apply {
                    playlist.tracks.forEach { entry -> put(entry.encode()) }
                })
            })
        }
        prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    private fun parsePlaylists(raw: String): List<AggregatePlaylist> = runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val id = row.optString("id").takeIf(String::isNotBlank) ?: continue
                val trackArray = row.optJSONArray("tracks") ?: JSONArray()
                val tracks = mutableListOf<AggregatePlaylistTrack>()
                val seen = mutableSetOf<String>()
                for (trackIndex in 0 until trackArray.length()) {
                    val decoded = trackArray.optJSONObject(trackIndex)?.let(::decodeTrack) ?: continue
                    if (seen.add(decoded.key)) tracks += decoded
                }
                add(
                    AggregatePlaylist(
                        id = id,
                        name = row.optString("name").trim().take(MAX_NAME_LENGTH).ifBlank { "未命名聚合歌单" },
                        tracks = tracks,
                        createdAtMs = row.optLong("createdAtMs"),
                        updatedAtMs = row.optLong("updatedAtMs"),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun AggregatePlaylistTrack.encode(): JSONObject = JSONObject().apply {
        put("provider", provider.name)
        put("id", track.id)
        put("title", track.title)
        put("artist", track.artist)
        put("album", track.album)
        put("durationMs", track.durationMs ?: 0L)
        put("coverUrl", track.coverUrl.orEmpty())
        put("playbackId", track.playbackId.orEmpty())
        put("kugouAlbumId", track.kugouAlbumId.orEmpty())
        put("kugouAlbumAudioId", track.kugouAlbumAudioId.orEmpty())
        put("qqMediaMid", track.qqMediaMid.orEmpty())
        put("qqSongType", track.qqSongType)
        put("qqCatalogType", track.qqCatalogType)
        put("artistId", track.artistId.orEmpty())
        put("isVip", track.isVip)
        put("addedAtMs", addedAtMs)
    }

    private fun decodeTrack(row: JSONObject): AggregatePlaylistTrack? {
        val provider = runCatching {
            HyperSonaProvider.valueOf(row.optString("provider").trim().uppercase())
        }.getOrNull() ?: return null
        val id = row.optString("id").trim().takeIf(String::isNotBlank) ?: return null
        val title = row.optString("title").trim().takeIf(String::isNotBlank) ?: return null
        val track = HyperSonaTrack(
            id = id,
            title = title.take(256),
            artist = row.optString("artist").trim().take(256).ifBlank { "未知歌手" },
            album = row.optString("album").trim().take(256),
            durationMs = row.optLong("durationMs").takeIf { it > 0L },
            coverUrl = row.optString("coverUrl").trim().takeIf(String::isNotBlank),
            playbackId = row.optString("playbackId").trim().takeIf(String::isNotBlank),
            kugouAlbumId = row.optString("kugouAlbumId").trim().takeIf(String::isNotBlank),
            kugouAlbumAudioId = row.optString("kugouAlbumAudioId").trim().takeIf(String::isNotBlank),
            qqMediaMid = row.optString("qqMediaMid").trim().takeIf(String::isNotBlank),
            qqSongType = row.optInt("qqSongType", 0),
            qqCatalogType = row.optInt("qqCatalogType", 0),
            artistId = row.optString("artistId").trim().takeIf(String::isNotBlank),
            isVip = row.optBoolean("isVip", false),
        )
        return AggregatePlaylistTrack(
            provider = provider,
            track = track,
            addedAtMs = row.optLong("addedAtMs", 0L),
        )
    }

    private companion object {
        const val PREFS_NAME = "local_aggregate_playlists"
        const val KEY_PLAYLISTS = "playlists"
        const val SCHEMA = "hypersona.aggregate-playlist"
        const val FORMAT_VERSION = 1
        const val MAX_NAME_LENGTH = 40
    }
}
