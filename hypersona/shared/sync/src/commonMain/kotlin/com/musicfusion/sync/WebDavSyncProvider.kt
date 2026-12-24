package com.musicfusion.sync

interface WebDavTransport {
    suspend fun request(
        method: String,
        url: String,
        headers: Map<String, String>,
        body: ByteArray?
    ): WebDavResponse
}

data class WebDavResponse(val statusCode: Int, val body: ByteArray, val contentType: String? = null) {
    fun safeString(): String = "WebDavResponse(status=$statusCode,bodySize=${body.size})"
    override fun toString(): String = safeString()
}

data class WebDavConfig(
    val baseUrl: String,
    val deviceId: String
) {
    init {
        require(baseUrl.startsWith("https://")) { "WebDAV must use HTTPS" }
        require(baseUrl.none { it == '\r' || it == '\n' }) { "invalid WebDAV URL" }
        require(deviceId.isNotBlank()) { "device id required" }
    }
}

object SyncBundleCodec {
    fun encode(changes: List<SyncChange>): ByteArray = buildString {
        changes.forEach { change ->
            append(change.entityType.name).append('\t')
                .append(escape(change.entityId)).append('\t')
                .append(change.operation.name).append('\t')
                .append(change.version).append('\t')
                .append(escape(change.deviceId)).append('\t')
                .append(change.sequence).append('\t')
                .append(change.updatedAtEpochMillis).append('\t')
                .append(change.payload.entries.joinToString(",") { "${escape(it.key)}=${escape(it.value)}" })
                .append('\n')
        }
    }.encodeToByteArray()

    fun decode(bytes: ByteArray): List<SyncChange>? {
        if (bytes.size > 1_048_576) return null
        if (bytes.isEmpty()) return emptyList()
        val result = mutableListOf<SyncChange>()
        bytes.decodeToString().lineSequence().forEach { line ->
            if (line.isBlank()) return@forEach
            val parts = line.split('\t')
            if (parts.size != 8) return null
            val type = runCatching { SyncEntityType.valueOf(parts[0]) }.getOrNull() ?: return null
            val operation = runCatching { SyncOperation.valueOf(parts[2]) }.getOrNull() ?: return null
            val payload = linkedMapOf<String, String>()
            if (parts[7].isNotBlank()) {
                parts[7].split(',').forEach { entry ->
                    val index = entry.indexOf('=')
                    if (index <= 0) return null
                    payload[unescape(entry.substring(0, index))] = unescape(entry.substring(index + 1))
                }
            }
            result += SyncChange(
                entityType = type,
                entityId = unescape(parts[1]),
                operation = operation,
                version = parts[3].toLongOrNull() ?: return null,
                deviceId = unescape(parts[4]),
                sequence = parts[5].toLongOrNull() ?: return null,
                updatedAtEpochMillis = parts[6].toLongOrNull() ?: return null,
                payload = payload
            )
        }
        return result
    }

    private fun escape(value: String): String =
        value.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("=", "\\=")

    private fun unescape(value: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < value.length) {
            if (value[i] == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    't' -> out.append('\t')
                    'n' -> out.append('\n')
                    '=' -> out.append('=')
                    '\\' -> out.append('\\')
                    else -> out.append(value[i + 1])
                }
                i += 2
            } else {
                out.append(value[i++])
            }
        }
        return out.toString()
    }
}

/**
 * Optional WebDAV provider. It stores one change bundle per device under a
 * configurable WebDAV root. This is deliberately a simple, inspectable
 * protocol, not a pretend database; callers must use a server that supports
 * PUT/GET atomic replacement for the selected path.
 */
class WebDavSyncProvider(
    private val config: WebDavConfig,
    private val transport: WebDavTransport,
    private val authorizationHeaderProvider: () -> String?
) : SyncProvider {
    private var connected = false

    override suspend fun connect(): SyncProviderResult<Unit> = testConnection().also {
        connected = it is SyncProviderResult.Success
    }

    override suspend fun testConnection(): SyncProviderResult<Unit> {
        val response = runCatching {
            transport.request("PROPFIND", rootUrl(), authHeaders(), null)
        }.getOrElse { return failure(SyncErrorKind.UNREACHABLE) }
        return if (response.statusCode in 200..299) SyncProviderResult.Success(Unit)
        else failure(if (response.statusCode == 401 || response.statusCode == 403) SyncErrorKind.AUTH_FAILED else SyncErrorKind.SERVER_ERROR)
    }

    override suspend fun upload(changes: List<SyncChange>): SyncProviderResult<List<SyncChange>> {
        if (!connected) return failure(SyncErrorKind.NOT_CONFIGURED)
        val response = runCatching {
            transport.request("PUT", deviceUrl(), authHeaders(), SyncBundleCodec.encode(changes))
        }.getOrElse { return failure(SyncErrorKind.UNREACHABLE) }
        return if (response.statusCode in 200..299) SyncProviderResult.Success(changes)
        else failure(if (response.statusCode == 401 || response.statusCode == 403) SyncErrorKind.AUTH_FAILED else SyncErrorKind.SERVER_ERROR)
    }

    override suspend fun download(cursor: SyncCursor?): SyncProviderResult<SyncDownload> {
        if (!connected) return failure(SyncErrorKind.NOT_CONFIGURED)
        val response = runCatching {
            transport.request("GET", deviceUrl(), authHeaders(), null)
        }.getOrElse { return failure(SyncErrorKind.UNREACHABLE) }
        if (response.statusCode == 404) {
            return SyncProviderResult.Success(SyncDownload(emptyList(), cursor ?: SyncCursor()))
        }
        if (response.statusCode !in 200..299) {
            return failure(if (response.statusCode == 401 || response.statusCode == 403) SyncErrorKind.AUTH_FAILED else SyncErrorKind.SERVER_ERROR)
        }
        val changes = SyncBundleCodec.decode(response.body) ?: return failure(SyncErrorKind.INVALID_RESPONSE)
        val version = changes.filter { cursor == null || it.version > cursor.version }.maxOfOrNull { it.version } ?: cursor?.version ?: 0L
        return SyncProviderResult.Success(
            SyncDownload(
                changes = changes.filter { cursor == null || it.version > cursor.version },
                cursor = SyncCursor(version)
            )
        )
    }

    override suspend fun disconnect() {
        connected = false
    }

    private fun rootUrl(): String = config.baseUrl.trimEnd('/') + "/musicfusion/"
    private fun deviceUrl(): String = rootUrl() + "changes-${config.deviceId}.txt"
    private fun authHeaders(): Map<String, String> =
        authorizationHeaderProvider()?.let { mapOf("Authorization" to it) } ?: emptyMap()

    private fun failure(kind: SyncErrorKind) = SyncProviderResult.Failure(SyncError(kind))
}
