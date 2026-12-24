package com.musicfusion.platform.kugou

import java.security.MessageDigest

internal actual fun md5HexUtf8(value: String): String {
    val digest = MessageDigest.getInstance("MD5").digest(value.encodeToByteArray())
    val out = StringBuilder(digest.size * 2)
    for (byte in digest) {
        val code = byte.toInt() and 0xFF
        out.append(HEX[code ushr 4])
        out.append(HEX[code and 0x0F])
    }
    return out.toString()
}

private const val HEX = "0123456789abcdef"