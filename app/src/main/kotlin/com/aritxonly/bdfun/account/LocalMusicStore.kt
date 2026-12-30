package com.aritxonly.bdfun.account

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/** One playable audio file on the device or copied into app-private storage from the picker. */
data class LocalSong(
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val durationMs: Long = 0L,
    val filePath: String = "",
    val uri: String? = null,
    val coverPath: String? = null,
    val imported: Boolean = false,
)

/** A user-created playlist stored in the local music library. */
data class LocalPlaylist(
    val id: String,
    val name: String,
    val songIds: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    /** Song id -> time added to this playlist, used by the added-time sort mode. */
    val addedAtBySongId: Map<String, Long> = emptyMap(),
)

fun LocalSong.toHyperSonaTrack(): HyperSonaTrack = HyperSonaTrack(
    id = id,
    title = title.ifBlank { "未知歌曲" },
    artist = artist.ifBlank { "未知歌手" },
    album = album,
    durationMs = durationMs.takeIf { it > 0L },
    coverUrl = coverPath?.let(::File)?.takeIf { it.isFile }?.let { Uri.fromFile(it).toString() },
)

/**
 * Local library persistence: imported files live in app-private storage, device songs are
 * read from MediaStore only while READ_MEDIA_AUDIO is granted. Playlists keep song ids.
 */
class LocalMusicStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun importedSongs(): List<LocalSong> = parseSongs(prefs.getString(KEY_SONGS, "[]").orEmpty())

    @Synchronized
    fun playlists(): List<LocalPlaylist> = parsePlaylists(prefs.getString(KEY_PLAYLISTS, "[]").orEmpty())

    @Synchronized
    fun createPlaylist(rawName: String): LocalPlaylist? {
        val name = rawName.trim().take(40)
        if (name.isBlank()) return null
        val playlist = LocalPlaylist(
            id = "local:${UUID.randomUUID()}",
            name = name,
            createdAtMs = System.currentTimeMillis(),
        )
        savePlaylists(playlists() + playlist)
        return playlist
    }

    @Synchronized
    fun addSongsToPlaylist(playlistId: String, songIds: List<String>): LocalPlaylist? {
        val current = playlists()
        val target = current.firstOrNull { it.id == playlistId } ?: return null
        val existing = target.songIds.toSet()
        val addedAt = target.addedAtBySongId.toMutableMap()
        val now = System.currentTimeMillis()
        var offset = 0L
        songIds.forEach { songId ->
            if (songId !in existing && addedAt[songId] == null) {
                addedAt[songId] = now + offset
                offset++
            }
        }
        val merged = target.copy(
            songIds = (target.songIds + songIds).distinct(),
            addedAtBySongId = addedAt,
        )
        savePlaylists(current.map { if (it.id == playlistId) merged else it })
        return merged
    }

    @Synchronized
    fun removeSongFromPlaylist(playlistId: String, songId: String): LocalPlaylist? =
        removeSongsFromPlaylist(playlistId, listOf(songId))

    @Synchronized
    fun removeSongsFromPlaylist(playlistId: String, songIds: Collection<String>): LocalPlaylist? {
        if (songIds.isEmpty()) return playlists().firstOrNull { it.id == playlistId }
        val current = playlists()
        val target = current.firstOrNull { it.id == playlistId } ?: return null
        val removed = songIds.toSet()
        val updated = target.copy(
            songIds = target.songIds.filterNot { it in removed },
            addedAtBySongId = target.addedAtBySongId.filterKeys { it !in removed },
        )
        savePlaylists(current.map { if (it.id == playlistId) updated else it })
        return updated
    }

    /** 仅删除歌单本身，不删除本地音频文件。 */
    @Synchronized
    fun deletePlaylist(playlistId: String): Boolean {
        val current = playlists()
        val remaining = current.filterNot { it.id == playlistId }
        if (remaining.size == current.size) return false
        savePlaylists(remaining)
        return true
    }

    /** Merge imported and device songs, hiding device rows already backed by an imported copy. */
    fun loadAllSongs(): List<LocalSong> {
        val imported = importedSongs()
        val importedSourcePaths = imported.mapNotNull { song -> song.uri?.let(::sourceFilePath) }.toSet()
        val device = scanDeviceSongs().filterNot { song ->
            song.filePath.isNotBlank() && song.filePath in importedSourcePaths
        }
        return (imported + device).distinctBy { it.id }
    }

    private fun sourceFilePath(uri: String): String? {
        val decoded = runCatching { Uri.decode(uri) }.getOrDefault(uri)
        val raw = decoded.substringAfter("raw:", "")
        if (raw.startsWith("/")) return raw.substringBefore('?')
        val primary = Regex("primary:([^?#]+)").find(decoded)?.groupValues?.getOrNull(1)
        if (!primary.isNullOrBlank()) return "/storage/emulated/0/$primary"
        return Regex("/storage/[^?#]+").find(decoded)?.value
    }

    fun localSongsForPlaylist(playlist: LocalPlaylist): List<LocalSong> {
        val byId = loadAllSongs().associateBy { it.id }
        return playlist.songIds.mapNotNull(byId::get)
    }

    /** Query device audio; returns empty until the caller has obtained READ_MEDIA_AUDIO. */
    fun scanDeviceSongs(): List<LocalSong> {
        if (ContextCompat.checkSelfPermission(appContext, Manifest.permission.READ_MEDIA_AUDIO) !=
            PackageManager.PERMISSION_GRANTED
        ) return emptyList()
        val resolver = appContext.contentResolver
        val collection = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.DISPLAY_NAME,
        )
        val songs = mutableListOf<LocalSong>()
        runCatching {
            resolver.query(
                collection,
                projection,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0",
                null,
                "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
            )?.use { cursor ->
                val idIndex = cursor.getColumnIndex(MediaStore.Audio.Media._ID)
                val titleIndex = cursor.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistIndex = cursor.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val albumIndex = cursor.getColumnIndex(MediaStore.Audio.Media.ALBUM)
                val durationIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DURATION)
                val dataIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
                val nameIndex = cursor.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (idIndex < 0) break
                    val mediaId = cursor.getLong(idIndex)
                    val displayName = if (nameIndex >= 0) cursor.getString(nameIndex).orEmpty() else ""
                    val title = (if (titleIndex >= 0) cursor.getString(titleIndex).orEmpty() else "")
                        .ifBlank { displayName.substringBeforeLast('.').ifBlank { "未知歌曲" } }
                    val artist = (if (artistIndex >= 0) cursor.getString(artistIndex).orEmpty() else "")
                        .trim().takeUnless { it.isBlank() || it == "<unknown>" } ?: "未知歌手"
                    val album = (if (albumIndex >= 0) cursor.getString(albumIndex).orEmpty() else "")
                        .trim().takeUnless { it.isBlank() || it == "<unknown>" }.orEmpty()
                    val duration = if (durationIndex >= 0) cursor.getLong(durationIndex).coerceAtLeast(0L) else 0L
                    val filePath = if (dataIndex >= 0) cursor.getString(dataIndex).orEmpty() else ""
                    songs += LocalSong(
                        id = "media:$mediaId",
                        title = title,
                        artist = artist,
                        album = album,
                        durationMs = duration,
                        filePath = filePath,
                        uri = ContentUris.withAppendedId(collection, mediaId).toString(),
                        imported = false,
                    )
                }
            }
        }
        return songs
    }

    /** Copy selected system-picker documents into app storage and read their metadata. */
    fun importAudioUris(uris: List<Uri>): List<LocalSong> {
        if (uris.isEmpty()) return emptyList()
        val resolver = appContext.contentResolver
        val existingByUri = importedSongs().mapNotNull { song -> song.uri?.let { it to song } }.toMap()
        val dir = File(appContext.filesDir, "local_music/imported").apply { mkdirs() }
        val imported = mutableListOf<LocalSong>()
        for (uri in uris) {
            val uriText = uri.toString()
            existingByUri[uriText]?.let { existing ->
                imported += existing
                continue
            }
            runCatching { resolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            val displayName = queryDisplayName(uri) ?: uri.lastPathSegment?.substringAfterLast('/').orEmpty()
            val baseId = UUID.randomUUID().toString()
            val extension = displayName.substringAfterLast('.', "").lowercase()
                .takeIf { it in AUDIO_EXTENSIONS } ?: "audio"
            val target = File(dir, "$baseId.$extension")
            val copied = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } != null
            }.getOrDefault(false)
            if (!copied || target.length() <= 0L) {
                target.delete()
                continue
            }
            val metadata = readMetadata(target)
            val fallbackTitle = displayName.substringBeforeLast('.').trim().ifBlank { "未知歌曲" }
            imported += LocalSong(
                id = "imported:$baseId",
                title = metadata.title.ifBlank { fallbackTitle },
                artist = metadata.artist.ifBlank { "未知歌手" },
                album = metadata.album,
                durationMs = metadata.durationMs,
                filePath = target.absolutePath,
                uri = uriText,
                coverPath = metadata.coverPath,
                imported = true,
            )
        }
        if (imported.isNotEmpty()) upsertImportedSongs(imported)
        return imported
    }

    /** Resolve a file path accepted by the local-file playback engine, copying lazily if needed. */
    fun playablePath(song: LocalSong): String? {
        File(song.filePath).takeIf { song.filePath.isNotBlank() && it.isFile && it.canRead() }?.let {
            return it.absolutePath
        }
        val source = song.uri?.takeIf(String::isNotBlank)?.let(Uri::parse) ?: return null
        val dir = File(appContext.filesDir, "local_music/playable").apply { mkdirs() }
        val extension = (song.filePath.substringAfterLast('.', "").ifBlank {
            source.lastPathSegment?.substringAfterLast('.', "").orEmpty()
        }).lowercase().takeIf { it in AUDIO_EXTENSIONS } ?: "audio"
        val target = File(dir, "${safeId(song.id)}.$extension")
        if (target.isFile && target.length() > 0L) return target.absolutePath
        val copied = runCatching {
            appContext.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            } != null
        }.getOrDefault(false)
        if (!copied || target.length() <= 0L) {
            target.delete()
            return null
        }
        return target.absolutePath
    }

    @Synchronized
    private fun upsertImportedSongs(songs: List<LocalSong>) {
        val merged = importedSongs().associateBy { it.id }.toMutableMap()
        songs.forEach { merged[it.id] = it }
        val array = JSONArray()
        merged.values.forEach { song ->
            array.put(JSONObject().apply {
                put("id", song.id)
                put("title", song.title)
                put("artist", song.artist)
                put("album", song.album)
                put("durationMs", song.durationMs)
                put("filePath", song.filePath)
                put("uri", song.uri.orEmpty())
                put("coverPath", song.coverPath.orEmpty())
                put("imported", song.imported)
            })
        }
        prefs.edit().putString(KEY_SONGS, array.toString()).apply()
    }

    private fun queryDisplayName(uri: Uri): String? = runCatching {
        appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull()

    private data class AudioMetadata(
        val title: String = "",
        val artist: String = "",
        val album: String = "",
        val durationMs: Long = 0L,
        val coverPath: String? = null,
    )

    private fun readMetadata(file: File): AudioMetadata {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE).orEmpty().trim()
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST).orEmpty().trim()
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM).orEmpty().trim()
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                ?.coerceAtLeast(0L) ?: 0L
            val coverPath = retriever.embeddedPicture?.takeIf { it.isNotEmpty() }?.let { bytes ->
                runCatching {
                    File(file.parentFile, "${file.nameWithoutExtension}_cover.jpg").apply { writeBytes(bytes) }.absolutePath
                }.getOrNull()
            }
            AudioMetadata(title, artist, album, duration, coverPath)
        } catch (_: Exception) {
            AudioMetadata()
        } finally {
            runCatching { retriever.release() }
        }
    }

    @Synchronized
    private fun savePlaylists(playlists: List<LocalPlaylist>) {
        val array = JSONArray()
        playlists.forEach { playlist ->
            array.put(JSONObject().apply {
                put("id", playlist.id)
                put("name", playlist.name)
                put("createdAtMs", playlist.createdAtMs)
                put("songIds", JSONArray().apply { playlist.songIds.forEach(::put) })
                put("addedAt", JSONObject().apply {
                    playlist.addedAtBySongId.forEach { (songId, addedAtMs) -> put(songId, addedAtMs) }
                })
            })
        }
        prefs.edit().putString(KEY_PLAYLISTS, array.toString()).apply()
    }

    private fun parseSongs(raw: String): List<LocalSong> = runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val id = row.optString("id").takeIf(String::isNotBlank) ?: continue
                add(
                    LocalSong(
                        id = id,
                        title = row.optString("title", "未知歌曲").ifBlank { "未知歌曲" },
                        artist = row.optString("artist", "未知歌手").ifBlank { "未知歌手" },
                        album = row.optString("album"),
                        durationMs = row.optLong("durationMs"),
                        filePath = row.optString("filePath"),
                        uri = row.optString("uri").takeIf(String::isNotBlank),
                        coverPath = row.optString("coverPath").takeIf(String::isNotBlank),
                        imported = row.optBoolean("imported", true),
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun parsePlaylists(raw: String): List<LocalPlaylist> = runCatching {
        val array = JSONArray(raw)
        buildList {
            for (index in 0 until array.length()) {
                val row = array.optJSONObject(index) ?: continue
                val id = row.optString("id").takeIf(String::isNotBlank) ?: continue
                val idsArray = row.optJSONArray("songIds") ?: JSONArray()
                val ids = buildList {
                    for (songIndex in 0 until idsArray.length()) {
                        idsArray.optString(songIndex).takeIf(String::isNotBlank)?.let(::add)
                    }
                }
                val addedObject = row.optJSONObject("addedAt") ?: JSONObject()
                val addedAt = buildMap {
                    addedObject.keys().forEach { songId ->
                        val value = addedObject.optLong(songId, 0L)
                        if (value > 0L) put(songId, value)
                    }
                }
                add(
                    LocalPlaylist(
                        id = id,
                        name = row.optString("name").ifBlank { "未命名歌单" },
                        songIds = ids.distinct(),
                        createdAtMs = row.optLong("createdAtMs"),
                        addedAtBySongId = addedAt,
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    private fun safeId(id: String): String = id.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private companion object {
        const val PREFS_NAME = "local_music_library"
        const val KEY_SONGS = "imported_songs"
        const val KEY_PLAYLISTS = "playlists"
        val AUDIO_EXTENSIONS = setOf("mp3", "flac", "wav", "m4a", "aac", "ogg", "ape", "opus", "wma", "aiff", "dsf")
    }
}
