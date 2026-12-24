package com.musicfusion.platform.kugou

/**
 * Kugou android request signature.
 *
 * Provenance: md3Music commit 64dfea776d238ca6e4970c9a97078213977bea7d
 * (`kugou_api_server/rust/src/helper.rs::signature_android_params` and
 * `request.rs::create_request`). Reference algorithm for a non-buffer body:
 *
 *   signature = md5( ROUTE + Σ(sorted "k=v") + body + ROUTE )
 *
 * Sorted terms are the whole `k=v` strings, concatenated without separators,
 * exactly like `parts.sort().join("")`.
 *
 * Public app-client material, not a user secret. Isolated here on purpose and
 * never logged.
 */
internal object KugouAndroidSignature {

    private const val LITE_ROUTE = "LnT6xpN3khm36zse0QzvmgTZ3waWdRSA"
    private const val STANDARD_ROUTE = "OIlwieks28dk2k092lksi2UIkp"

    fun sign(params: Map<String, String>, body: String): String {
        return signWithRoute(params, body, LITE_ROUTE)
    }

    /**
     * Standard Android client signature used by KuGouMusicApi endpoints such
     * as playlist tracks. The QR/daily-recommendation endpoints use the lite
     * route above and must not be switched to this salt.
     */
    fun signStandard(params: Map<String, String>, body: String): String {
        return signWithRoute(params, body, STANDARD_ROUTE)
    }

    fun paramsKey(
        data: String,
        appid: String = "3116",
        clientver: String = "11440",
    ): String = md5HexUtf8(appid + LITE_ROUTE + clientver + data)

    private fun signWithRoute(
        params: Map<String, String>,
        body: String,
        route: String
    ): String {
        val joined = params.entries
            .map { "${it.key}=${it.value}" }
            .sorted()
            .joinToString(separator = "")
        return md5HexUtf8(route + joined + body + route)
    }
}
