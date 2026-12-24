package com.musicfusion.network

enum class HttpMethod {
    GET,
    POST
}

class HttpUrl private constructor(
    val scheme: String,
    val host: String,
    val path: String,
    private val query: List<Pair<String, String>>
) {
    val isSecure: Boolean get() = scheme == "https"

    /** Never logs query values. */
    fun safeString(): String = "$scheme://$host$path"

    /**
     * Query parameter names only. Values may be credential material and are
     * deliberately not exposed; tests assert structure, not secrets.
     */
    fun queryNames(): List<String> = query.map { it.first }

    internal fun externalForm(): String {
        if (query.isEmpty()) return safeString()
        return safeString() + "?" + query.joinToString("&") { "${percentEncode(it.first)}=${percentEncode(it.second)}" }
    }

    override fun toString(): String = safeString()

    companion object {
        fun https(
            host: String,
            path: String,
            query: List<Pair<String, String>> = emptyList()
        ): HttpUrl {
            require(host.matches(Regex("[A-Za-z0-9.-]+"))) { "invalid host" }
            require(path.startsWith("/")) { "path must start with /" }
            require(path.none { it == '\r' || it == '\n' }) { "invalid path" }
            require(query.all { it.first.isNotBlank() && it.first.none { c -> c == '\r' || c == '\n' } }) {
                "invalid query name"
            }
            return HttpUrl("https", host, path, query)
        }

        private fun percentEncode(value: String): String {
            val bytes = value.encodeToByteArray()
            val out = StringBuilder()
            for (byte in bytes) {
                val code = byte.toInt() and 0xFF
                val char = code.toChar()
                if (char.isLetterOrDigit() || char in "-._~") {
                    out.append(char)
                } else {
                    out.append('%')
                    out.append(HEX[code ushr 4])
                    out.append(HEX[code and 0x0F])
                }
            }
            return out.toString()
        }

        private const val HEX = "0123456789ABCDEF"
    }
}

class HttpHeader internal constructor(
    val name: String,
    internal val value: String
) {
    init {
        require(name.isNotBlank() && name.none { it == '\r' || it == '\n' || it == ':' }) { "invalid header name" }
        require(value.none { it == '\r' || it == '\n' }) { "invalid header value" }
    }

    val isSensitive: Boolean
        get() = name.lowercase() in setOf("authorization", "cookie", "set-cookie", "proxy-authorization")

    fun safeString(): String = "HttpHeader(name=$name,value=${if (isSensitive) "redacted" else "hidden"})"

    override fun toString(): String = safeString()

    companion object {
        /** Public factory: the constructor stays module-internal. */
        fun of(name: String, value: String): HttpHeader = HttpHeader(name, value)
    }
}

class HttpRequest private constructor(
    val method: HttpMethod,
    val url: HttpUrl,
    internal val headers: List<HttpHeader>,
    internal val body: ByteArray?,
    val expectedContentType: String?
) {
    val bodySize: Int get() = body?.size ?: 0

    internal fun header(name: String): String? =
        headers.firstOrNull { it.name.equals(name, ignoreCase = true) }?.value

    fun safeString(): String = "HttpRequest(method=$method,url=${url.safeString()},bodySize=$bodySize)"

    override fun toString(): String = safeString()

    companion object {
        fun get(url: HttpUrl, headers: List<HttpHeader> = emptyList()): HttpRequest =
            HttpRequest(HttpMethod.GET, url, headers, null, null)

        fun post(
            url: HttpUrl,
            headers: List<HttpHeader> = emptyList(),
            body: ByteArray,
            contentType: String,
            expectedResponseContentType: String? = contentType
        ): HttpRequest {
            require(body.size <= MAX_REQUEST_BODY_BYTES) { "request body too large" }
            val allHeaders = headers + HttpHeader("Content-Type", contentType)
            return HttpRequest(
                HttpMethod.POST,
                url,
                allHeaders,
                body.copyOf(),
                expectedResponseContentType
            )
        }

        /** Kugou comment reply posts query params with an empty body and no Content-Type. */
        fun postWithoutBody(
            url: HttpUrl,
            headers: List<HttpHeader> = emptyList()
        ): HttpRequest = HttpRequest(
            HttpMethod.POST,
            url,
            headers,
            ByteArray(0),
            expectedContentType = null
        )

        private const val MAX_REQUEST_BODY_BYTES = 1_048_576
    }
}

class HttpResponse(
    val statusCode: Int,
    val contentType: String?,
    internal val headers: List<HttpHeader>,
    private val body: ByteArray
) {
    val bodySize: Int get() = body.size

    fun bodyBytes(): ByteArray = body.copyOf()

    fun safeString(): String = "HttpResponse(status=$statusCode,contentType=${contentType ?: "none"},bodySize=$bodySize)"

    override fun toString(): String = safeString()
}

enum class NetworkFailureKind {
    CONNECT_TIMEOUT,
    REQUEST_TIMEOUT,
    CANCELLED,
    UNREACHABLE,
    HTTP_ERROR,
    INVALID_RESPONSE,
    CONTENT_TYPE_MISMATCH,
    RESPONSE_TOO_LARGE,
    INSECURE_TRANSPORT,
    TLS_ERROR,
    UNKNOWN
}

sealed interface NetworkResult<out T> {
    class Success<T>(val value: T) : NetworkResult<T>

    class Failure(
        val code: com.musicfusion.core.model.SafeCode,
        val kind: NetworkFailureKind,
        val httpStatus: Int? = null
    ) : NetworkResult<Nothing> {
        fun safeString(): String = "NetworkFailure(code=$code,kind=$kind,httpStatus=${httpStatus ?: "none"})"
        override fun toString(): String = safeString()
    }
}

class CancellationToken {
    var isCancelled: Boolean = false
        private set

    private val listeners = mutableListOf<() -> Unit>()

    fun cancel() {
        if (isCancelled) return
        isCancelled = true
        listeners.forEach { it() }
        listeners.clear()
    }

    internal fun onCancel(listener: () -> Unit) {
        if (isCancelled) listener() else listeners += listener
    }
}

interface HttpTransport {
    fun execute(request: HttpRequest, cancellation: CancellationToken): NetworkResult<HttpResponse>
}

/**
 * Platform transport is provided by androidMain/desktopMain. It never disables
 * TLS verification or hostname verification.
 */
expect fun createPlatformHttpTransport(): HttpTransport
