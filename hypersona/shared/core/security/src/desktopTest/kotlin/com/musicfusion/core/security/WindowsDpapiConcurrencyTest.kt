package com.musicfusion.core.security

import java.nio.file.Files
import java.nio.file.Path
import java.util.Comparator
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindowsDpapiConcurrencyTest {

    private lateinit var base: Path
    private lateinit var store: WindowsDpapiCredentialStore

    @BeforeTest
    fun setUp() {
        base = Files.createTempDirectory("mf-p21-concurrency-")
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

    @Test(timeout = 30_000)
    fun p2C01_concurrentSaveSameId() {
        val results = runConcurrent(8) { index ->
            store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("value-$index"))
        }
        assertTrue(results.all { it is CredentialStoreResult.Success })
        assertTrue(store.load(CredentialId.TEST_PRIMARY) is CredentialStoreResult.Success)
    }

    @Test(timeout = 30_000)
    fun p2C02_concurrentLoadSameId() {
        val original = SecretValue.fromUtf8("load-value")
        assertTrue(store.save(CredentialId.TEST_PRIMARY, original) is CredentialStoreResult.Success)
        val results = runConcurrent(8) { store.load(CredentialId.TEST_PRIMARY) }
        assertTrue(results.all { it is CredentialStoreResult.Success })
        assertTrue(
            results.all {
                (it as CredentialStoreResult.Success).value == original
            }
        )
    }

    @Test(timeout = 30_000)
    fun p2C03_saveAndLoadConcurrent() {
        assertTrue(store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("initial")) is CredentialStoreResult.Success)
        val failures = ConcurrentLinkedQueue<String>()
        val threads = (1..4).map { writer ->
            Thread {
                repeat(25) { i ->
                    val result = if (writer % 2 == 0) {
                        store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("writer-$writer-$i"))
                    } else {
                        store.load(CredentialId.TEST_PRIMARY)
                    }
                    if (result is CredentialStoreResult.Failure && result.code != com.musicfusion.core.model.SafeCode.STORAGE_NOT_FOUND) {
                        failures += result.safeString()
                    }
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(20_000) }
        assertTrue(threads.none { it.isAlive })
        assertTrue(failures.isEmpty(), failures.joinToString())
        assertTrue(store.load(CredentialId.TEST_PRIMARY) is CredentialStoreResult.Success)
    }

    @Test(timeout = 30_000)
    fun p2C04_saveAndDeleteConcurrent() {
        assertTrue(store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("initial")) is CredentialStoreResult.Success)
        val failures = ConcurrentLinkedQueue<String>()
        val threads = (1..4).map { worker ->
            Thread {
                repeat(20) { i ->
                    val result = if (worker % 2 == 0) {
                        store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("save-$worker-$i"))
                    } else {
                        store.delete(CredentialId.TEST_PRIMARY)
                    }
                    if (result is CredentialStoreResult.Failure) {
                        failures += result.safeString()
                    }
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(20_000) }
        assertTrue(threads.none { it.isAlive })
        assertTrue(failures.isEmpty(), failures.joinToString())
        assertTrue(store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("final")) is CredentialStoreResult.Success)
        assertTrue(store.load(CredentialId.TEST_PRIMARY) is CredentialStoreResult.Success)
    }

    @Test(timeout = 30_000)
    fun p2C05_differentIdsConcurrent() {
        val results = runConcurrent(8) { index ->
            val id = if (index % 2 == 0) CredentialId.TEST_PRIMARY else CredentialId.TEST_SECONDARY
            store.save(id, SecretValue.fromUtf8("value-$index"))
        }
        assertTrue(results.all { it is CredentialStoreResult.Success })
        assertTrue(store.load(CredentialId.TEST_PRIMARY) is CredentialStoreResult.Success)
        assertTrue(store.load(CredentialId.TEST_SECONDARY) is CredentialStoreResult.Success)
    }

    @Test(timeout = 30_000)
    fun p2C06_lockReleasedAfterFailure() {
        val id = CredentialId.TEST_CORRUPT
        assertTrue(store.save(id, SecretValue.fromUtf8("initial")) is CredentialStoreResult.Success)
        base.resolve("${id.storageName}.cred").writeText("corrupt")
        assertTrue(store.load(id) is CredentialStoreResult.Failure)
        assertTrue(store.save(id, SecretValue.fromUtf8("after-failure")) is CredentialStoreResult.Success)
        assertTrue(store.load(id) is CredentialStoreResult.Success)
    }

    @Test(timeout = 30_000)
    fun p2C07_recordsRemainCompleteDuringConcurrentWrites() {
        val results = runConcurrent(6) { index ->
            store.save(CredentialId.TEST_PRIMARY, SecretValue.fromUtf8("complete-$index"))
        }
        assertTrue(results.all { it is CredentialStoreResult.Success })
        repeat(20) {
            val loaded = store.load(CredentialId.TEST_PRIMARY)
            assertTrue(loaded is CredentialStoreResult.Success)
        }
    }

    @Test(timeout = 30_000)
    fun p2C08_highConcurrencyStability() {
        val failures = ConcurrentLinkedQueue<String>()
        val threads = (1..8).map { worker ->
            Thread {
                repeat(20) { i ->
                    val id = if ((worker + i) % 2 == 0) CredentialId.TEST_PRIMARY else CredentialId.TEST_SECONDARY
                    val result = store.save(id, SecretValue.fromUtf8("high-$worker-$i"))
                    if (result is CredentialStoreResult.Failure) failures += result.safeString()
                    val loaded = store.load(id)
                    if (loaded is CredentialStoreResult.Failure) failures += loaded.safeString()
                }
            }
        }
        threads.forEach { it.start() }
        threads.forEach { it.join(25_000) }
        assertTrue(threads.none { it.isAlive })
        assertTrue(failures.isEmpty(), failures.joinToString())
    }

    private fun <T> runConcurrent(count: Int, action: (Int) -> T): List<T> {
        val results = ConcurrentLinkedQueue<T>()
        val start = CountDownLatch(1)
        val threads = (1..count).map { index ->
            Thread {
                start.await(5, TimeUnit.SECONDS)
                results += action(index)
            }
        }
        threads.forEach { it.start() }
        start.countDown()
        threads.forEach { it.join(20_000) }
        assertTrue(threads.none { it.isAlive })
        assertEquals(count, results.size)
        return results.toList()
    }
}
