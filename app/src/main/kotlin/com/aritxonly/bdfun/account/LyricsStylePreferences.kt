package com.aritxonly.bdfun.account

import android.content.Context
import android.content.SharedPreferences
import com.aritxonly.bdfun.LYRIC_FONT_SIZE_DEFAULT_SP
import com.aritxonly.bdfun.LYRIC_FONT_SIZE_MAX_SP
import com.aritxonly.bdfun.LYRIC_FONT_SIZE_MIN_SP
import com.musicfusion.ui.teak.Md3LyricAuxMode
import com.musicfusion.ui.teak.Md3LyricPosition
import com.musicfusion.ui.teak.Md3LyricStyle

internal const val LYRIC_LINE_HEIGHT_DEFAULT = 1.4f
internal const val LYRIC_LINE_HEIGHT_MIN = 1.15f
internal const val LYRIC_LINE_HEIGHT_MAX = 1.8f
internal const val LYRIC_ALIGN_POSITION_DEFAULT = 0.36f
internal const val LYRIC_ALIGN_POSITION_MIN = 0.22f
internal const val LYRIC_ALIGN_POSITION_MAX = 0.55f

/** Persisted lyric layout/style preferences shared by the player and the lyric settings page. */
data class LyricsStylePreferences(
    val fontSizeSp: Float = LYRIC_FONT_SIZE_DEFAULT_SP,
    val lineHeight: Float = LYRIC_LINE_HEIGHT_DEFAULT,
    val position: Md3LyricPosition = Md3LyricPosition.Left,
    val alignPosition: Float = LYRIC_ALIGN_POSITION_DEFAULT,
    val showAux: Boolean = true,
    val showRomanization: Boolean = false,
    val glowEnabled: Boolean = true,
    val blurEnabled: Boolean = true,
    val lyricInfoEnabled: Boolean = true,
) {
    fun normalized(): LyricsStylePreferences = copy(
        fontSizeSp = fontSizeSp.coerceIn(LYRIC_FONT_SIZE_MIN_SP, LYRIC_FONT_SIZE_MAX_SP),
        lineHeight = lineHeight.coerceIn(LYRIC_LINE_HEIGHT_MIN, LYRIC_LINE_HEIGHT_MAX),
        alignPosition = alignPosition.coerceIn(LYRIC_ALIGN_POSITION_MIN, LYRIC_ALIGN_POSITION_MAX),
    )

    fun toMd3Style(): Md3LyricStyle {
        val normalized = normalized()
        val fontSize = normalized.fontSizeSp
        return Md3LyricStyle.Default.copy(
            fontSizeSp = fontSize,
            // TeakMd3Lyrics 的 baseLineHeightSp = fontSize * ((fontSize / 15) * lineSpacing)，
            // 反算后实际行高恰好等于 fontSize * lineHeight，避免大字号下行距平方放大。
            lineSpacing = 15f * normalized.lineHeight / fontSize,
            fontWeight = 700,
            inactiveScale = 25f / 30f,
            alignPosition = normalized.alignPosition,
            liftHeightDp = if (normalized.glowEnabled) 1.2f else 0f,
            glowEnabled = normalized.glowEnabled,
            blurEnabled = normalized.blurEnabled,
            blurIntensity = 1f,
            showAuxLine = normalized.showAux,
            auxMode = if (normalized.showRomanization) Md3LyricAuxMode.Roma else Md3LyricAuxMode.Translation,
            position = normalized.position,
            playedOpacity = 1f,
            unplayedOpacity = 0.38f,
            inactiveOpacity = 0.86f,
            horizontalPaddingDp = 0f,
            dynamicColor = false,
        )
    }
}

internal object LyricsStyleStore {
    private const val PREFS_NAME = "music_lyrics"

    fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun read(context: Context): LyricsStylePreferences = read(prefs(context))

    fun read(prefs: SharedPreferences): LyricsStylePreferences = LyricsStylePreferences(
        fontSizeSp = prefs.getFloat("lyric_font_size", LYRIC_FONT_SIZE_DEFAULT_SP),
        lineHeight = prefs.getFloat("lyric_line_height", LYRIC_LINE_HEIGHT_DEFAULT),
        position = runCatching {
            Md3LyricPosition.valueOf(prefs.getString("lyric_position", Md3LyricPosition.Left.name).orEmpty())
        }.getOrDefault(Md3LyricPosition.Left),
        alignPosition = prefs.getFloat("lyric_align_position", LYRIC_ALIGN_POSITION_DEFAULT),
        showAux = prefs.getBoolean("lyric_show_aux", true),
        showRomanization = prefs.getBoolean("lyric_show_romanization", false),
        glowEnabled = prefs.getBoolean("lyric_glow", true),
        blurEnabled = prefs.getBoolean("lyric_blur", true),
        lyricInfoEnabled = prefs.getBoolean("lyric_info_enabled", true),
    ).normalized()

    fun write(context: Context, value: LyricsStylePreferences) {
        val normalized = value.normalized()
        prefs(context).edit()
            .putFloat("lyric_font_size", normalized.fontSizeSp)
            .putFloat("lyric_line_height", normalized.lineHeight)
            .putString("lyric_position", normalized.position.name)
            .putFloat("lyric_align_position", normalized.alignPosition)
            .putBoolean("lyric_show_aux", normalized.showAux)
            .putBoolean("lyric_show_romanization", normalized.showRomanization)
            .putBoolean("lyric_glow", normalized.glowEnabled)
            .putBoolean("lyric_blur", normalized.blurEnabled)
            .putBoolean("lyric_info_enabled", normalized.lyricInfoEnabled)
            .apply()
    }
}
