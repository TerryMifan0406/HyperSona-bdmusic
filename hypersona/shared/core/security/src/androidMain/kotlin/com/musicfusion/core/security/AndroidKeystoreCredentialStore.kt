package com.musicfusion.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import android.system.Os
import com.musicfusion.core.model.SafeCode
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Android Keystore production adapter.
 *
 * One AES-256-GCM key is created per CredentialId. The key never leaves
 * AndroidKeyStore; only the IV and ciphertext are persisted in app-private files.
 */
class AndroidKeystoreCredentialStore(
    private val context: Context
) : CredentialStore {

    init {
        SecretRevealPolicy.allow(RevealPurpose.SECURE_STORAGE_WRITE)
    }

    override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
        val lock = lockFor(id)
        synchronized(lock) {
            var plaintext: ByteArray? = null
            try {
                val key = ensureKey(id)
                plaintext = value.reveal(RevealPurpose.SECURE_STORAGE_WRITE)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val ciphertext = cipher.doFinal(plaintext)
                val iv = cipher.iv ?: throw GeneralSecurityException("GCM IV missing")
                writeRecord(id, iv, ciphertext)
                return CredentialStoreResult.Success(Unit)
            } catch (e: Exception) {
                return failureFor(e)
            } finally {
                plaintext?.fill(0)
            }
        }
    }

    override fun load(id: CredentialId): CredentialStoreResult<SecretValue> {
        val lock = lockFor(id)
        synchronized(lock) {
            val file = storageFile(context, id)
            if (!file.isFile) {
                return CredentialStoreResult.Failure(SafeCode.STORAGE_NOT_FOUND, CredentialStoreStatus.READY)
            }
            val key = existingKey(id)
                ?: return CredentialStoreResult.Failure(SafeCode.STORAGE_UNAVAILABLE, CredentialStoreStatus.KEY_MISSING)
            var plaintext: ByteArray? = null
            try {
                val record = readRecord(id, file)
                val cipher = Cipher.getInstance(TRANSFORMATION)
                cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, record.iv))
                plaintext = cipher.doFinal(record.ciphertext)
                return CredentialStoreResult.Success(SecretValue.fromBytes(plaintext))
            } catch (e: Exception) {
                return failureFor(e)
            } finally {
                plaintext?.fill(0)
            }
        }
    }

    override fun delete(id: CredentialId): CredentialStoreResult<Unit> {
        val lock = lockFor(id)
        synchronized(lock) {
            return try {
                val file = storageFile(context, id)
                cleanupTemporaryFiles(storageDirectory(context), id)
                if (file.exists() && !file.delete()) {
                    CredentialStoreResult.Failure(SafeCode.STORAGE_IO_ERROR, CredentialStoreStatus.IO_ERROR)
                } else {
                    CredentialStoreResult.Success(Unit)
                }
            } catch (e: SecurityException) {
                CredentialStoreResult.Failure(SafeCode.STORAGE_ACCESS_DENIED, CredentialStoreStatus.UNAVAILABLE)
            } catch (e: Exception) {
                CredentialStoreResult.Failure(SafeCode.STORAGE_IO_ERROR, CredentialStoreStatus.IO_ERROR)
            }
        }
    }

    override fun contains(id: CredentialId): Boolean =
        try {
            storageFile(context, id).isFile
        } catch (_: SecurityException) {
            false
        }

    override fun getStorageStatus(): CredentialStoreStatus {
        return try {
            val directory = storageDirectory(context)
            if (!directory.exists() && !directory.mkdirs()) {
                CredentialStoreStatus.UNAVAILABLE
            } else if (!directory.isDirectory || !directory.canWrite()) {
                CredentialStoreStatus.UNAVAILABLE
            } else {
                CredentialStoreStatus.READY
            }
        } catch (e: SecurityException) {
            CredentialStoreStatus.UNAVAILABLE
        } catch (e: Exception) {
            CredentialStoreStatus.UNKNOWN
        }
    }

    private fun ensureKey(id: CredentialId): SecretKey {
        existingKey(id)?.let { return it }
        val alias = keyAlias(id)
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            alias,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setKeySize(256)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun existingKey(id: CredentialId): SecretKey? {
        val keyStore = keyStore()
        val alias = keyAlias(id)
        if (!keyStore.containsAlias(alias)) return null
        val key = keyStore.getKey(alias, null)
        return key as? SecretKey
    }

    private fun keyStore(): KeyStore =
        KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    private fun writeRecord(id: CredentialId, iv: ByteArray, ciphertext: ByteArray) {
        require(iv.size in 1..MAX_IV_BYTES) { "invalid IV length" }
        require(ciphertext.size in 1..MAX_CIPHERTEXT_BYTES) { "invalid ciphertext length" }
        val directory = storageDirectory(context)
        if (!directory.exists() && !directory.mkdirs()) throw IOException("credential directory unavailable")
        if (!directory.isDirectory || !directory.canWrite()) throw IOException("credential directory not writable")
        cleanupTemporaryFiles(directory, id)

        val target = storageFile(context, id)
        val temp = File(directory, "${id.storageName}.${System.nanoTime()}.tmp")
        try {
            var output: DataOutputStream? = null
            try {
                val fileOutput = FileOutputStream(temp)
                output = DataOutputStream(BufferedOutputStream(fileOutput))
                output.writeInt(MAGIC)
                output.writeInt(FORMAT_VERSION)
                val idBytes = id.storageName.toByteArray(Charsets.UTF_8)
                output.writeInt(idBytes.size)
                output.write(idBytes)
                output.writeInt(iv.size)
                output.write(iv)
                output.writeInt(ciphertext.size)
                output.write(ciphertext)
                output.flush()
                fileOutput.fd.sync()
            } finally {
                output?.close()
            }
            Os.rename(temp.absolutePath, target.absolutePath)
        } finally {
            if (temp.exists()) temp.delete()
        }
    }

    private fun readRecord(id: CredentialId, file: File): Record {
        if (file.length() !in 1..MAX_RECORD_BYTES) throw CorruptRecordException()
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
            if (input.readInt() != MAGIC) throw CorruptRecordException()
            if (input.readInt() != FORMAT_VERSION) throw CorruptRecordException()
            val idLength = input.readInt()
            if (idLength !in 1..MAX_ID_BYTES) throw CorruptRecordException()
            val idBytes = ByteArray(idLength)
            input.readFully(idBytes)
            if (String(idBytes, Charsets.UTF_8) != id.storageName) throw CorruptRecordException()
            val ivLength = input.readInt()
            if (ivLength !in 1..MAX_IV_BYTES) throw CorruptRecordException()
            val iv = ByteArray(ivLength)
            input.readFully(iv)
            val ciphertextLength = input.readInt()
            if (ciphertextLength !in 1..MAX_CIPHERTEXT_BYTES) throw CorruptRecordException()
            val ciphertext = ByteArray(ciphertextLength)
            input.readFully(ciphertext)
            if (input.available() != 0) throw CorruptRecordException()
            return Record(iv, ciphertext)
        }
    }

    private fun cleanupTemporaryFiles(directory: File, id: CredentialId) {
        directory.listFiles()
            ?.filter {
                it.isFile &&
                    it.name.startsWith("${id.storageName}.") &&
                    it.name.endsWith(".tmp")
            }
            ?.forEach { it.delete() }
    }

    private fun failureFor(e: Exception): CredentialStoreResult.Failure = when (e) {        is KeyPermanentlyInvalidatedException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_UNAVAILABLE, CredentialStoreStatus.KEY_UNAVAILABLE)
        is AEADBadTagException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_CORRUPTED, CredentialStoreStatus.CORRUPTED)
        is CorruptRecordException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_CORRUPTED, CredentialStoreStatus.CORRUPTED)
        is SecurityException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_ACCESS_DENIED, CredentialStoreStatus.UNAVAILABLE)
        is UnrecoverableKeyException, is GeneralSecurityException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_UNAVAILABLE, CredentialStoreStatus.KEY_UNAVAILABLE)
        is IOException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_IO_ERROR, CredentialStoreStatus.IO_ERROR)
        else ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_IO_ERROR, CredentialStoreStatus.UNKNOWN)
    }

    private class Record(val iv: ByteArray, val ciphertext: ByteArray)

    private class CorruptRecordException : Exception()

    companion object {
        const val KEY_ALIAS_PREFIX = "musicfusion.credential."
        const val KEY_ALIAS_SUFFIX = ".v1"
        const val CREDENTIAL_DIRECTORY = "credentials"
        const val FILE_EXTENSION = ".cred"

        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val MAGIC = 0x4D464332 // MFC2
        private const val FORMAT_VERSION = 1
        private const val MAX_ID_BYTES = 64
        private const val MAX_IV_BYTES = 64
        private const val MAX_CIPHERTEXT_BYTES = 64 * 1024
        private const val MAX_RECORD_BYTES = MAX_CIPHERTEXT_BYTES + 1024
        private val locks = java.util.concurrent.ConcurrentHashMap<CredentialId, Any>()

        fun keyAlias(id: CredentialId): String =
            "$KEY_ALIAS_PREFIX${id.storageName}$KEY_ALIAS_SUFFIX"

        fun storageDirectory(context: Context): File =
            File(context.filesDir, CREDENTIAL_DIRECTORY)

        fun storageFile(context: Context, id: CredentialId): File =
            File(storageDirectory(context), "${id.storageName}$FILE_EXTENSION")

        private fun lockFor(id: CredentialId): Any =
            locks.getOrPut(id) { Any() }
    }
}
