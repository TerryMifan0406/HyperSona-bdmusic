package com.musicfusion.platform.kugou

import android.util.Base64
import java.math.BigInteger
import java.security.KeyFactory
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec

internal actual fun kugouRawRsaHex(data: String): String {
    return rawRsaHex(data, KUGOU_PUBLIC_KEY)
}

internal actual fun kugouRawRsaHexLite(data: String): String {
    return rawRsaHex(data, KUGOU_LITE_PUBLIC_KEY)
}

private fun rawRsaHex(data: String, publicKey: String): String {
    val encoded = Base64.decode(publicKey, Base64.DEFAULT)
    val key = KeyFactory.getInstance("RSA")
        .generatePublic(X509EncodedKeySpec(encoded)) as RSAPublicKey
    val width = (key.modulus.bitLength() + 7) / 8
    val source = data.encodeToByteArray()
    require(source.size <= width) { "Kugou RSA payload is too large" }
    val padded = ByteArray(width)
    source.copyInto(padded, destinationOffset = 0)
    val encrypted = BigInteger(1, padded).modPow(key.publicExponent, key.modulus)
    val raw = encrypted.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
    val fixed = ByteArray(width)
    raw.copyInto(fixed, destinationOffset = width - raw.size)
    return fixed.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
}

private const val KUGOU_PUBLIC_KEY =
    "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDIAG7QOELSYoIJvTFJhMpe1s/g" +
        "bjDJX51HBNnEl5HXqTW6lQ7LC8jr9fWZTwusknp+sVGzwd40MwP6U5yDE27M/X1+" +
        "UR4tvOGOqp94TJtQ1EPnWGWXngpeIW5GxoQGao1rmYWAu6oi1z9XkChrsUdC6DJE" +
        "5E221wf/4WLFxwAtRQIDAQAB"

private const val KUGOU_LITE_PUBLIC_KEY =
    "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDECi0Np2UR87scwrvTr72L6oO0" +
        "1rBbbBPriSDFPxr3Z5syug0O24QyQO8bg27+0+4kBzTBTBOZ/WWU0WryL1JSXRTXL" +
        "gFVxtzIY41Pe7lPOgsfTCn5kZcvKhYKJesKnnJDNr5/abvTGf+rHG3YRwsCHcQ08" +
        "/q6ifSioBszvb3QiwIDAQAB"
