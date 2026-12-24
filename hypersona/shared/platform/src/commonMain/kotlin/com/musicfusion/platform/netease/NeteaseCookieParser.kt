package com.musicfusion.platform.netease

import com.musicfusion.auth.AuthenticationProvider
import com.musicfusion.core.model.SafeCode
import com.musicfusion.core.security.CookieBundle
import com.musicfusion.core.security.CookieImportResult
import com.musicfusion.core.security.CookieImportService
import com.musicfusion.core.security.SecretValue
import com.musicfusion.platform.PlatformCookieParser
import com.musicfusion.platform.PlatformCredentialFields
import com.musicfusion.platform.PlatformFailureKind
import com.musicfusion.platform.PlatformResult

class NeteaseCookieDescriptor(
    val fieldNames: Set<String>,
    val hasMusicU: Boolean,
    val hasCsrf: Boolean,
    val hasNmtid: Boolean,
    val hasMusicA: Boolean
) {
    fun safeString(): String =
        "NeteaseCookieDescriptor(fields=${fieldNames.size},musicU=$hasMusicU," +
            "csrf=$hasCsrf,nmtid=$hasNmtid,musicA=$hasMusicA)"

    override fun toString(): String = safeString()
}

sealed interface NeteaseCookieParseResult {
    class Success(
        val bundle: CookieBundle,
        val descriptor: NeteaseCookieDescriptor
    ) : NeteaseCookieParseResult

    class Failure(val code: SafeCode) : NeteaseCookieParseResult {
        fun safeString(): String = "NeteaseCookieParseFailure(code=$code)"
        override fun toString(): String = safeString()
    }
}

/**
 * NetEase accepts a browser Cookie string. MUSIC_U is the only required
 * login field; __csrf is carried when present and used as csrf_token.
 */
class NeteaseCookieParser(
    private val syntaxParser: CookieImportService = CookieImportService()
) : PlatformCookieParser() {

    fun parseRaw(rawCookie: SecretValue): NeteaseCookieParseResult =
        when (val parsed = syntaxParser.parse(rawCookie)) {
            is CookieImportResult.Success -> {
                val descriptor = describe(parsed.bundle)
                if (descriptor.hasMusicU) {
                    NeteaseCookieParseResult.Success(
                        bundle = parsed.bundle,
                        descriptor = descriptor
                    )
                } else {
                    NeteaseCookieParseResult.Failure(SafeCode.INPUT_INVALID)
                }
            }
            is CookieImportResult.Failure -> NeteaseCookieParseResult.Failure(parsed.code)
        }

    fun describe(bundle: CookieBundle): NeteaseCookieDescriptor {
        val names = bundle.fieldNames()
        fun has(name: String): Boolean = names.any { it.equals(name, ignoreCase = true) }
        return NeteaseCookieDescriptor(
            fieldNames = names,
            hasMusicU = has("MUSIC_U"),
            hasCsrf = has("__csrf"),
            hasNmtid = has("NMTID"),
            hasMusicA = has("MUSIC_A")
        )
    }

    override fun parse(bundle: CookieBundle): PlatformResult<PlatformCredentialFields> {
        val descriptor = describe(bundle)
        if (!descriptor.hasMusicU) {
            return PlatformResult.Failure(SafeCode.INPUT_INVALID, PlatformFailureKind.UNSUPPORTED)
        }
        val mapped = linkedMapOf<String, SecretValue>()
        for (name in bundle.fieldNames()) {
            if (name.uppercase() in CREDENTIAL_FIELDS) {
                bundle.field(name)?.let { mapped[name] = it.value }
            }
        }
        return PlatformResult.Success(
            PlatformCredentialFields(AuthenticationProvider.NETEASE_CLOUD, mapped)
        )
    }

    private companion object {
        val CREDENTIAL_FIELDS = setOf("MUSIC_U", "__CSRF", "NMTID", "MUSIC_A")
    }
}

internal class NeteaseCredential private constructor(
    private val fields: Map<String, String>
) {
    val csrf: String get() = fields["__csrf"] ?: ""
    val musicU: String? get() = fields["MUSIC_U"]?.takeIf { it.isNotBlank() }

    fun cookieHeader(): String {
        val merged = linkedMapOf<String, String>()
        fields.forEach { (name, value) -> merged[name] = value }
        defaultField(merged, "os", "pc")
        defaultField(merged, "appver", "3.1.17.204416")
        defaultField(merged, "osver", "Microsoft-Windows-10-Professional-build-19045-64bit")
        defaultField(merged, "channel", "netease")
        defaultField(merged, "__remember_me", "true")
        defaultField(merged, "ntes_kaola_ad", "1")
        defaultField(merged, "WEVNSM", "1.0.0")
        return merged.entries.joinToString("; ") { (name, value) -> "$name=$value" }
    }

    fun safeString(): String = "NeteaseCredential(fields=${fields.keys.sorted()},musicU=${musicU != null})"
    override fun toString(): String = safeString()

    private fun defaultField(target: MutableMap<String, String>, name: String, value: String) {
        if (target.keys.none { it.equals(name, ignoreCase = true) }) target[name] = value
    }

    companion object {
        fun parse(raw: String): NeteaseCredential? {
            val fields = linkedMapOf<String, String>()
            for (part in raw.split(';')) {
                val trimmed = part.trim()
                if (trimmed.isEmpty()) continue
                val separator = trimmed.indexOf('=')
                if (separator <= 0 || separator == trimmed.lastIndex) return null
                val name = trimmed.substring(0, separator).trim()
                val value = trimmed.substring(separator + 1).trim()
                if (!name.matches(Regex("[A-Za-z0-9_.-]+"))) return null
                if (value.any { it == '\r' || it == '\n' }) return null
                if (fields.keys.any { it.equals(name, ignoreCase = true) }) return null
                fields[name] = value
            }
            val musicUName = fields.keys.firstOrNull { it.equals("MUSIC_U", ignoreCase = true) }
                ?: return null
            if (fields[musicUName].isNullOrBlank()) return null
            // Normalize known names so request construction is case-stable.
            val normalized = linkedMapOf<String, String>()
            for ((name, value) in fields) {
                val canonical = when (name.uppercase()) {
                    "MUSIC_U" -> "MUSIC_U"
                    "__CSRF" -> "__csrf"
                    "NMTID" -> "NMTID"
                    "MUSIC_A" -> "MUSIC_A"
                    else -> name
                }
                normalized[canonical] = value
            }
            return NeteaseCredential(normalized)
        }
    }
}
