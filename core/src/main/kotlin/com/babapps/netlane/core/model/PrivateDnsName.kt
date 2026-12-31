package com.babapps.netlane.core.model

/**
 * The name to type into Android's Private DNS setting (DNS over TLS on port 853) for a server, for the no-VPN mode.
 * Checked 2026-12-20: each built-in name answers on 853 with a valid certificate.
 */
object PrivateDnsName {
    private val builtIn = mapOf(
        "cloudflare" to "one.one.one.one",
        "cloudflare-family" to "family.cloudflare-dns.com",
        "google" to "dns.google",
        "quad9" to "dns.quad9.net",
        "adguard" to "dns.adguard-dns.com",
        "adguard-family" to "family.adguard-dns.com",
        "controld" to "p0.freedns.controld.com",
        "cleanbrowsing-family" to "family-filter-dns.cleanbrowsing.org",
    )

    /** Null when Android's Private DNS can't use this server (plain DNS, Network DNS, odd ports, unknown DoH). */
    fun of(profile: ServerProfile): String? {
        builtIn[profile.id]?.let { return it }
        return when (val t = profile.transport) {
            is Transport.Dot -> t.host.takeIf { t.port == 853 }
            is Transport.Doh -> NextDns.id(t.url)?.let { "$it.dns.nextdns.io" }
            else -> null
        }
    }
}
