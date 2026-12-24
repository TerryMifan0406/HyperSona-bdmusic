package com.musicfusion.platform.netease

internal class NeteaseWeapiPayload(
    val params: String,
    val encSecKey: String
)

/**
 * NetEase's WEAPI envelope: two AES-128-CBC passes plus raw RSA over the
 * reversed per-request secret. This uses the public community protocol and
 * never embeds a private client key.
 */
internal expect fun neteaseWeapiEncrypt(json: String): NeteaseWeapiPayload
