package com.musicfusion.core.logging

import com.musicfusion.core.model.SafeCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SafeLogEventTest {

    @Test
    fun m06T04_numericRangesAreValidated() {
        SafeLogEvent(code = SafeCode.OK, httpStatus = 100, durationMs = 0)
        SafeLogEvent(code = SafeCode.OK, httpStatus = 599, durationMs = 1)
        assertFailsWith<IllegalArgumentException> { SafeLogEvent(SafeCode.OK, httpStatus = 99) }
        assertFailsWith<IllegalArgumentException> { SafeLogEvent(SafeCode.OK, httpStatus = 600) }
        assertFailsWith<IllegalArgumentException> { SafeLogEvent(SafeCode.OK, durationMs = -1) }
    }

    @Test
    fun m06T05_safeStringHasOnlyWhitelistedFields() {
        val event = SafeLogEvent(
            code = SafeCode.AUTH_DENIED,
            operation = SafeLogOperation.AUTH_LOGIN,
            outcome = SafeLogOutcome.FAILURE,
            platform = SafePlatform.WINDOWS,
            httpStatus = 401,
            durationMs = 42,
            detail = SafeLogDetail.DENIED
        )
        val rendered = event.safeString()
        assertEquals(
            "code=AUTH_DENIED operation=AUTH_LOGIN outcome=FAILURE platform=WINDOWS " +
                "httpStatus=401 durationMs=42 detail=DENIED",
            rendered
        )
        assertEquals(rendered, event.toString())
        assertFalse(rendered.contains("TEST_COOKIE_DO_NOT_LOG_7f29"))
        assertFalse(rendered.contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(rendered.contains("user", ignoreCase = true))
        assertFalse(rendered.contains("musicid", ignoreCase = true))
        assertFalse(rendered.contains("loginType", ignoreCase = true))
        assertFalse(rendered.contains("expiry", ignoreCase = true))
    }

    @Test
    fun m06T08_m06T10_loggerRendersOnlySafeOutput() {
        val logger = InMemorySafeLogger()
        logger.log(
            SafeLogEvent(
                code = SafeCode.STORAGE_CORRUPTED,
                operation = SafeLogOperation.STORAGE_READ,
                outcome = SafeLogOutcome.FAILURE,
                platform = SafePlatform.ANDROID,
                detail = SafeLogDetail.CORRUPTED
            )
        )
        val rendered = logger.rendered()
        assertEquals(1, logger.events().size)
        assertTrue(rendered.contains("code=STORAGE_CORRUPTED"))
        assertFalse(rendered.contains("TEST_QR_CONTENT_DO_NOT_LOG_4a62"))
        assertFalse(rendered.contains("TEST_SESSION_ID_DO_NOT_LOG_9d18"))
    }

    @Test
    fun m06T09_throwableMessageCannotEnterEvent() {
        val throwable = IllegalStateException("TEST_SESSION_ID_DO_NOT_LOG_9d18")
        val logger = InMemorySafeLogger()
        logger.log(SafeLogEvent(SafeCode.INTERNAL_ERROR, detail = SafeLogDetail.INTERNAL))
        assertFalse(logger.rendered().contains(throwable.message.orEmpty()))
    }
}
