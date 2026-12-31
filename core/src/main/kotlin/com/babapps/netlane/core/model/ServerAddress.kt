package com.babapps.netlane.core.model

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** Turns what the user typed into a transport: https://… is DoH, tls://host or a host name is DoT, IPs are plain DNS. */
object ServerAddress {
    private val hostLabel = Regex("^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$", RegexOption.IGNORE_CASE)
    private val ipv6Chars = Regex("^[0-9a-f:.]+$", RegexOption.IGNORE_CASE)

    fun parse(input: String): Transport? {
        val text = input.trim()
        return when {
            text.isEmpty() -> null
            text.startsWith("https://", ignoreCase = true) -> parseDoh(text)
            text.contains("://") && !text.startsWith("tls://", ignoreCase = true) -> null
            text.startsWith("tls://", ignoreCase = true) -> parseDot(text.substring(6))
            else -> parseIps(text) ?: parseDot(text)
        }
    }

    private fun parseDoh(text: String): Transport? {
        val url = text.toHttpUrlOrNull() ?: return null
        return if (url.host.isNotEmpty()) Transport.Doh(text) else null
    }

    private fun parseDot(text: String): Transport? {
        val host = text.substringBefore(':').trimEnd('/')
        val portText = text.substringAfter(':', "").trimEnd('/')
        val port = if (portText.isEmpty()) 853 else portText.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        return if (isHostName(host)) Transport.Dot(host.lowercase(), port) else null
    }

    private fun parseIps(text: String): Transport? {
        val parts = text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty() || !parts.all(::isIpLiteral)) return null
        return Transport.Plain(parts)
    }

    fun isIpLiteral(s: String): Boolean = isIpv4(s) || (s.contains(':') && ipv6Chars.matches(s) && s.count { it == ':' } in 2..7)

    private fun isIpv4(s: String): Boolean {
        val parts = s.split('.')
        return parts.size == 4 && parts.all { p -> p.isNotEmpty() && p.length <= 3 && p.all(Char::isDigit) && p.toInt() <= 255 }
    }

    private fun isHostName(s: String): Boolean {
        val labels = s.split('.')
        if (labels.size < 2 || s.length > 253) return false
        if (labels.all { l -> l.all(Char::isDigit) }) return false // looks like an IP, and isn't a valid one
        return labels.all(hostLabel::matches)
    }
}
