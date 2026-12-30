package com.aritxonly.bdfun.account

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

internal fun encodePlaylistArrangement(arrangement: PlaylistArrangement): JSONObject = JSONObject().apply {
    put("version", 1)
    put("batches", JSONArray().apply {
        arrangement.batches.forEach { batch ->
            put(JSONObject().apply {
                put("id", batch.id)
                put("name", batch.name)
                put("mode", batch.mode.name)
                put("trackKeys", JSONArray().apply { batch.trackKeys.forEach(::put) })
            })
        }
    })
    put("addedAt", JSONObject().apply {
        arrangement.addedAtMs.forEach { (key, value) -> put(key, value) }
    })
}

internal fun decodePlaylistArrangement(raw: String): PlaylistArrangement? {
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    val batchArray = root.optJSONArray("batches") ?: JSONArray()
    val batches = buildList {
        for (index in 0 until batchArray.length()) {
            val row = batchArray.optJSONObject(index) ?: continue
            val id = row.optString("id").trim().takeIf { it.isNotEmpty() } ?: continue
            val keysArray = row.optJSONArray("trackKeys") ?: JSONArray()
            val keys = buildList {
                for (keyIndex in 0 until keysArray.length()) {
                    keysArray.optString(keyIndex).trim().takeIf { it.isNotEmpty() }?.let(::add)
                }
            }.distinct()
            val mode = runCatching {
                PlaylistSortMode.valueOf(row.optString("mode").trim().uppercase())
            }.getOrDefault(PlaylistSortMode.CUSTOM)
            add(
                PlaylistBatch(
                    id = id,
                    name = row.optString("name").trim().ifBlank { DEFAULT_PLAYLIST_BATCH_NAME },
                    mode = mode,
                    trackKeys = keys,
                ),
            )
        }
    }
    val addedObject = root.optJSONObject("addedAt") ?: JSONObject()
    val addedAt = buildMap {
        addedObject.keys().forEach { key ->
            val value = addedObject.optLong(key, 0L)
            if (value > 0L) put(key, value)
        }
    }
    return PlaylistArrangement(batches = batches, addedAtMs = addedAt)
}

/** Local arrangement overlay keyed per playlist; platform playlists stay read-only remotely. */
class PlaylistArrangementStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun load(playlistKey: String): PlaylistArrangement? {
        val raw = prefs.getString(prefKey(playlistKey), null) ?: return null
        return decodePlaylistArrangement(raw)
    }

    @Synchronized
    fun save(playlistKey: String, arrangement: PlaylistArrangement) {
        prefs.edit().putString(prefKey(playlistKey), encodePlaylistArrangement(arrangement).toString()).apply()
    }

    @Synchronized
    fun delete(playlistKey: String) {
        prefs.edit().remove(prefKey(playlistKey)).apply()
    }

    companion object {
        const val PREFS_NAME = "playlist_arrangements"
        private const val KEY_PREFIX = "arrangement:"

        fun prefKey(playlistKey: String): String = KEY_PREFIX + playlistKey
    }
}
