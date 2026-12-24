package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.Crypt32
import com.sun.jna.platform.win32.Kernel32Util
import com.sun.jna.platform.win32.WinCrypt
import com.sun.jna.platform.win32.WinCrypt.DATA_BLOB
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.AccessDeniedException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.NoSuchFileException
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Windows CredentialStore production adapter using CurrentUser DPAPI.
 *
 * The DPAPI blob is the only credential payload on disk. The directory is
 * under the current user's LocalAppData by default and never a temp/shared path.
 */
class WindowsDpapiCredentialStore internal constructor(
    private val baseDirectory: Path
) : CredentialStore {

    constructor() : this(defaultBaseDirectory())

    init {
        SecretRevealPolicy.allow(RevealPurpose.SECURE_STORAGE_WRITE)
    }

    override fun save(id: CredentialId, value: SecretValue): CredentialStoreResult<Unit> {
        val lock = lockFor(id)
        synchronized(lock) {
            var plaintext: ByteArray? = null
            try {
                ensureDirectory()
                plaintext = value.reveal(RevealPurpose.SECURE_STORAGE_WRITE)
                val encrypted = protect(plaintext)
                writeRecord(id, encrypted)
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
            val file = storageFile(id)
            if (!Files.isRegularFile(file)) {
                return CredentialStoreResult.Failure(SafeCode.STORAGE_NOT_FOUND, CredentialStoreStatus.READY)
            }
            var plaintext: ByteArray? = null
            try {
                val record = readRecord(id, file)
                plaintext = unprotect(record.encrypted)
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
                cleanupTemporaryFiles(id)
                Files.deleteIfExists(storageFile(id))
                CredentialStoreResult.Success(Unit)
            } catch (e: SecurityException) {
                CredentialStoreResult.Failure(SafeCode.STORAGE_ACCESS_DENIED, CredentialStoreStatus.UNAVAILABLE)
            } catch (e: IOException) {
                CredentialStoreResult.Failure(SafeCode.STORAGE_IO_ERROR, CredentialStoreStatus.IO_ERROR)
            }
        }
    }

    override fun contains(id: CredentialId): Boolean =
        try {
            Files.isRegularFile(storageFile(id))
        } catch (_: SecurityException) {
            false
        }

    override fun getStorageStatus(): CredentialStoreStatus {
        return try {
            ensureDirectory()
            if (Files.isDirectory(baseDirectory) && Files.isWritable(baseDirectory)) {
                CredentialStoreStatus.READY
            } else {
                CredentialStoreStatus.UNAVAILABLE
            }
        } catch (e: SecurityException) {
            CredentialStoreStatus.UNAVAILABLE
        } catch (e: Exception) {
            CredentialStoreStatus.UNKNOWN
        }
    }

    private fun ensureDirectory() {
        Files.createDirectories(baseDirectory)
        if (!Files.isDirectory(baseDirectory) || !Files.isWritable(baseDirectory)) {
            throw IOException("credential directory not writable")
        }
    }

    private fun cleanupTemporaryFiles(id: CredentialId) {
        if (!Files.isDirectory(baseDirectory)) return
        Files.newDirectoryStream(baseDirectory, "${id.storageName}.*.tmp").use { stream ->
            for (path in stream) {
                Files.deleteIfExists(path)
            }
        }
    }

    private fun storageFile(id: CredentialId): Path =
        baseDirectory.resolve("${id.storageName}$FILE_EXTENSION")

    private fun writeRecord(id: CredentialId, encrypted: ByteArray) {
        require(encrypted.size in 1..MAX_ENCRYPTED_BYTES) { "invalid encrypted length" }
        ensureDirectory()
        cleanupTemporaryFiles(id)
        val target = storageFile(id)
        val temp = Files.createTempFile(baseDirectory, "${id.storageName}.", ".tmp")
        try {
            var output: DataOutputStream? = null
            try {
                val fileOutput = FileOutputStream(temp.toFile())
                output = DataOutputStream(BufferedOutputStream(fileOutput))
                output.writeInt(MAGIC)
                output.writeInt(FORMAT_VERSION)
                val idBytes = id.storageName.toByteArray(Charsets.UTF_8)
                output.writeInt(idBytes.size)
                output.write(idBytes)
                output.writeInt(encrypted.size)
                output.write(encrypted)
                output.flush()
                fileOutput.fd.sync()
            } finally {
                output?.close()
            }
            try {
                Files.move(
                    temp,
                    target,
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING
                )
            } catch (e: AtomicMoveNotSupportedException) {
                throw IOException("atomic credential replace is not supported")
            }
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    private fun readRecord(id: CredentialId, file: Path): Record {
        val size = Files.size(file)
        if (size !in 1..MAX_RECORD_BYTES) throw CorruptRecordException()
        DataInputStream(BufferedInputStream(Files.newInputStream(file, StandardOpenOption.READ))).use { input ->
            if (input.readInt() != MAGIC) throw CorruptRecordException()
            if (input.readInt() != FORMAT_VERSION) throw CorruptRecordException()
            val idLength = input.readInt()
            if (idLength !in 1..MAX_ID_BYTES) throw CorruptRecordException()
            val idBytes = ByteArray(idLength)
            input.readFully(idBytes)
            if (String(idBytes, Charsets.UTF_8) != id.storageName) throw CorruptRecordException()
            val encryptedLength = input.readInt()
            if (encryptedLength !in 1..MAX_ENCRYPTED_BYTES) throw CorruptRecordException()
            val encrypted = ByteArray(encryptedLength)
            input.readFully(encrypted)
            if (input.available() != 0) throw CorruptRecordException()
            return Record(encrypted)
        }
    }

    private fun protect(plaintext: ByteArray): ByteArray {
        val memory = if (plaintext.isEmpty()) null else Memory(plaintext.size.toLong()).also {
            it.write(0, plaintext, 0, plaintext.size)
        }
        val input = DATA_BLOB().apply {
            cbData = plaintext.size
            pbData = memory
        }
        val output = DATA_BLOB()
        try {
            val ok = Crypt32.INSTANCE.CryptProtectData(
                input,
                DESCRIPTION,
                null,
                null,
                null,
                WinCrypt.CRYPTPROTECT_UI_FORBIDDEN,
                output
            )
            if (!ok) throw DpapiException("CryptProtectData")
            return copyAndFree(output)
        } finally {
            if (memory != null) memory.setMemory(0, plaintext.size.toLong(), 0)
        }
    }

    private fun unprotect(encrypted: ByteArray): ByteArray {
        val memory = if (encrypted.isEmpty()) null else Memory(encrypted.size.toLong()).also {
            it.write(0, encrypted, 0, encrypted.size)
        }
        val input = DATA_BLOB().apply {
            cbData = encrypted.size
            pbData = memory
        }
        val output = DATA_BLOB()
        try {
            val ok = Crypt32.INSTANCE.CryptUnprotectData(
                input,
                null,
                null,
                null,
                null,
                0,
                output
            )
            if (!ok) throw DpapiException("CryptUnprotectData")
            return copyAndFree(output)
        } finally {
            if (memory != null) memory.setMemory(0, encrypted.size.toLong(), 0)
        }
    }

    private fun copyAndFree(output: DATA_BLOB): ByteArray {
        val pointer = output.pbData
        try {
            if (pointer == null || pointer == Pointer.NULL || output.cbData == 0) return ByteArray(0)
            return pointer.getByteArray(0, output.cbData)
        } finally {
            if (pointer != null && pointer != Pointer.NULL) {
                Kernel32Util.freeLocalMemory(pointer)
            }
        }
    }

    private fun failureFor(e: Exception): CredentialStoreResult.Failure = when (e) {
        is CorruptRecordException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_CORRUPTED, CredentialStoreStatus.CORRUPTED)
        is AccessDeniedException, is SecurityException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_ACCESS_DENIED, CredentialStoreStatus.UNAVAILABLE)
        is NoSuchFileException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_NOT_FOUND, CredentialStoreStatus.READY)
        is DpapiException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_UNAVAILABLE, CredentialStoreStatus.KEY_UNAVAILABLE)
        is IOException ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_IO_ERROR, CredentialStoreStatus.IO_ERROR)
        else ->
            CredentialStoreResult.Failure(SafeCode.STORAGE_IO_ERROR, CredentialStoreStatus.UNKNOWN)
    }

    private class DpapiException(api: String) : Exception("$api failed code=${Native.getLastError()}")

    private class CorruptRecordException : Exception()

    private class Record(val encrypted: ByteArray)

    companion object {
        const val FILE_EXTENSION = ".cred"
        private const val MAGIC = 0x4D465732 // MFW2
        private const val FORMAT_VERSION = 1
        private const val DESCRIPTION = "MusicFusion CredentialStore"
        private const val MAX_ID_BYTES = 64
        private const val MAX_ENCRYPTED_BYTES = 64 * 1024
        private const val MAX_RECORD_BYTES = MAX_ENCRYPTED_BYTES + 1024
        private val locks = java.util.concurrent.ConcurrentHashMap<CredentialId, Any>()

        fun defaultBaseDirectory(): Path {
            val localAppData = System.getenv("LOCALAPPDATA")
            val userRoot = if (!localAppData.isNullOrBlank()) {
                Path.of(localAppData)
            } else {
                Path.of(System.getProperty("user.home"), "AppData", "Local")
            }
            return userRoot.resolve("MusicFusion").resolve("credentials")
        }

        private fun lockFor(id: CredentialId): Any =
            locks.getOrPut(id) { Any() }
    }
}
