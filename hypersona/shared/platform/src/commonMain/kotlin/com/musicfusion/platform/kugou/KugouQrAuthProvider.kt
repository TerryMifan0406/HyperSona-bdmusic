package com.musicfusion.platform.kugou

import com.musicfusion.auth.AuthProvider
import com.musicfusion.auth.AuthenticationMethod
import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.auth.AuthenticationResult
import com.musicfusion.auth.AuthenticationState
import com.musicfusion.auth.AuthenticationStatus
import com.musicfusion.auth.QrEncoder
import com.musicfusion.auth.QrEncoders
import com.musicfusion.auth.QrLoginSession
import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.AuthError
import com.musicfusion.core.security.AuthUserMessage
import com.musicfusion.core.security.SecretValue
import com.musicfusion.network.HttpRequest
import com.musicfusion.network.HttpResponse
import com.musicfusion.network.HttpTransport
import com.musicfusion.network.HttpUrl
import com.musicfusion.network.NetworkClient
import com.musicfusion.network.NetworkFailureKind
import com.musicfusion.network.NetworkResult

/**
 * Result of one poll, typed for the QR coordinator/UI.
 *
 * [Network] is transient and retryable: the session stays alive. [Failed] and
 * [Expired] are terminal and the session is already closed.
 */
sealed interface KugouQrPollStatus {
    data object WaitingForScan : KugouQrPollStatus

    data object ScannedWaitingConfirmation : KugouQrPollStatus

    class Confirmed(val facts: KugouQrCredentialFacts) : KugouQrPollStatus

    data object Expired : KugouQrPollStatus

    class Failed(val error: AuthError) : KugouQrPollStatus

    class Network(val failure: NetworkFailureKind) : KugouQrPollStatus

    data object Closed : KugouQrPollStatus
}

/**
 * Kugou QR login provider (md3Music-style device-side QR flow).
 *
 * Flow: GET /v2/qrcode -> session key + display payload, then poll
 * GET /v2/get_userinfo_qrcode until 0/1/2/4. Only HTTPS is possible because
 * every URL is built through [HttpUrl.https]; there is no HTTP fallback.
 *
 * Boundaries:
 * - the session key never leaves this class except as a [SecretValue] inside
 *   [QrLoginSession], and it is held here only to build the poll query;
 * - status 4 yields facts only. It does not set playback authorization and it
 *   does not produce CONNECTED: that is [KugouAccountService]'s decision and it
 *   still requires a server-confirmed account check;
 * - a transient network error never terminates the session.
 *
 * Call [startQrLogin]/[pollStatus] off the UI thread: [HttpTransport.execute] is
 * blocking.
 */
