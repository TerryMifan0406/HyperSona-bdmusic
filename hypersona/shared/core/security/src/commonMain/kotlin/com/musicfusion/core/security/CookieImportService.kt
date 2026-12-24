package com.musicfusion.core.security

import com.musicfusion.core.model.SafeCode

class CookieField internal constructor(
    val name: String,
    val value: SecretValue
) {
    fun safeString(): String = "CookieField(name=$name,value=redacted)"
    override fun toString(): String = safeString()
}

class CookieBundle internal constructor(
    private val fields: Map<String, CookieField>
) {
    fun field(name: String): CookieField? = fields[name]
    fun fieldNames(): Set<String> = fields.keys
    fun safeString(): String = "CookieBundle(fields=${fields.keys.sorted()})"
    override fun toString(): String = safeString()
}

sealed interface CookieImportResult {
    class Success(val bundle: CookieBundle) : CookieImportResult
    class Failure(val code: SafeCode) : CookieImportResult {
        fun safeString(): String = "CookieImportFailure(code=$code)"
        override fun toString(): String = safeString()
    }
}

/**
 * Generic cookie syntax parser. It does not infer platform semantics; platform
 * parsers receive CookieBundle and map only their own documented fields.
 */
class CookieImportService {
    init {
        SecretRevealPolicy.allow(RevealPurpose.COOKIE_IMPORT)
    }

    fun parse(rawCookie: SecretValue): CookieImportResult {
        val bytes = try {
            rawCookie.reveal(RevealPurpose.COOKIE_IMPORT)
        } catch (_: Exception) {
            return CookieImportResult.Failure(SafeCode.INPUT_INVALID)
        }
        try {
            if (bytes.isEmpty() || bytes.size > MAX_COOKIE_BYTES) {
                return CookieImportResult.Failure(SafeCode.INPUT_INVALID)
            }
            val text = bytes.decodeToString()
            val fields = linkedMapOf<String, CookieField>()
            for (part in text.split(';')) {
                val trimmed = part.trim()
                if (trimmed.isEmpty()) continue
                val separator = trimmed.indexOf('=')
                if (separator <= 0 || separator == trimmed.lastIndex) {
                    return CookieImportResult.Failure(SafeCode.INPUT_INVALID)
                }
                val name = trimmed.substring(0, separator).trim()
                val value = trimmed.substring(separator + 1)
                if (!name.matches(Regex("[A-Za-z0-9_.-]+"))) {
                    return CookieImportResult.Failure(SafeCode.INPUT_INVALID)
                }
                if (fields.containsKey(name)) {
                    return CookieImportResult.Failure(SafeCode.INPUT_INVALID)
                }
                fields[name] = CookieField(name, SecretValue.fromUtf8(value))
            }
            if (fields.isEmpty()) return CookieImportResult.Failure(SafeCode.INPUT_INVALID)
            return CookieImportResult.Success(CookieBundle(fields))
        } catch (_: Exception) {
            return CookieImportResult.Failure(SafeCode.INPUT_INVALID)
        } finally {
            bytes.fill(0)
        }
    }

    private companion object {
        const val MAX_COOKIE_BYTES = 64 * 1024
    }
}
