package com.musicfusion.network

import com.musicfusion.core.model.SafeCode

class NetworkClient(
    private val transport: HttpTransport,
    private val maxResponseBytes: Int = 1_048_576
) {
    fun execute(
        request: HttpRequest,
        cancellation: CancellationToken = CancellationToken()
    ): NetworkResult<HttpResponse> {
        if (!request.url.isSecure) {
            return NetworkResult.Failure(SafeCode.INPUT_INVALID, NetworkFailureKind.INSECURE_TRANSPORT)
        }
        if (cancellation.isCancelled) {
            return NetworkResult.Failure(SafeCode.AUTH_CANCELLED, NetworkFailureKind.CANCELLED)
        }

        val transportResult = transport.execute(request, cancellation)
        if (transportResult is NetworkResult.Failure) return transportResult
        val response = (transportResult as NetworkResult.Success).value

        if (response.bodySize > maxResponseBytes) {
            return NetworkResult.Failure(SafeCode.INPUT_INVALID, NetworkFailureKind.RESPONSE_TOO_LARGE)
        }
        if (response.statusCode !in 200..299) {
            return NetworkResult.Failure(
                SafeCode.NETWORK_UNAVAILABLE,
                NetworkFailureKind.HTTP_ERROR,
                response.statusCode
            )
        }
        val expected = request.expectedContentType
        if (expected != null) {
            val actual = response.contentType?.substringBefore(';')?.trim()
            if (!actual.equals(expected, ignoreCase = true)) {
                return NetworkResult.Failure(
                    SafeCode.INPUT_INVALID,
                    NetworkFailureKind.CONTENT_TYPE_MISMATCH,
                    response.statusCode
                )
            }
        }
        return NetworkResult.Success(response)
    }
}