class KugouQrAuthProvider(
    transport: HttpTransport,
    private val identity: KugouQrClientIdentity = KugouQrClientIdentity.DOCUMENTED,
    private val encoder: QrEncoder = QrEncoders.Unavailable,
    private val clock: KugouClock = SystemKugouClock,
    private val sessionTtlMillis: Long = DEFAULT_SESSION_TTL_MILLIS
) : AuthProvider(AuthenticationProvider.KUGOU) {

    private val client = NetworkClient(transport, MAX_RESPONSE_BYTES)

    /**
     * Session material is kept per session object, not inside the session, so
     * the shared model stays free of a raw key string. Entries are removed as
     * soon as a session is terminal, expired or silently dropped.
     */
    private val sessions = LinkedHashMap<QrLoginSession, SessionMaterial>()

    private class SessionMaterial(
        val sessionKey: String,
        val createdAtEpochMillis: Long
    )

    override fun startQrLogin(method: AuthenticationMethod): AuthenticationResult {
        if (method != AuthenticationMethod.QR_CODE) return AuthenticationResult.NotSupported
        val url = HttpUrl.https(
            KugouQrWire.HOST,
            KugouQrWire.CREATE_PATH,
            KugouQrRequests.create(identity, clock.nowEpochMillis() / 1000L)
        )
        return when (val executed = execute(HttpRequest.get(url))) {
            is NetworkResult.Failure -> AuthenticationResult.Failure(
                AuthError(executed.code, AuthUserMessage.NETWORK_ERROR),
                networkStatus(executed)
            )
            is NetworkResult.Success -> handleCreate(executed.value.bodyBytes().decodeToString())
        }
    }

    override fun pollQrLoginWithSessionId(
        sessionId: SecretValue,
        session: QrLoginSession
    ): AuthenticationResult = when (val status = pollStatus(session)) {
        KugouQrPollStatus.WaitingForScan ->
            AuthenticationResult.Pending(AuthenticationState.QR_WAITING_FOR_SCAN)
        KugouQrPollStatus.ScannedWaitingConfirmation ->
            AuthenticationResult.Pending(AuthenticationState.QR_SCANNED_WAITING_CONFIRMATION)
        is KugouQrPollStatus.Confirmed ->
            AuthenticationResult.Success(status.facts.credential(clock.nowEpochMillis()))
        KugouQrPollStatus.Expired -> AuthenticationResult.Failure(
            AuthError(SafeCode.AUTH_QR_EXPIRED, AuthUserMessage.GENERIC),
            AuthenticationStatus.EXPIRED
        )
        is KugouQrPollStatus.Failed ->
            AuthenticationResult.Failure(status.error, AuthenticationStatus.FAILURE)
        // Transient network failure: keep the caller polling the same session.
        is KugouQrPollStatus.Network -> AuthenticationResult.Pending(session.state)
        KugouQrPollStatus.Closed -> AuthenticationResult.Failure(
            AuthError(SafeCode.AUTH_QR_EXPIRED, AuthUserMessage.GENERIC),
            AuthenticationStatus.EXPIRED
        )
    }

    /**
     * Single poll step with explicit status. The only network call allowed for
     * an active session.
     */
    fun pollStatus(session: QrLoginSession): KugouQrPollStatus {
        if (session.isTerminal() || session.isCleared()) {
            release(session)
            return KugouQrPollStatus.Closed
        }
        val material = sessions[session] ?: return KugouQrPollStatus.Closed
        val now = clock.nowEpochMillis()
        if (session.isExpired(now)) {
            expireQrSession(session)
            release(session)
            return KugouQrPollStatus.Expired
        }
        val url = HttpUrl.https(
            KugouQrWire.HOST,
            KugouQrWire.POLL_PATH,
            KugouQrRequests.poll(identity, material.sessionKey, clock.nowEpochMillis() / 1000L)
        )
        val executed = execute(HttpRequest.get(url))
        if (executed is NetworkResult.Failure) {
            if (executed.kind == NetworkFailureKind.CANCELLED) {
                cancelQrLogin(session)
                return KugouQrPollStatus.Closed
            }
            return KugouQrPollStatus.Network(executed.kind)
        }
        val body = (executed as NetworkResult.Success).value.bodyBytes().decodeToString()
        return when (val parsed = KugouQrResponseParser.parsePoll(body)) {
            KugouQrPollResponse.WaitingScan -> KugouQrPollStatus.WaitingForScan
            KugouQrPollResponse.ScannedWaitingConfirmation -> {
                markQrScanned(session)
                KugouQrPollStatus.ScannedWaitingConfirmation
            }
            is KugouQrPollResponse.Confirmed -> confirm(session, parsed)
            KugouQrPollResponse.Expired -> {
                expireQrSession(session)
                release(session)
                KugouQrPollStatus.Expired
            }
            is KugouQrPollResponse.Rejected -> {
                failQrSession(session)
                release(session)
                KugouQrPollStatus.Failed(AuthError(SafeCode.AUTH_DENIED, AuthUserMessage.GENERIC))
            }
            is KugouQrPollResponse.Malformed -> {
                failQrSession(session)
                release(session)
                KugouQrPollStatus.Failed(AuthError(SafeCode.INTERNAL_ERROR, AuthUserMessage.GENERIC))
            }
        }
    }

    override fun cancelQrLogin(session: QrLoginSession): AuthenticationResult {
        release(session)
        return super.cancelQrLogin(session)
    }

    override fun logout(): AuthenticationResult {
        for (session in sessions.keys.toList()) {
            cancelQrLogin(session)
        }
        sessions.clear()
        return AuthenticationResult.LoggedOut
    }

    private fun handleCreate(body: String): AuthenticationResult =
        when (val parsed = KugouQrResponseParser.parseCreate(body)) {
            is KugouQrCreateResponse.Created -> {
                val now = clock.nowEpochMillis()
                val ttl = parsed.expiresInSeconds
                    ?.toLong()
                    ?.times(1000L)
                    ?.coerceIn(MIN_SESSION_TTL_MILLIS, MAX_SESSION_TTL_MILLIS)
                    ?: sessionTtlMillis
                val session = openQrSession(
                    sessionId = SecretValue.fromUtf8(parsed.sessionKey),
                    qrContent = SecretValue.fromUtf8(
                        KugouQrRequests.qrContent(parsed.sessionKey)
                    ),
                    createdAtEpochMillis = now,
                    expiresAtEpochMillis = now + ttl,
                    encoder = encoder
                )
                pruneSessions(now)
                sessions[session] = SessionMaterial(parsed.sessionKey, now)
                AuthenticationResult.QrSessionStarted(session)
            }
            is KugouQrCreateResponse.Rejected -> AuthenticationResult.Failure(
                AuthError(SafeCode.AUTH_DENIED, AuthUserMessage.GENERIC)
            )
            is KugouQrCreateResponse.Malformed -> AuthenticationResult.Failure(
                AuthError(SafeCode.INTERNAL_ERROR, AuthUserMessage.GENERIC)
            )
        }

    private fun confirm(
        session: QrLoginSession,
        parsed: KugouQrPollResponse.Confirmed
    ): KugouQrPollStatus {
        // A fast scan can jump straight from 1 to 4; the state machine only
        // allows completion after the scanned state.
        if (session.state == AuthenticationState.QR_WAITING_FOR_SCAN) {
            markQrScanned(session)
        }
        val facts = KugouQrCredentialFacts(
            token = SecretValue.fromUtf8(parsed.token),
            userId = SecretValue.fromUtf8(parsed.userId),
            hasVipToken = !parsed.vipToken.isNullOrBlank(),
            vipToken = parsed.vipToken?.let(SecretValue::fromUtf8),
            vipType = parsed.vipType,
            appId = identity.appId,
            maskedUserId = maskUserId(parsed.userId),
            avatarUrl = parsed.avatarUrl,
            sessionCookie = buildSessionCookie(
                token = parsed.token,
                userId = parsed.userId,
                vipToken = parsed.vipToken,
                vipType = parsed.vipType,
            )
        )
        completeQrLogin(session, facts.credential(clock.nowEpochMillis()))
        release(session)
        return KugouQrPollStatus.Confirmed(facts)
    }


    private fun execute(request: HttpRequest): NetworkResult<HttpResponse> =
        try {
            client.execute(request)
        } catch (_: Exception) {
            NetworkResult.Failure(SafeCode.INTERNAL_ERROR, NetworkFailureKind.UNKNOWN)
        }

    private fun networkStatus(failure: NetworkResult.Failure): AuthenticationStatus =
        if (failure.kind == NetworkFailureKind.CANCELLED) {
            AuthenticationStatus.CANCELLED
        } else {
            AuthenticationStatus.FAILURE
        }

    private fun release(session: QrLoginSession) {
        sessions.remove(session)
    }

    private fun pruneSessions(nowEpochMillis: Long) {
        val stale = sessions.entries
            .filter { (session, material) ->
                session.isTerminal() ||
                    session.isCleared() ||
                    nowEpochMillis - material.createdAtEpochMillis > MAX_RETENTION_MILLIS
            }
            .map { it.key }
        stale.forEach { sessions.remove(it) }
    }

    private companion object {
        const val MAX_RESPONSE_BYTES = 256 * 1024
        const val DEFAULT_SESSION_TTL_MILLIS = 180_000L
        const val MIN_SESSION_TTL_MILLIS = 30_000L
        const val MAX_SESSION_TTL_MILLIS = 900_000L
        const val MAX_RETENTION_MILLIS = 3_600_000L

        /** Never stores the raw id; only enough to recognise the account. */
        fun maskUserId(userId: String): String =
            if (userId.length <= 6) "***" else userId.take(2) + "***" + userId.takeLast(2)

        /**
         * Canonical persisted form. Both values are already restricted to
         * [KugouQrWire.isSafeValue], so no ';' or '=' can be injected here.
         */
        fun buildSessionCookie(
            token: String,
            userId: String,
            vipToken: String?,
            vipType: Int?,
        ): String = buildString {
            append("token=").append(token)
            append("; userid=").append(userId)
            if (!vipToken.isNullOrBlank()) {
                append("; vip_token=").append(vipToken)
            }
            if (vipType != null && vipType > 0) {
                append("; vip_type=").append(vipType)
            }
        }
    }
}
