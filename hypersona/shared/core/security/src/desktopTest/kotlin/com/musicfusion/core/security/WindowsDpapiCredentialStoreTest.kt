package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode
import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WindowsDpapiCredentialStoreTest {

    private lateinit var base: Path
    private lateinit var store: WindowsDpapiCredentialStore

    @BeforeTest
    fun setUp() {
        base = Files.createTempDirectory("mf-p2-windows-")
        store = WindowsDpapiCredentialStore(base)
    }

    @AfterTest
    fun tearDown() {
        if (Files.exists(base)) {
            Files.walk(base).use { stream ->
                stream.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
            }
        }
    }

    @Test
    fun p2W01_dpapiSaveCreatesEncryptedRecord() {
        val id = CredentialId.TEST_PRIMARY
        assertTrue(store.save(id, SecretValue.fromUtf8(TEST_TOKEN)) is CredentialStoreResult.Success)
        val file = base.resolve("${id.storageName}.cred")
        assertTrue(Files.isRegularFile(file))
        assertFalse(String(file.readBytes(), Charsets.UTF_8).contains(TEST_TOKEN))
        assertTrue(store.contains(id))
    }

    @Test
    fun p2W02_dpapiLoadRestoresCredential() {
        val id = CredentialId.TEST_PRIMARY
        val original = SecretValue.fromUtf8(TEST_COOKIE)
        assertTrue(store.save(id, original) is CredentialStoreResult.Success)
        val loaded = store.load(id)
        assertTrue(loaded is CredentialStoreResult.Success)
        assertEquals(original, (loaded as CredentialStoreResult.Success).value)
    }

    @Test
    fun p2W03_separateProcessesRestoreCredential() {
        val saveOutput = runProbe("save")
        assertTrue(saveOutput.contains("probeSaveOk=true"), saveOutput)
        assertFalse(saveOutput.contains(TEST_TOKEN), saveOutput)
        val loadOutput = runProbe("load")
        assertTrue(loadOutput.contains("probeLoadOk=true"), loadOutput)
        assertFalse(loadOutput.contains(TEST_TOKEN), loadOutput)
    }

    @Test
    fun p2W04_deleteRemovesCredential() {
        val id = CredentialId.TEST_PRIMARY
        assertTrue(store.save(id, SecretValue.fromUtf8(TEST_TOKEN)) is CredentialStoreResult.Success)
        assertTrue(store.delete(id) is CredentialStoreResult.Success)
        assertFalse(store.contains(id))
        val missing = store.load(id)
        assertTrue(missing is CredentialStoreResult.Failure)
        assertEquals(SafeCode.STORAGE_NOT_FOUND, (missing as CredentialStoreResult.Failure).code)
    }

    @Test
    fun p2W05_tamperedCiphertextFailsClosed() {
        val id = CredentialId.TEST_CORRUPT
        assertTrue(store.save(id, SecretValue.fromUtf8(TEST_TOKEN)) is CredentialStoreResult.Success)
        val file = base.resolve("${id.storageName}.cred")
        val bytes = file.readBytes()
        bytes[bytes.size - 1] = (bytes[bytes.size - 1].toInt() xor 0x01).toByte()
        file.writeBytes(bytes)
        val result = store.load(id)
        assertTrue(result is CredentialStoreResult.Failure)
    }

    @Test
    fun p2W06_truncatedAndEmptyRecordsFailClosed() {
        val id = CredentialId.TEST_CORRUPT
        assertTrue(store.save(id, SecretValue.fromUtf8(TEST_COOKIE)) is CredentialStoreResult.Success)
        val file = base.resolve("${id.storageName}.cred")
        val original = file.readBytes()
        file.writeBytes(original.copyOf(original.size / 2))
        assertTrue(store.load(id) is CredentialStoreResult.Failure)
        file.writeBytes(ByteArray(0))
        assertTrue(store.load(id) is CredentialStoreResult.Failure)
    }

    @Test
    fun p2W07_repeatedNativeCallsDoNotFail() {
        repeat(50) {
            val id = CredentialId.TEST_PRIMARY
            assertTrue(store.save(id, SecretValue.fromUtf8(TEST_TOKEN)) is CredentialStoreResult.Success)
            assertTrue(store.load(id) is CredentialStoreResult.Success)
        }
    }

    @Test
    fun p2W08_defaultDirectoryIsUserLocalAndNotTemp() {
        val defaultDirectory = WindowsDpapiCredentialStore.defaultBaseDirectory()
        val localAppData = System.getenv("LOCALAPPDATA")
        if (!localAppData.isNullOrBlank()) {
            assertTrue(defaultDirectory.toString().startsWith(localAppData, ignoreCase = true))
        }
        assertFalse(defaultDirectory.toString().contains("Temp", ignoreCase = true))
        val owner = Files.getOwner(base).name
        assertTrue(owner.contains(System.getProperty("user.name"), ignoreCase = true), owner)
    }

    @Test
    fun p2W09_temporaryFilesAreCleaned() {
        val id = CredentialId.TEST_PRIMARY
        val stale = base.resolve("${id.storageName}.stale.tmp")
        stale.writeBytes(byteArrayOf(1, 2, 3))
        assertTrue(store.save(id, SecretValue.fromUtf8(TEST_TOKEN)) is CredentialStoreResult.Success)
        assertFalse(Files.exists(stale))
        val temps = Files.list(base).use { stream ->
            stream.filter { it.fileName.toString().endsWith(".tmp") }.count()
        }
        assertEquals(0L, temps)
    }

    @Test
    fun p2W10_noPlaintextLogsOrToStringLeak() {
        val record = CredentialRecord(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8(TEST_TOKEN))
        assertFalse(record.toString().contains(TEST_TOKEN))
        assertFalse(record.safeString().contains(TEST_TOKEN))
        assertFalse(SecretValue.fromUtf8(TEST_SESSION).toString().contains(TEST_SESSION))
    }

    @Test
    fun p2W11_multipleCredentialsRemainIsolated() {
        val first = SecretValue.fromUtf8(TEST_COOKIE)
        val second = SecretValue.fromUtf8(TEST_TOKEN)
        assertTrue(store.save(CredentialId.TEST_PRIMARY, first) is CredentialStoreResult.Success)
        assertTrue(store.save(CredentialId.TEST_SECONDARY, second) is CredentialStoreResult.Success)
        assertEquals(first, (store.load(CredentialId.TEST_PRIMARY) as CredentialStoreResult.Success).value)
        assertEquals(second, (store.load(CredentialId.TEST_SECONDARY) as CredentialStoreResult.Success).value)
        store.delete(CredentialId.TEST_PRIMARY)
        assertFalse(store.contains(CredentialId.TEST_PRIMARY))
        assertTrue(store.contains(CredentialId.TEST_SECONDARY))
    }

    @Test
    fun p2W12_atomicReplaceAndStaleTempRecovery() {
        val id = CredentialId.TEST_PRIMARY
        val stale = base.resolve("${id.storageName}.dead.tmp")
        stale.writeBytes(byteArrayOf(9, 9, 9))
        assertTrue(store.save(id, SecretValue.fromUtf8(TEST_QR)) is CredentialStoreResult.Success)
        assertFalse(Files.exists(stale))
        assertTrue(store.save(id, SecretValue.fromUtf8(TEST_TOKEN)) is CredentialStoreResult.Success)
        assertEquals(SecretValue.fromUtf8(TEST_TOKEN), (store.load(id) as CredentialStoreResult.Success).value)
    }

    private fun runProbe(stage: String): String {
        val java = Path.of(System.getProperty("java.home"), "bin", "java.exe").toString()
        val classpath = System.getProperty("java.class.path")
        val process = ProcessBuilder(
            java,
            "-cp",
            classpath,
            WindowsDpapiRestartProbe::class.java.name,
            stage,
            base.toString()
        ).redirectErrorStream(true).start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        val exit = process.waitFor()
        assertEquals(0, exit, output)
        return output
    }

    private companion object {
        const val TEST_COOKIE = "TEST_COOKIE_DO_NOT_LOG_7f29"
        const val TEST_TOKEN = "TEST_TOKEN_DO_NOT_LOG_8c31"
        const val TEST_QR = "TEST_QR_CONTENT_DO_NOT_LOG_4a62"
        const val TEST_SESSION = "TEST_SESSION_ID_DO_NOT_LOG_9d18"
    }
}

/**
 * Test-only process probe. It prints booleans, never the test credential.
 */
object WindowsDpapiRestartProbe {
    @JvmStatic
    fun main(args: Array<String>) {
        val stage = args.getOrNull(0) ?: error("stage required")
        val base = Path.of(args.getOrNull(1) ?: error("base directory required"))
        val store = WindowsDpapiCredentialStore(base)
        val id = CredentialId.TEST_RESTART
        val token = SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")
        when (stage) {
            "save" -> {
                val result = store.save(id, token)
                println("probeSaveOk=${result is CredentialStoreResult.Success}")
            }
            "load" -> {
                val result = store.load(id)
                val ok = result is CredentialStoreResult.Success && result.value == token
                println("probeLoadOk=$ok")
                store.delete(id)
            }
            else -> error("unknown stage")
        }
    }
}
