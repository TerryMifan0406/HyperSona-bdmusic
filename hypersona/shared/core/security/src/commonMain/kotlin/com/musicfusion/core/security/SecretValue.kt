package com.musicfusion.core.security

/**
 * Explicit purposes for the controlled reveal boundary.
 * A new purpose requires an explicit code change and a reviewed call site.
 */
enum class RevealPurpose {
    TEST_ONLY,
    SECURE_STORAGE_WRITE,
    AUTH_PROVIDER_REQUEST,
    COOKIE_IMPORT,

    /** QR matrix encoding; see [QrRenderAccess]. */
    QR_RENDER
}

/**
 * Reveal is denied by default. Only explicitly allowed purposes may pass.
 * This object is internal so application modules cannot widen the policy.
 */
internal object SecretRevealPolicy {
    private val allowed = mutableSetOf<RevealPurpose>()

    fun allow(purpose: RevealPurpose) {
        allowed += purpose
    }

    fun isAllowed(purpose: RevealPurpose): Boolean = purpose in allowed

    fun resetForTest() {
        allowed.clear()
    }
}

class SecretAccessDeniedException(message: String) : IllegalStateException(message)

/**
 * Holds sensitive bytes without exposing an implicit String conversion.
 *
 * Not a data class: there is no generated toString/componentN/copy surface.
 * JVM String cannot be physically wiped; this type stores bytes and exposes
 * clear() only as best-effort zeroization of its own buffer.
 */
class SecretValue private constructor(private val bytes: ByteArray) {

    private var cleared = false

    fun isCleared(): Boolean = cleared

    fun safeString(): String = "SecretValue(redacted)"

    override fun toString(): String = safeString()

    /**
     * Controlled, internal reveal. Application modules cannot call this.
     * The returned array is a copy owned by the caller.
     */
    internal fun reveal(purpose: RevealPurpose): ByteArray {
        if (cleared) throw SecretAccessDeniedException("secret is cleared")
        if (!SecretRevealPolicy.isAllowed(purpose)) {
            throw SecretAccessDeniedException("reveal purpose is not authorized")
        }
        return bytes.copyOf()
    }

    /**
     * Best-effort zeroization of this wrapper's byte buffer.
     * This does not claim deterministic physical-memory erasure.
     */
    fun clear() {
        bytes.fill(0)
        cleared = true
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SecretValue) return false
        if (cleared || other.cleared) return false
        if (bytes.size != other.bytes.size) return false
        var difference = 0
        for (index in bytes.indices) {
            difference = difference or (bytes[index].toInt() xor other.bytes[index].toInt())
        }
        return difference == 0
    }

    /** Deliberately content-independent to avoid leaking a value-derived hash. */
    override fun hashCode(): Int = 0

    companion object {
        fun fromUtf8(value: String): SecretValue =
            SecretValue(value.toByteArray(Charsets.UTF_8))

        fun fromBytes(value: ByteArray): SecretValue =
            SecretValue(value.copyOf())
    }
}
