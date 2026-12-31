package com.babapps.netlane.core

import com.babapps.netlane.core.engine.QueryEvent
import com.babapps.netlane.core.model.OwnSecureDns
import com.babapps.netlane.core.engine.RuleBook
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SkippingAppsTest {
    private fun event(name: String, pkg: String?, uid: Int? = 10_100, timeMs: Long = NOW, server: String = "quad9") = QueryEvent(
        timeMs = timeMs, uid = uid, packages = listOfNotNull(pkg), name = name, type = 1, profileId = server,
        latencyMs = 1, rcode = 0, fromCache = false, error = null,
    )

    @Test
    fun `knows secure DNS services and names under them`() {
        assertTrue(OwnSecureDns.isServiceHost("dns.google"))
        assertTrue(OwnSecureDns.isServiceHost("Chrome.Cloudflare-DNS.com."))
    }

    @Test
    fun `ordinary and look-alike names are not services`() {
        assertFalse(OwnSecureDns.isServiceHost("www.google.com"))
        assertFalse(OwnSecureDns.isServiceHost("notcloudflare-dns.com"))
        assertFalse(OwnSecureDns.isServiceHost("dns.google.example.org"))
    }

    @Test
    fun `lists each app once, in log order`() {
        val events = listOf(event("dns.google", "b"), event("example.org", "c"), event("dns.quad9.net", "a"), event("dns.google", "b"))
        assertEquals(listOf("b", "a"), OwnSecureDns.appsThatMaySkip(events, NOW))
    }

    @Test
    fun `leaves out Android itself and lookups with no app`() {
        val events = listOf(event("dns.google", "android", uid = 1000), event("dns.google", "x", uid = null), event("dns.google", null))
        assertEquals(emptyList<String>(), OwnSecureDns.appsThatMaySkip(events, NOW))
    }

    @Test
    fun `tells apps from system parts in a work profile too`() {
        val events = listOf(event("dns.google", "android", uid = 1_001_000), event("dns.google", "a", uid = 1_010_100))
        assertEquals(listOf("a"), OwnSecureDns.appsThatMaySkip(events, NOW))
    }

    @Test
    fun `leaves out blocked apps`() {
        assertEquals(emptyList<String>(), OwnSecureDns.appsThatMaySkip(listOf(event("dns.google", "a", server = RuleBook.BLOCKED)), NOW))
    }

    @Test
    fun `forgets lookups older than an hour`() {
        val events = listOf(event("dns.google", "old", timeMs = NOW - 3_600_001), event("dns.google", "new", timeMs = NOW - 3_600_000))
        assertEquals(listOf("new"), OwnSecureDns.appsThatMaySkip(events, NOW))
    }

    private companion object {
        const val NOW = 1_800_000_000_000L
    }
}
