package com.musicfusion.network

import com.musicfusion.core.model.SafeCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NetworkClientTest {

    @Test
    fun successfulGetIsReturned() {
        val client = NetworkClient(FakeTransport { request ->
            NetworkResult.Success(
                HttpResponse(
                    200,
                    "application/json",
                    listOf(HttpHeader("Content-Type", "application/json")),
                    "{}".encodeToByteArray()
                )
            )
        })
        val request = HttpRequest.get(HttpUrl.https("example.test", "/search", listOf("q" to "music")))
        val result = client.execute(request)
        assertTrue(result is NetworkResult.Success)
        assertEquals(200, (result as NetworkResult.Success).value.statusCode)
    }

    @Test
    fun httpErrorsAreNotSuccess() {
        val client = NetworkClient(FakeTransport {
            NetworkResult.Success(HttpResponse(503, "text/plain", emptyList(), ByteArray(0)))
        })
        val result = client.execute(HttpRequest.get(HttpUrl.https("example.test", "/search")))
        assertTrue(result is NetworkResult.Failure)
        assertEquals(NetworkFailureKind.HTTP_ERROR, (result as NetworkResult.Failure).kind)
        assertEquals(503, result.httpStatus)
        assertFalse(result.safeString().contains("example.test"))
    }

    @Test
    fun timeoutCancellationAndUnreachableRemainDistinct() {
        val timeout = NetworkClient(FakeTransport {
            NetworkResult.Failure(SafeCode.NETWORK_TIMEOUT, NetworkFailureKind.REQUEST_TIMEOUT)
        }).execute(HttpRequest.get(HttpUrl.https("example.test", "/search")))
        assertTrue(timeout is NetworkResult.Failure)
        assertEquals(NetworkFailureKind.REQUEST_TIMEOUT, (timeout as NetworkResult.Failure).kind)

        val cancelled = CancellationToken().also { it.cancel() }
        val cancelResult = NetworkClient(FakeTransport {
            NetworkResult.Failure(SafeCode.NETWORK_UNAVAILABLE, NetworkFailureKind.UNREACHABLE)
        }).execute(HttpRequest.get(HttpUrl.https("example.test", "/search")), cancelled)
        assertTrue(cancelResult is NetworkResult.Failure)
        assertEquals(NetworkFailureKind.CANCELLED, (cancelResult as NetworkResult.Failure).kind)

        val unreachable = NetworkClient(FakeTransport {
            NetworkResult.Failure(SafeCode.NETWORK_UNAVAILABLE, NetworkFailureKind.UNREACHABLE)
        }).execute(HttpRequest.get(HttpUrl.https("example.test", "/search")))
        assertTrue(unreachable is NetworkResult.Failure)
        assertEquals(NetworkFailureKind.UNREACHABLE, (unreachable as NetworkResult.Failure).kind)
    }

    @Test
    fun oversizedAndContentTypeMismatchAreRejected() {
        val oversized = NetworkClient(
            FakeTransport {
                NetworkResult.Success(HttpResponse(200, "application/json", emptyList(), ByteArray(20)))
            },
            maxResponseBytes = 10
        ).execute(HttpRequest.get(HttpUrl.https("example.test", "/search")))
        assertTrue(oversized is NetworkResult.Failure)
        assertEquals(NetworkFailureKind.RESPONSE_TOO_LARGE, (oversized as NetworkResult.Failure).kind)

        val mismatch = NetworkClient(FakeTransport {
            NetworkResult.Success(HttpResponse(200, "text/plain", emptyList(), "ok".encodeToByteArray()))
        }).execute(
            HttpRequest.post(
                HttpUrl.https("example.test", "/search"),
                body = "{}".encodeToByteArray(),
                contentType = "application/json"
            )
        )
        assertTrue(mismatch is NetworkResult.Failure)
        assertEquals(NetworkFailureKind.CONTENT_TYPE_MISMATCH, (mismatch as NetworkResult.Failure).kind)
    }

    @Test
    fun emptyAndInvalidJsonAreExplicit() {
        assertEquals(JsonParseResult.Failure(NetworkFailureKind.INVALID_RESPONSE).kind, (JsonParser.parse("") as JsonParseResult.Failure).kind)
        assertEquals(
            NetworkFailureKind.INVALID_RESPONSE,
            (JsonParser.parse("{not-json}") as JsonParseResult.Failure).kind
        )
        val tooLarge = JsonParser.parse("{}", maxBytes = 1)
        assertTrue(tooLarge is JsonParseResult.Failure)
        assertEquals(NetworkFailureKind.RESPONSE_TOO_LARGE, tooLarge.kind)
    }

    @Test
    fun validJsonIsParsedWithoutExposingBodyInToString() {
        val parsed = JsonParser.parse("""{"status":0,"items":[{"id":1}]}""")
        assertTrue(parsed is JsonParseResult.Success)
        val root = (parsed as JsonParseResult.Success).value as JsonValue.ObjectValue
        assertEquals(0.0, (root.get("status") as JsonValue.NumberValue).value)
        assertTrue(root.get("items") is JsonValue.ArrayValue)
        assertFalse(root.toString().contains("items"))
    }

    @Test
    fun urlsAndSensitiveHeadersAreRedacted() {
        val url = HttpUrl.https("example.test", "/auth", listOf("token" to "TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(url.safeString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        assertFalse(url.toString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
        val header = HttpHeader("Authorization", "Bearer TEST_TOKEN_DO_NOT_LOG_8c31")
        assertEquals("HttpHeader(name=Authorization,value=redacted)", header.toString())
        val request = HttpRequest.post(
            HttpUrl.https("example.test", "/auth"),
            listOf(header),
            "TEST_COOKIE_DO_NOT_LOG_7f29".encodeToByteArray(),
            "application/json"
        )
        assertFalse(request.toString().contains("TEST_COOKIE_DO_NOT_LOG_7f29"))
        assertFalse(request.toString().contains("TEST_TOKEN_DO_NOT_LOG_8c31"))
    }

    @Test
    fun queryEncodingIsSafeAndDeterministic() {
        val url = HttpUrl.https("example.test", "/search", listOf("q" to "a b&c"))
        assertEquals("https://example.test/search", url.safeString())
    }

    private class FakeTransport(
        private val handler: (HttpRequest) -> NetworkResult<HttpResponse>
    ) : HttpTransport {
        override fun execute(request: HttpRequest, cancellation: CancellationToken): NetworkResult<HttpResponse> =
            handler(request)
    }
}
