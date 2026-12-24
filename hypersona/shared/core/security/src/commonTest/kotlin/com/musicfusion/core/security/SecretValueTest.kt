package com.musicfusion.core.security

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SecretValueTest {

    @Test
    fun m06T01_toStringAndSafeStringAreRedacted() {
        val secret = SecretValue.fromUtf8("TEST_TOKEN_DO_NOT_LOG_8c31")
        assertEquals("SecretValue(redacted)", secret.toString())
        assertEquals("SecretValue(redacted)", secret.safeString())
        assertFalse(secret.toString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(secret.safeString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
    }

    @Test
    fun m06T02_unauthorizedRevealIsBlocked() {
        SecretRevealPolicy.resetForTest()
        val secret = SecretValue.fromUtf8("TEST_COOKIE_DO_NOT_LOG_7f29")
        assertFailsWith<SecretAccessDeniedException> {
            secret.reveal(RevealPurpose.AUTH_PROVIDER_REQUEST)
        }
        assertFailsWith<SecretAccessDeniedException> {
            secret.reveal(RevealPurpose.SECURE_STORAGE_WRITE)
        }
    }

    @Test
    fun authorizedTestRevealReturnsCopy() {
        SecretRevealPolicy.resetForTest()
        SecretRevealPolicy.allow(RevealPurpose.TEST_ONLY)
        val secret = SecretValue.fromUtf8("TEST_QR_CONTENT_DO_NOT_LOG_4a62")
        val revealed = secret.reveal(RevealPurpose.TEST_ONLY)
        assertContentEquals("TEST_QR_CONTENT_DO_NOT_LOG_4a62".toByteArray(), revealed)
        revealed.fill(0)
        assertContentEquals(
            "TEST_QR_CONTENT_DO_NOT_LOG_4a62".toByteArray(),
            secret.reveal(RevealPurpose.TEST_ONLY)
        )
    }

    @Test
    fun clearMarksSecretAndBlocksReveal() {
        SecretRevealPolicy.resetForTest()
        SecretRevealPolicy.allow(RevealPurpose.TEST_ONLY)
        val secret = SecretValue.fromBytes(byteArrayOf(1, 2, 3))
        assertFalse(secret.isCleared())
        secret.clear()
        assertTrue(secret.isCleared())
        assertFailsWith<SecretAccessDeniedException> {
            secret.reveal(RevealPurpose.TEST_ONLY)
        }
    }

    @Test
    fun emptyAndCopiedInputsAreHandled() {
        SecretRevealPolicy.resetForTest()
        SecretRevealPolicy.allow(RevealPurpose.TEST_ONLY)
        val source = "TEST_SESSION_ID_DO_NOT_LOG_9d18".toByteArray()
        val secret = SecretValue.fromBytes(source)
        source.fill(0)
        assertContentEquals(
            "TEST_SESSION_ID_DO_NOT_LOG_9d18".toByteArray(),
            secret.reveal(RevealPurpose.TEST_ONLY)
        )
        val empty = SecretValue.fromBytes(ByteArray(0))
        assertContentEquals(ByteArray(0), empty.reveal(RevealPurpose.TEST_ONLY))
    }
}
