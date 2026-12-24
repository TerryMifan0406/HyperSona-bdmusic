package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthenticationMethod
import com.musicfusion.auth.AuthenticationResult
import com.musicfusion.auth.QrLoginSession
import com.musicfusion.core.security.AuthError
import com.musicfusion.network.NetworkFailureKind

/**
 * Coordinator step returned to the caller after one poll.
 */
sealed interface KugouQrLoginUpdate {
    data object WaitingForScan : KugouQrLoginUpdate

    data object ScannedWaitingConfirmation : KugouQrLoginUpdate

    class Confirmed(
        val facts: KugouQrCredentialFacts,
        val snapshot: KugouAccountSnapshot
    ) : KugouQrLoginUpdate

    data object Expired : KugouQrLoginUpdate

    class Failed(val error: AuthError) : KugouQrLoginUpdate

    class Network(val failure: NetworkFailureKind) : KugouQrLoginUpdate

    data object Closed : KugouQrLoginUpdate
}

/**
 * Wires the QR provider to the account service.
 *
 * A confirmed scan is persisted through the existing
 * [KugouCredentialManager]/[com.musicfusion.core.security.CredentialStore]
 * path. The resulting snapshot is deliberately not CONNECTED: the QR response
 * proves that Kugou's login server issued a token for a user id, and nothing
 * more. Login liveness, playback authorization and full CONNECTED still need a
 * server-confirmed account check through [KugouAccountVerifier].
 */
class KugouQrLoginCoordinator(
    private val provider: KugouQrAuthProvider,
    private val account: KugouAccountService
) {
    fun start(): AuthenticationResult =
        provider.startQrLogin(AuthenticationMethod.QR_CODE)

    fun poll(session: QrLoginSession): KugouQrLoginUpdate =
        when (val status = provider.pollStatus(session)) {
            KugouQrPollStatus.WaitingForScan -> KugouQrLoginUpdate.WaitingForScan
            KugouQrPollStatus.ScannedWaitingConfirmation ->
                KugouQrLoginUpdate.ScannedWaitingConfirmation
            is KugouQrPollStatus.Confirmed -> {
                val snapshot = account.acceptQrCredential(
                    sessionCookie = status.facts.sessionCookie,
                    maskedUserId = status.facts.maskedUserId,
                    avatarUrl = status.facts.avatarUrl,
                )
                KugouQrLoginUpdate.Confirmed(status.facts, snapshot)
            }
            KugouQrPollStatus.Expired -> KugouQrLoginUpdate.Expired
            is KugouQrPollStatus.Failed -> KugouQrLoginUpdate.Failed(status.error)
            is KugouQrPollStatus.Network -> KugouQrLoginUpdate.Network(status.failure)
            KugouQrPollStatus.Closed -> KugouQrLoginUpdate.Closed
        }

    fun cancel(session: QrLoginSession): AuthenticationResult =
        provider.cancelQrLogin(session)

    /** Server-confirmed account check; stays PROTOCOL_UNKNOWN by default. */
    suspend fun validate(): KugouAccountSnapshot = account.validate()
}
