package com.musicfusion.platform.kugou

/**
 * Kugou's p field uses raw RSA over the UTF-8 payload left-padded to the
 * modulus width. It intentionally does not apply PKCS#1 padding.
 */
internal expect fun kugouRawRsaHex(data: String): String
internal expect fun kugouRawRsaHexLite(data: String): String
