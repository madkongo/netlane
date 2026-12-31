package com.babapps.netlane.core

import com.babapps.netlane.core.model.ServerAddress
import com.babapps.netlane.core.model.Transport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class ServerAddressTest {
    @Test
    fun `https url is DoH`() {
        assertEquals(Transport.Doh("https://dns.example/dns-query"), ServerAddress.parse(" https://dns.example/dns-query "))
    }

    @Test
    fun `tls scheme or bare host name is DoT`() {
        assertEquals(Transport.Dot("dns.example"), ServerAddress.parse("tls://dns.example"))
        assertEquals(Transport.Dot("dns.example", 8853), ServerAddress.parse("tls://dns.example:8853"))
        assertEquals(Transport.Dot("dot.example.net"), ServerAddress.parse("dot.example.net"))
    }

    @Test
    fun `ip list is plain dns`() {
        assertEquals(Transport.Plain(listOf("1.2.3.4", "2001:db8::1")), ServerAddress.parse("1.2.3.4, 2001:db8::1"))
    }

    @Test
    fun `rejects junk`() {
        assertNull(ServerAddress.parse(""))
        assertNull(ServerAddress.parse("http://insecure.example/dns-query"))
        assertNull(ServerAddress.parse("not a host"))
        assertNull(ServerAddress.parse("999.1.1.1"))
    }
}
