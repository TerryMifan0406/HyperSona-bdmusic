package com.musicfusion.core.security

/**
 * Controlled reveal for QR rendering only.
 *
 * [SecretValue.reveal] is module-internal, so a platform QR encoder cannot read
 * the payload on its own. This is the single additional purpose allowed to do
 * so, and it is limited to turning the content into a matrix: the returned
 * string is passed straight to the encoder callback and the byte copy is
 * zeroized afterwards.
 */
object QrRenderAccess {
    init {
        SecretRevealPolicy.allow(RevealPurpose.QR_RENDER)
    }

    fun <T> withUtf8(value: SecretValue, block: (String) -> T): T {
        val bytes = value.reveal(RevealPurpose.QR_RENDER)
        try {
            return block(bytes.decodeToString())
        } finally {
            bytes.fill(0)
        }
    }
}