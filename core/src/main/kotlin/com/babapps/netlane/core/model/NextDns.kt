package com.babapps.netlane.core.model

/** NextDNS with the user's own configuration ID (6 hex characters, from my.nextdns.io › Setup). */
object NextDns {
    private val idPattern = Regex("^[0-9a-f]{6}$")

    /** The ID from a bare ID, the DoH address, or the DoT host the NextDNS setup page shows; null if none. */
    fun id(input: String): String? {
        val text = input.trim().lowercase().removePrefix("https://").removePrefix("tls://").trimEnd('/')
        val candidate = when {
            text.startsWith("dns.nextdns.io/") -> text.removePrefix("dns.nextdns.io/").substringBefore('/')
            text.endsWith(".dns.nextdns.io") -> text.removeSuffix(".dns.nextdns.io")
            else -> text
        }
        return candidate.takeIf { idPattern.matches(it) }
    }

    fun transport(input: String): Transport? = id(input)?.let { Transport.Doh("https://dns.nextdns.io/$it") }
}
