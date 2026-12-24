package com.musicfusion.platform.kugou

/**
 * Kugou web request signature (`signature` query parameter).
 *
 * Provenance: md3Music commit 64dfea776d238ca6e4970c9a97078213977bea7d,
 * `kugou_api_server/rust/src/helper.rs` (`ROUTE_WEB`) and `request.rs`
 * (`encrypt_type=web` → `signature_web_params`). Reference algorithm:
 *
 *   signature = md5( ROLE_WEB + Σ(sorted "k=v") + ROLE_WEB )
 *
 * where the terms are sorted lexicographically as whole `k=v` strings and
 * concatenated without a separator, exactly as `parts.sort().join("")` does.
 *
 * This is public web-client material, not a user secret. It is isolated in one
 * place on purpose: no other file may embed it, and it is never logged.
 */
internal object KugouWebSignature {

    private const val ROUTE_WEB = "NVPh5oo715z5DIWAeQlhMDsWXXQV4hwt"

    fun sign(params: Map<String, String>): String {
        val joined = params.entries
            .map { "${it.key}=${it.value}" }
            .sorted()
            .joinToString(separator = "")
        return md5HexUtf8(ROUTE_WEB + joined + ROUTE_WEB)
    }
}

internal expect fun md5HexUtf8(value: String): String