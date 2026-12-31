package com.babapps.netlane.core

import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.PrivateDnsName
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.Transport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class PrivateDnsNameTest {
    private fun builtIn(id: String) = BuiltInServers.all.first { it.id == id }

    @Test
    fun `built-in servers have their private dns name`() {
        assertEquals("one.one.one.one", PrivateDnsName.of(builtIn("cloudflare")))
        assertEquals("dns.quad9.net", PrivateDnsName.of(builtIn("quad9")))
        assertEquals("family-filter-dns.cleanbrowsing.org", PrivateDnsName.of(builtIn("cleanbrowsing-family")))
    }

    @Test
    fun `every encrypted built-in has one`() {
        BuiltInServers.all.filter { it.transport is Transport.Doh }.forEach { assertEquals(true, PrivateDnsName.of(it) != null, it.id) }
    }

    @Test
    fun `custom dot servers and nextdns use their own host`() {
        assertEquals("dns.example.org", PrivateDnsName.of(ServerProfile("c", "C", Transport.Dot("dns.example.org"))))
        assertEquals("abc123.dns.nextdns.io", PrivateDnsName.of(ServerProfile("n", "N", Transport.Doh("https://dns.nextdns.io/abc123"))))
    }

    @Test
    fun `servers android can't use there have none`() {
        assertNull(PrivateDnsName.of(builtIn(BuiltInServers.NETWORK_ID)))
        assertNull(PrivateDnsName.of(ServerProfile("p", "P", Transport.Plain(listOf("9.9.9.9")))))
        assertNull(PrivateDnsName.of(ServerProfile("d", "D", Transport.Dot("dns.example.org", port = 8853))))
        assertNull(PrivateDnsName.of(ServerProfile("h", "H", Transport.Doh("https://doh.example.org/dns-query"))))
    }
}
