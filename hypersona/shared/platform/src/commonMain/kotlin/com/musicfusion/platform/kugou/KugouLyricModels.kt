package com.musicfusion.platform.kugou

/**
 * Decoded MD3Music lyric payload.
 *
 * KRC carries word-level timing; LRC is the line-level fallback. Translation
 * and romanization stay as independent LRC texts so the UI parser can align
 * them by timestamp exactly like MD3Music's parser chain.
 */
class KugouLyricPayload(
    val decodedKrc: String?,
    val decodedLrc: String?,
    val translationLrc: String?,
    val romaLrc: String?,
) {
    val preferredText: String?
        get() = decodedKrc?.takeIf { it.isNotBlank() }
            ?: decodedLrc?.takeIf { it.isNotBlank() }

    fun safeString(): String =
        "KugouLyricPayload(hasKrc=${!decodedKrc.isNullOrBlank()}," +
            "hasLrc=${!decodedLrc.isNullOrBlank()}," +
            "hasTranslation=${!translationLrc.isNullOrBlank()}," +
            "hasRoma=${!romaLrc.isNullOrBlank()})"

    override fun toString(): String = safeString()
}
