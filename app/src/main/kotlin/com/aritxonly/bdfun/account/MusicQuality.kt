package com.aritxonly.bdfun.account

import android.content.Context

/** Cross-provider audio quality levels; [level] matches NetEase/QQ API names. */
enum class MusicQuality(val level: String) {
    STANDARD("standard"),
    HIGHER("higher"),
    HIGH("exhigh"),
    LOSSLESS("lossless"),
    HIRES("hires"),
    SPATIAL("jyeffect"),
    SURROUND("sky"),
    DOLBY("dolby"),
    VIVID("vivid"),
    MASTER("jymaster"),
}

/** One available quality returned by a provider for the current track. */
data class MusicQualityOption(
    val quality: MusicQuality,
    val codec: String = "",
    val sampleRate: Int = 0,
    val bits: Int = 0,
    val bitrate: Int = 0,
) {
    fun summary(provider: HyperSonaProvider): String = buildList {
        add(MusicQualitySettings.label(provider, quality))
        if (codec.isNotBlank()) add(codec.uppercase())
        val specs = buildList {
            if (sampleRate > 0) {
                val khz = sampleRate / 1000.0
                add(
                    if (khz % 1.0 == 0.0) "${khz.toInt()} kHz"
                    else String.format(java.util.Locale.US, "%.1f kHz", khz),
                )
            }
            if (bits > 0) add("$bits bit")
            if (bitrate > 0) add("${bitrate / 1000} kb/s")
        }
        if (specs.isNotEmpty()) add(specs.joinToString(" / "))
    }.joinToString(" · ")
}

/** Resolved stream plus the actual quality/codec the provider returned. */
data class ResolvedMusicSource(
    val url: String,
    val quality: MusicQuality,
    val codec: String = "",
    val bitrate: Int = 0,
    /** Official platform returned a trial/preview stream (no VIP playback permission). */
    val isTrial: Boolean = false,
)

object MusicQualitySettings {
    private const val PREFS = "music_quality"

    fun catalog(provider: HyperSonaProvider): List<MusicQuality> = when (provider) {
        HyperSonaProvider.QQ -> listOf(
            MusicQuality.STANDARD,
            MusicQuality.HIGHER,
            MusicQuality.HIGH,
            MusicQuality.LOSSLESS,
            MusicQuality.HIRES,
            MusicQuality.SPATIAL,
            MusicQuality.VIVID,
            MusicQuality.MASTER,
        )
        HyperSonaProvider.KUGOU -> listOf(
            MusicQuality.STANDARD,
            MusicQuality.HIGHER,
            MusicQuality.LOSSLESS,
        )
        HyperSonaProvider.NETEASE -> listOf(
            MusicQuality.STANDARD,
            MusicQuality.HIGHER,
            MusicQuality.HIGH,
            MusicQuality.LOSSLESS,
            MusicQuality.HIRES,
            MusicQuality.SPATIAL,
            MusicQuality.SURROUND,
            MusicQuality.DOLBY,
            MusicQuality.VIVID,
            MusicQuality.MASTER,
        )
    }

    fun label(provider: HyperSonaProvider, quality: MusicQuality): String = when (provider) {
        HyperSonaProvider.KUGOU -> when (quality) {
            MusicQuality.STANDARD -> "标准"
            MusicQuality.HIGHER, MusicQuality.HIGH -> "高品"
            MusicQuality.LOSSLESS -> "无损"
            MusicQuality.HIRES -> "Hi-Res"
            else -> "标准"
        }
        HyperSonaProvider.QQ -> when (quality) {
            MusicQuality.STANDARD -> "标准"
            MusicQuality.HIGHER -> "较高"
            MusicQuality.HIGH -> "HQ 高品质"
            MusicQuality.LOSSLESS -> "SQ 无损品质"
            MusicQuality.HIRES -> "Hi-Res"
            MusicQuality.SPATIAL -> "臻品音质"
            MusicQuality.SURROUND -> "沉浸环绕声"
            MusicQuality.DOLBY -> "杜比全景声"
            MusicQuality.VIVID -> "臻品全景声"
            MusicQuality.MASTER -> "臻品母带"
        }
        HyperSonaProvider.NETEASE -> when (quality) {
            MusicQuality.STANDARD -> "标准"
            MusicQuality.HIGHER -> "较高"
            MusicQuality.HIGH -> "极高"
            MusicQuality.LOSSLESS -> "无损"
            MusicQuality.HIRES -> "Hi-Res"
            MusicQuality.SPATIAL -> "高清臻音"
            MusicQuality.SURROUND -> "沉浸环绕声"
            MusicQuality.DOLBY -> "杜比全景声"
            MusicQuality.VIVID -> "臻音全景声"
            MusicQuality.MASTER -> "超清母带"
        }
    }

    /** Provider-specific query value: Kugou uses bitrate names, others use API level names. */
    fun providerLevel(provider: HyperSonaProvider, quality: MusicQuality): String = when (provider) {
        HyperSonaProvider.KUGOU -> when (quality) {
            MusicQuality.STANDARD -> "128"
            MusicQuality.HIGHER, MusicQuality.HIGH -> "320"
            MusicQuality.LOSSLESS, MusicQuality.HIRES, MusicQuality.MASTER -> "flac"
            else -> "128"
        }
        else -> quality.level
    }

    fun defaultQuality(context: Context, provider: HyperSonaProvider): MusicQuality {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(prefKey(provider), null)
        return MusicQuality.entries.firstOrNull { it.name == raw }
            ?.takeIf { it in catalog(provider) }
            ?: MusicQuality.STANDARD
    }

    fun setDefaultQuality(context: Context, provider: HyperSonaProvider, quality: MusicQuality) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(prefKey(provider), quality.name).apply()
    }

    private fun prefKey(provider: HyperSonaProvider): String = when (provider) {
        HyperSonaProvider.QQ -> "qq_quality"
        HyperSonaProvider.KUGOU -> "kugou_quality"
        HyperSonaProvider.NETEASE -> "netease_quality"
    }
}
