package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthenticationResult
import com.musicfusion.network.createPlatformHttpTransport
import kotlin.test.Test

/** Env-gated: exercises the real KugouQrAuthProvider (not the raw builders). */
class KugouProviderPathProbeTest {

    @Test
    fun providerStartAgainstRealHost() {
        if (System.getenv("KUGOU_QR_PROBE") != "1") return
        val provider = KugouQrAuthProvider(createPlatformHttpTransport())
        val result = try {
            provider.startQrLogin()
        } catch (t: Throwable) {
            println("PROBE2 threw=${t::class.simpleName}")
            return
        }
        when (result) {
            is AuthenticationResult.QrSessionStarted -> println(
                "PROBE2 start=ok sessionExpiresAt=${result.session.expiresAtEpochMillis}"
            )
            is AuthenticationResult.Failure -> println("PROBE2 start=failure code=${result.error.code} status=${result.status}")
            else -> println("PROBE2 start=other ${result.status}")
        }
    }
}