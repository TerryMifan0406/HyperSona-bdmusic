package com.aritxonly.bdfun.account

import java.net.URLDecoder
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Host-side crypto helpers exposed to LX custom sources via `lx.utils`.
 * Behaviour mirrors lx-music-mobile's QuickJS native helpers.
 */
internal object LxSourceCrypto {
    private fun decode(value: String): ByteArray = Base64.getMimeDecoder().decode(value)

    private fun encode(value: ByteArray): String = Base64.getEncoder().encodeToString(value)

    fun strToBase64(value: String): String = encode(value.toByteArray(Charsets.UTF_8))

    fun base64ToByteArrayJson(value: String): String {
        val bytes = decode(value)
        return bytes.joinToString(prefix = "[", postfix = "]", separator = ",") { it.toInt().toString() }
    }

    fun md5(value: String): String {
        val decoded = runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
        val digest = MessageDigest.getInstance("MD5").digest(decoded.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun aesEncrypt(dataBase64: String, keyBase64: String, ivBase64: String, mode: String): String = runCatching {
        val data = decode(dataBase64)
        val key = decode(keyBase64)
        val cipher = Cipher.getInstance(mode)
        val secretKey = SecretKeySpec(key, "AES")
        if (ivBase64.isEmpty()) {
            cipher.init(Cipher.ENCRYPT_MODE, secretKey)
        } else {
            val rawIv = decode(ivBase64)
            val iv = ByteArray(16)
            System.arraycopy(rawIv, 0, iv, 0, minOf(rawIv.size, iv.size))
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, IvParameterSpec(iv))
        }
        encode(cipher.doFinal(data))
    }.getOrDefault("")

    fun rsaEncrypt(dataBase64: String, publicKeyBase64: String, padding: String): String = runCatching {
        val keyFactory = KeyFactory.getInstance("RSA")
        val publicKey = keyFactory.generatePublic(X509EncodedKeySpec(decode(publicKeyBase64.trim())))
        val cipher = Cipher.getInstance(padding)
        cipher.init(Cipher.ENCRYPT_MODE, publicKey)
        encode(cipher.doFinal(decode(dataBase64)))
    }.getOrDefault("")
}
