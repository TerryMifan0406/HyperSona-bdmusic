package com.musicfusion.platform.netease

import android.util.Base64
import java.math.BigInteger
import java.security.KeyFactory
import java.security.SecureRandom
import java.security.interfaces.RSAPublicKey
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

private val IV = byteArrayOf(0x30, 0x31, 0x30, 0x32, 0x30, 0x33, 0x30, 0x34, 0x30, 0x35, 0x30, 0x36, 0x30, 0x37, 0x30, 0x38)
private val PRESET_KEY = "0CoJUm6Qyw8W8jud".encodeToByteArray()
private const val BASE62 = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789"

internal actual fun neteaseWeapiEncrypt(json: String): NeteaseWeapiPayload {
    val random = SecureRandom()
    val secret = buildString(16) {
        repeat(16) { append(BASE62[random.nextInt(BASE62.length)]) }
    }
    val first = aesCbcBase64(json, PRESET_KEY)
    val params = aesCbcBase64(first, secret.encodeToByteArray())
    val encSecKey = rawRsaHex(secret.reversed())
    return NeteaseWeapiPayload(params, encSecKey)
}

private fun aesCbcBase64(text: String, key: ByteArray): String {
    val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
    cipher.init(
        Cipher.ENCRYPT_MODE,
        SecretKeySpec(key, "AES"),
        IvParameterSpec(IV)
    )
    val encrypted = cipher.doFinal(text.encodeToByteArray())
    return Base64.encodeToString(encrypted, Base64.NO_WRAP)
}

private fun rawRsaHex(data: String): String {
    val cleaned = NETEASE_PUBLIC_KEY
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
        .replace("\n", "")
        .replace("\r", "")
    val decoded = Base64.decode(cleaned, Base64.DEFAULT)
    val key = KeyFactory.getInstance("RSA")
        .generatePublic(X509EncodedKeySpec(decoded)) as RSAPublicKey
    val width = (key.modulus.bitLength() + 7) / 8
    val source = data.encodeToByteArray()
    require(source.size <= width) { "Netease RSA payload is too large" }
    val padded = ByteArray(width)
    source.copyInto(padded, destinationOffset = width - source.size)
    val encrypted = BigInteger(1, padded).modPow(key.publicExponent, key.modulus)
    val raw = encrypted.toByteArray().dropWhile { it == 0.toByte() }.toByteArray()
    val fixed = ByteArray(width)
    raw.copyInto(fixed, destinationOffset = width - raw.size)
    return fixed.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
}

private const val NETEASE_PUBLIC_KEY =
    "MIGfMA0GCSqGSIb3DQEBAQUAA4GNADCBiQKBgQDgtQn2JZ34ZC28NWYpAUd98iZ37" +
        "BUrX/aKzmFbt7clFSs6sXqHauqKWqdtLkF2KexO40H1YTX8z2lSgBBOAxLsvakl" +
        "V8k4cBFK9snQXE9/DDaFt6Rr7iVZMldczhC0JNgTz+SHXT6CBHuX3e9SdB1Ua44" +
        "oncaTWz7OBGLbCiK45wIDAQAB"
