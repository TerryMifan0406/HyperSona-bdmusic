package com.musicfusion.network

import com.musicfusion.core.model.SafeCode
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

actual fun createPlatformHttpTransport(): HttpTransport = AndroidHttpTransport()

private class AndroidHttpTransport : HttpTransport {
    override fun execute(request: HttpRequest, cancellation: CancellationToken): NetworkResult<HttpResponse> {
        if (cancellation.isCancelled) {
            return NetworkResult.Failure(SafeCode.AUTH_CANCELLED, NetworkFailureKind.CANCELLED)
        }
        var connection: HttpURLConnection? = null
        try {
            val active = URL(request.url.externalForm()).openConnection() as HttpURLConnection
            connection = active
            active.connectTimeout = CONNECT_TIMEOUT_MS
            active.readTimeout = READ_TIMEOUT_MS
            active.instanceFollowRedirects = false
            active.useCaches = false
            active.requestMethod = request.method.name
            request.headers.forEach { active.setRequestProperty(it.name, it.value) }
            if (request.body != null) {
                active.doOutput = true
                active.outputStream.use { it.write(request.body) }
            }
            cancellation.onCancel { active.disconnect() }
            val status = active.responseCode
            if (cancellation.isCancelled) {
                return NetworkResult.Failure(SafeCode.AUTH_CANCELLED, NetworkFailureKind.CANCELLED)
            }
            val contentType = active.contentType
            val stream = if (status in 200..299) active.inputStream else active.errorStream
            val body = stream?.use { readLimited(it, MAX_RESPONSE_BYTES) } ?: ByteArray(0)
            if (body.size > MAX_RESPONSE_BYTES) {
                return NetworkResult.Failure(SafeCode.INPUT_INVALID, NetworkFailureKind.RESPONSE_TOO_LARGE, status)
            }
            val headers = active.headerFields.entries
                .filter { it.key != null }
                .flatMap { entry -> entry.value.orEmpty().map { HttpHeader(entry.key!!, it) } }
            return NetworkResult.Success(HttpResponse(status, contentType, headers, body))
        } catch (e: SocketTimeoutException) {
            return NetworkResult.Failure(SafeCode.NETWORK_TIMEOUT, NetworkFailureKind.CONNECT_TIMEOUT)
        } catch (e: UnknownHostException) {
            return NetworkResult.Failure(SafeCode.NETWORK_UNAVAILABLE, NetworkFailureKind.UNREACHABLE)
        } catch (e: ConnectException) {
            return NetworkResult.Failure(SafeCode.NETWORK_UNAVAILABLE, NetworkFailureKind.UNREACHABLE)
        } catch (e: SSLException) {
            return NetworkResult.Failure(SafeCode.NETWORK_UNAVAILABLE, NetworkFailureKind.TLS_ERROR)
        } catch (e: IOException) {
            return if (cancellation.isCancelled) {
                NetworkResult.Failure(SafeCode.AUTH_CANCELLED, NetworkFailureKind.CANCELLED)
            } else {
                NetworkResult.Failure(SafeCode.NETWORK_UNAVAILABLE, NetworkFailureKind.UNREACHABLE)
            }
        } catch (e: Exception) {
            return NetworkResult.Failure(SafeCode.INTERNAL_ERROR, NetworkFailureKind.UNKNOWN)
        } finally {
            connection?.disconnect()
        }
    }

    private fun readLimited(stream: java.io.InputStream, max: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            if (out.size() + read > max + 1) return ByteArray(max + 1)
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    private companion object {
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 15_000
        const val MAX_RESPONSE_BYTES = 2 * 1_048_576
    }
}
