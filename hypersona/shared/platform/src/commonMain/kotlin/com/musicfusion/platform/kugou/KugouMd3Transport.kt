package com.musicfusion.platform.kugou

class KugouMd3TransportResponse(
    val statusCode: Int,
    val body: String,
)

/**
 * Blocking bridge to the embedded MD3Music Rust server.
 *
 * Callers run this on Dispatchers.IO. Sensitive cookies are passed only inside
 * the bridge and are never logged.
 */
interface KugouMd3Transport {
    fun execute(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        body: String?,
        cookieHeader: String?,
        bypassCache: Boolean,
    ): KugouMd3TransportResponse
}
