package com.babapps.netlane.core.model

import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.engine.RuleBook

/**
 * Apps known to have their own encrypted-DNS setting. When it is set to a specific provider, the app's lookups
 * go straight to that provider and never reach Netlane, so a server chosen here has no effect.
 */
object OwnSecureDns {
    private val settingByPackage: Map<String, String> = mapOf(
        "com.android.chrome" to "Settings › Privacy and security › Use secure DNS",
        "com.chrome.beta" to "Settings › Privacy and security › Use secure DNS",
        "com.brave.browser" to "Settings › Privacy and security › Use secure DNS",
        "com.microsoft.emmx" to "Settings › Privacy and security › Use secure DNS",
        "com.opera.browser" to "Settings › Secure DNS",
        "com.sec.android.app.sbrowser" to "Settings › Privacy › Secure DNS",
        "org.mozilla.firefox" to "Settings › Privacy and security › DNS over HTTPS",
        "org.mozilla.firefox_beta" to "Settings › Privacy and security › DNS over HTTPS",
        "org.mozilla.focus" to "Settings › Privacy and security › DNS over HTTPS",
    )

    /** Public secure-DNS services. Looking one up means the app is about to send its lookups there itself. */
    private val serviceHosts: Set<String> = setOf(
        "dns.google", "dns.google.com", "cloudflare-dns.com", "dns.quad9.net", "dns9.quad9.net", "dns10.quad9.net",
        "dns11.quad9.net", "doh.opendns.com", "doh.familyshield.opendns.com", "dns.nextdns.io", "adguard-dns.com",
        "dns.adguard.com", "doh.cleanbrowsing.org", "dns.controld.com", "freedns.controld.com", "doh.dns.sb", "doh.xfinity.com",
    )

    /** True for a secure-DNS service or a name under it ("chrome.cloudflare-dns.com"). */
    fun isServiceHost(name: String): Boolean {
        val host = name.trimEnd('.').lowercase()
        // The name itself, then each parent: "a.dns.google" -> "dns.google" -> "google".
        return generateSequence(host) { it.substringAfter('.', "").ifEmpty { null } }.any { it in serviceHosts }
    }

    /**
     * Apps (package names, in the log's order) seen looking up a secure-DNS service in the last hour, so the note goes
     * away after the app's setting is changed. Left out: system parts, and blocked apps (they got no address).
     */
    fun appsThatMaySkip(events: List<QueryEvent>, nowMs: Long): List<String> = events
        .filter { nowMs - it.timeMs <= RECENT_MS && it.profileId != RuleBook.BLOCKED && isApp(it.uid) && isServiceHost(it.name) }
        .mapNotNull { it.packages.firstOrNull() }
        .distinct()

    /** Each Android user (a work profile, say) has its own range of 100,000 uids. */
    private fun isApp(uid: Int?): Boolean = uid != null && uid % UIDS_PER_USER >= FIRST_APP_UID

    private const val UIDS_PER_USER = 100_000
    private const val FIRST_APP_UID = 10_000
    private const val RECENT_MS = 60 * 60_000L

    /** Where the app's own setting lives, or null when the app isn't known to have one. */
    fun settingFor(packageName: String): String? = settingByPackage[packageName]
}
