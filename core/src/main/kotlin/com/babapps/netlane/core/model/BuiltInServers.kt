package com.babapps.netlane.core.model

import com.babapps.netlane.core.engine.RuleBook

/** Public resolvers offered out of the box, all over DoH with bootstrap IPs so no DNS is needed to reach them. */
object BuiltInServers {
    const val DEFAULT_ID = "cloudflare"
    const val NETWORK_ID = "network"

    /** Backup setting meaning "any encrypted server that answers", for networks that block some servers. */
    const val AUTO_BACKUP = "auto"

    /** For the debug log: a server the user added is only a number in their list ([own]), as its id can come from a file they loaded. */
    fun idForLog(id: String, own: List<ServerProfile> = emptyList()): String {
        if (id == AUTO_BACKUP || id == RuleBook.BLOCKED || all.any { it.id == id }) return id
        val place = own.indexOfFirst { it.id == id }
        return if (place < 0) "custom" else "custom#${place + 1}"
    }

    /**
     * Servers that were once built in and no longer exist, and what saved settings move to. Mullvad closed its public
     * DoH/DoT service on 2026-11-02 and pointed users to Quad9 (mullvad.net blog, 2026-09-03).
     */
    val RETIRED: Map<String, String> = mapOf("mullvad" to "quad9", "mullvad-adblock" to "quad9")

    val all: List<ServerProfile> = listOf(
        ServerProfile(NETWORK_ID, "Network DNS", Transport.Network, "Your router or carrier"),
        doh("cloudflare", "Cloudflare", "https://cloudflare-dns.com/dns-query", "1.1.1.1", "1.0.0.1", note = "No filtering"),
        doh("cloudflare-family", "Cloudflare Family", "https://family.cloudflare-dns.com/dns-query", "1.1.1.3", "1.0.0.3", note = "Blocks malware, adult sites"),
        doh("google", "Google", "https://dns.google/dns-query", "8.8.8.8", "8.8.4.4", note = "No filtering"),
        doh("quad9", "Quad9", "https://dns.quad9.net/dns-query", "9.9.9.9", "149.112.112.112", note = "Blocks malware"),
        doh("adguard", "AdGuard", "https://dns.adguard-dns.com/dns-query", "94.140.14.14", "94.140.15.15", note = "AdGuard filtering"),
        doh("adguard-family", "AdGuard Family", "https://family.adguard-dns.com/dns-query", "94.140.14.15", "94.140.15.16", note = "Family filter"),
        doh("controld", "Control D", "https://freedns.controld.com/p0", "76.76.2.0", "76.76.10.0", note = "No filtering"),
        doh("cleanbrowsing-family", "CleanBrowsing Family", "https://doh.cleanbrowsing.org/doh/family-filter/", "185.228.168.168", "185.228.169.168", note = "Family filter"),
    )

    /** What a built-in server filters, so an automatic backup never swaps a family filter for an unfiltered server. */
    enum class Filter { None, Malware, Ads, Family }

    private val filters = mapOf(
        "cloudflare" to Filter.None, "google" to Filter.None, "controld" to Filter.None,
        "quad9" to Filter.Malware, "adguard" to Filter.Ads,
        "cloudflare-family" to Filter.Family, "adguard-family" to Filter.Family, "cleanbrowsing-family" to Filter.Family,
    )

    /** Null for custom servers and Network DNS: unknown. */
    fun filterOf(id: String): Filter? = filters[id]

    /** Ids a custom server may never use. */
    val reservedIds: Set<String> get() = all.map { it.id }.toSet() + setOf(AUTO_BACKUP, "blocked")

    private fun doh(id: String, name: String, url: String, vararg ips: String, note: String) =
        ServerProfile(id, name, Transport.Doh(url, ips.toList()), note)
}
