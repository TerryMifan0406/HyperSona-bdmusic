package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.attribute.AclEntry
import java.nio.file.attribute.AclEntryType
import java.nio.file.attribute.AclFileAttributeView
import java.util.Comparator
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WindowsAclTest {

    private lateinit var base: Path
    private lateinit var store: WindowsDpapiCredentialStore

    @BeforeTest
    fun setUp() {
        val localAppData = System.getenv("LOCALAPPDATA")
            ?: error("LOCALAPPDATA is required for ACL tests")
        base = Path.of(localAppData, "MusicFusion", "credentials", "phase2_1-acl-test")
        deleteTree(base)
        Files.createDirectories(base)
        store = WindowsDpapiCredentialStore(base)
    }

    @AfterTest
    fun tearDown() {
        deleteTree(base)
    }

    @Test
    fun p2W13_directoryAclExcludesOtherUsers() {
        assertTrue(store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")) is CredentialStoreResult.Success)
        assertNoOtherUserWrite(base)
    }

    @Test
    fun p2W14_fileAclExcludesOtherUsers() {
        val id = CredentialId.TEST_PRIMARY
        assertTrue(store.save(id, SecretValue.fromUtf8("TEST_COOKIE_DO_NOT_LOG_7f29")) is CredentialStoreResult.Success)
        val file = base.resolve("${id.storageName}.cred")
        assertTrue(Files.isRegularFile(file))
        assertNoOtherUserWrite(file)
    }

    @Test
    fun p2W15_directorySetupFailureFailsClosed() {
        val notDirectory = base.resolve("not-a-directory")
        notDirectory.writeText("not a directory")
        val brokenStore = WindowsDpapiCredentialStore(notDirectory)
        val result = brokenStore.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertTrue(result is CredentialStoreResult.Failure)
        assertEquals(SafeCode.STORAGE_IO_ERROR, (result as CredentialStoreResult.Failure).code)
    }

    @Test
    fun p2W16_fileSetupFailureFailsClosed() {
        val id = CredentialId.TEST_PRIMARY
        val target = base.resolve("${id.storageName}.cred")
        Files.createDirectory(target)
        val result = store.save(id, SecretValue.fromUtf8("TEST_COOKIE_DO_NOT_LOG_7f29"))
        assertTrue(result is CredentialStoreResult.Failure)
    }

    @Test
    fun p2W17_temporaryFileInheritsDirectoryPolicy() {
        val temp = Files.createTempFile(base, "acl-temp-", ".tmp")
        try {
            assertNoOtherUserWrite(temp)
        } finally {
            Files.deleteIfExists(temp)
        }
    }

    @Test
    fun p2W18_existingRecordReadsUnderAclPolicy() {
        val id = CredentialId.TEST_PRIMARY
        val original = SecretValue.fromUtf8("TEST_SESSION_ID_DO_NOT_LOG_9d18")
        assertTrue(store.save(id, original) is CredentialStoreResult.Success)
        assertNoOtherUserWrite(base)
        assertNoOtherUserWrite(base.resolve("${id.storageName}.cred"))
        val loaded = store.load(id)
        assertTrue(loaded is CredentialStoreResult.Success)
        assertEquals(original, (loaded as CredentialStoreResult.Success).value)
    }

    private fun assertNoOtherUserWrite(path: Path) {
        val view = Files.getFileAttributeView(path, AclFileAttributeView::class.java)
            ?: error("ACL view unavailable for $path")
        val disallowed = view.acl.filter { entry ->
            entry.type() == AclEntryType.ALLOW &&
                isOtherUserPrincipal(entry) &&
                entry.permissions().isNotEmpty()
        }
        assertTrue(disallowed.isEmpty(), "unexpected ACL entries for ${path.fileName}: $disallowed")
    }

    private fun isOtherUserPrincipal(entry: AclEntry): Boolean {
        val name = entry.principal().name.lowercase()
        return name.contains("everyone") ||
            name.contains("authenticated users") ||
            name.endsWith("\\users") ||
            name.contains("codexsandboxusers")
    }

    private fun deleteTree(path: Path) {
        if (!Files.exists(path)) return
        Files.walk(path).use { stream ->
            stream.sorted(Comparator.reverseOrder()).forEach { Files.deleteIfExists(it) }
        }
    }
}
