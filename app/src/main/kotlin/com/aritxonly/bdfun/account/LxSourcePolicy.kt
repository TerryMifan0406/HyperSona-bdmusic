package com.aritxonly.bdfun.account

import org.json.JSONArray
import org.json.JSONObject

/** Pure metadata/quality/track-shape helpers shared by the LX source integration. */
internal object LxSourcePolicy {
    private val META_REGEX = Regex("""(?m)^\s*\*?\s*@([A-Za-z]+)\s*:?\s*(.+?)\s*$""")
    private val META_KEYS = setOf("name", "description", "version", "author", "homepage")
    private val ALL_LX_QUALITIES = listOf("128k", "320k", "flac", "flac24bit")

    fun parseMeta(script: String): LxSourceMeta {
        val values = linkedMapOf<String, String>()
        for (match in META_REGEX.findAll(script.take(8_000))) {
            val key = match.groupValues[1].lowercase()
            if (key in META_KEYS && key !in values) values[key] = match.groupValues[2].trim()
        }
        return LxSourceMeta(
            name = values["name"]?.takeIf { it.isNotBlank() } ?: "导入的落雪音源",
            description = values["description"].orEmpty(),
            version = values["version"].orEmpty(),
            author = values["author"].orEmpty(),
            homepage = values["homepage"].orEmpty(),
        )
    }

    fun lxSourceKey(provider: HyperSonaProvider): String = when (provider) {
        HyperSonaProvider.KUGOU -> "kg"
        HyperSonaProvider.NETEASE -> "wy"
        HyperSonaProvider.QQ -> "tx"
    }

    fun chooseQuality(desired: MusicQuality, available: List<String>): LxQualityChoice? {
        val allowed = available.map { it.lowercase() }.toSet()
        val candidates = when (desired) {
            MusicQuality.STANDARD -> listOf("128k", "320k", "flac", "flac24bit")
            MusicQuality.HIGHER, MusicQuality.HIGH -> listOf("320k", "128k", "flac", "flac24bit")
            MusicQuality.LOSSLESS -> listOf("flac", "flac24bit", "320k", "128k")
            MusicQuality.HIRES, MusicQuality.SPATIAL, MusicQuality.SURROUND,
            MusicQuality.DOLBY, MusicQuality.VIVID, MusicQuality.MASTER ->
                listOf("flac24bit", "flac", "320k", "128k")
        }
        val chosen = candidates.firstOrNull { it in allowed } ?: return null
        return when (chosen) {
            "128k" -> LxQualityChoice(chosen, MusicQuality.STANDARD, "MP3", 128_000)
            "320k" -> LxQualityChoice(chosen, MusicQuality.HIGH, "MP3", 320_000)
            "flac" -> LxQualityChoice(chosen, MusicQuality.LOSSLESS, "FLAC", 0)
            else -> LxQualityChoice(chosen, MusicQuality.HIRES, "FLAC", 0)
        }
    }

    fun buildMusicInfo(source: String, track: HyperSonaTrack): JSONObject {
        val info = JSONObject()
        info.put("source", source)
        info.put("name", track.title)
        info.put("singer", track.artist)
        info.put("albumName", track.album)
        info.put("interval", formatInterval(track.durationMs))
        info.put("duration", ((track.durationMs ?: 0L) / 1000L).toInt())
        info.put("img", track.coverUrl.orEmpty())
        info.put("lrc", JSONObject.NULL)
        info.put("otherSource", JSONObject.NULL)
        info.put("source_id", track.id)
        info.put("songmid", track.id)
        when (source) {
            "wy" -> populateNetease(info, track)
            "kg" -> populateKugou(info, track)
            "tx" -> populateQq(info, track)
        }
        return info
    }

    private fun populateNetease(info: JSONObject, track: HyperSonaTrack) {
        val idValue: Any = track.id.toLongOrNull() ?: track.id
        info.put("id", idValue)
        info.put("songmid", idValue)
        info.put("albumId", "")
        putEmptyTypeTables(info)
    }

    private fun populateKugou(info: JSONObject, track: HyperSonaTrack) {
        val hash = track.playbackId?.takeIf { it.isNotBlank() } ?: track.id
        info.put("hash", hash)
        info.put("albumId", track.kugouAlbumId.orEmpty())
        info.put("albumAudioId", track.kugouAlbumAudioId.orEmpty())
        val types = JSONArray()
        val typeMap = JSONObject()
        for (quality in ALL_LX_QUALITIES) {
            types.put(JSONObject().apply {
                put("type", quality)
                put("hash", hash)
            })
            typeMap.put(quality, JSONObject().apply { put("hash", hash) })
        }
        info.put("types", types)
        info.put("_types", typeMap)
        info.put("typeUrl", JSONObject())
    }

    private fun populateQq(info: JSONObject, track: HyperSonaTrack) {
        val mediaMid = track.qqMediaMid?.takeIf { it.isNotBlank() } ?: track.id
        val songId: Any = track.playbackId?.toLongOrNull() ?: track.playbackId ?: 0L
        val albumMid = COVER_ALBUM_MID.find(track.coverUrl.orEmpty())?.groupValues?.getOrNull(1).orEmpty()
        info.put("strMediaMid", mediaMid)
        info.put("media_mid", mediaMid)
        info.put("mediaMid", mediaMid)
        info.put("songId", songId)
        info.put("songid", songId)
        info.put("albumMid", albumMid)
        info.put("albumId", albumMid)
        putEmptyTypeTables(info, withEntries = true)
    }

    private fun putEmptyTypeTables(info: JSONObject, withEntries: Boolean = false) {
        val types = JSONArray()
        val typeMap = JSONObject()
        if (withEntries) {
            for (quality in ALL_LX_QUALITIES) {
                types.put(JSONObject().apply { put("type", quality) })
                typeMap.put(quality, JSONObject())
            }
        }
        info.put("types", types)
        info.put("_types", typeMap)
        info.put("typeUrl", JSONObject())
    }

    private fun formatInterval(durationMs: Long?): String {
        val totalSeconds = ((durationMs ?: 0L) / 1000L).coerceAtLeast(0L)
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return "%d:%02d".format(minutes, seconds)
    }

    private val COVER_ALBUM_MID = Regex("""T002R\d+x\d+M000([A-Za-z0-9]+)\.jpg""")
}
