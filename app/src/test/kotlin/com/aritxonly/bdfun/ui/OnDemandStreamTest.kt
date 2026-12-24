package com.aritxonly.bdfun.ui

import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnDemandStreamTest {
    @Test fun noFetchBeforeDemandAndConcurrentRequestsShareResult() = runBlocking {
        var calls = 0
        val stream = OnDemandStream(null) { calls++; yield(); "signed" }
        assertEquals(0, calls)
        val cast = async { stream.resolve() }
        val recovery = async { stream.resolve() }
        assertEquals("signed", cast.await())
        assertEquals("signed", recovery.await())
        assertEquals(1, calls)
    }

    @Test fun existingAddressSkipsNetworkAndFailuresCanRetry() = runBlocking {
        assertEquals("provided", OnDemandStream("provided") { error("unexpected request") }.resolve())
        var calls = 0
        val stream = OnDemandStream(null) { if (++calls == 1) null else "retry" }
        assertNull(stream.resolve())
        assertEquals("retry", stream.resolve())
    }
}
