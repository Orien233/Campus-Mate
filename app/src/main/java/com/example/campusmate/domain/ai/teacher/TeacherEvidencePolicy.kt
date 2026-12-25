package com.example.campusmate.domain.ai.teacher

import java.net.InetAddress
import java.net.URI
import java.security.MessageDigest

object TeacherEvidencePolicy {
    fun normalizeHttpUrl(rawUrl: String): String? {
        val uri = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null
        val host = uri.host?.lowercase()?.removeSuffix(".")?.takeIf(String::isNotBlank) ?: return null
        if (uri.userInfo != null) return null
        if (uri.port != -1 && uri.port !in 1..65535) return null
        if (!isPublicHostLiteral(host)) return null
        val normalizedPort = when {
            scheme == "https" && uri.port == 443 -> -1
            scheme == "http" && uri.port == 80 -> -1
            else -> uri.port
        }
        return runCatching {
            // rawPath/rawQuery are already escaped. The component URI constructor
            // would escape '%' again, invalidating both the URL and its evidence ref.
            val authority = host + if (normalizedPort == -1) "" else ":$normalizedPort"
            val path = uri.rawPath.orEmpty().ifBlank { "/" }
            val query = uri.rawQuery?.let { "?$it" }.orEmpty()
            URI("$scheme://$authority$path$query").toASCIIString()
        }.getOrNull()
    }

    fun evidenceRefForUrl(rawUrl: String): String? {
        val normalized = normalizeHttpUrl(rawUrl) ?: return null
        val digest = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray(Charsets.UTF_8))
        val suffix = digest.take(EVIDENCE_HASH_BYTES).joinToString("") { byte -> "%02x".format(byte) }
        return "teacher-search:$suffix"
    }

    private fun isPublicHostLiteral(host: String): Boolean {
        val unwrapped = host.removePrefix("[").removeSuffix("]")
        if (unwrapped.contains('%')) return false // IPv6 zone IDs are local interfaces.
        if (LOCAL_SUFFIXES.any { unwrapped == it || unwrapped.endsWith(".$it") }) return false
        val isIpv6 = unwrapped.contains(':')
        val numericHost = unwrapped.split('.').all { NUMERIC_COMPONENT.matches(it) }
        if (!isIpv6 && !numericHost) return unwrapped.contains('.')
        if (!isIpv6) {
            // Reject legacy shortened, integer, hexadecimal and octal IPv4 spellings.
            if (!IPV4_LITERAL.matches(unwrapped)) return false
            if (unwrapped.split('.').any { it.length > 1 && it.startsWith('0') }) return false
        }
        val address = runCatching { InetAddress.getByName(unwrapped) }.getOrNull() ?: return false
        if (address.isAnyLocalAddress || address.isLoopbackAddress ||
            address.isLinkLocalAddress || address.isSiteLocalAddress || address.isMulticastAddress
        ) return false
        val bytes = address.address
        if (bytes.size == 16 && (bytes[0].toInt() and 0xfe) == 0xfc) return false
        if (bytes.size == 4) {
            val first = bytes[0].toInt() and 0xff
            val second = bytes[1].toInt() and 0xff
            if (first == 0 || first >= 224 || (first == 100 && second in 64..127)) return false
        }
        return true
    }

    private const val EVIDENCE_HASH_BYTES = 10
    private val LOCAL_SUFFIXES = listOf("localhost", "local", "localdomain", "internal", "home.arpa")
    private val NUMERIC_COMPONENT = Regex("""(?:\d+|0x[0-9a-f]+)""")
    private val IPV4_LITERAL = Regex("""\d{1,3}(?:\.\d{1,3}){3}""")
}
