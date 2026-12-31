package com.babapps.netlane.core

import com.babapps.netlane.core.model.NextDns
import com.babapps.netlane.core.model.Transport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class NextDnsTest {
    private val expected = Transport.Doh("https://dns.nextdns.io/abc123")

    @Test
    fun `a bare id becomes the nextdns doh address`() {
        assertEquals(expected, NextDns.transport("abc123"))
        assertEquals(expected, NextDns.transport("  ABC123 "))
    }

    @Test
    fun `addresses copied from the nextdns setup page work too`() {
        assertEquals(expected, NextDns.transport("https://dns.nextdns.io/abc123"))
        assertEquals(expected, NextDns.transport("abc123.dns.nextdns.io"))
        assertEquals(expected, NextDns.transport("tls://abc123.dns.nextdns.io"))
    }

    @Test
    fun `anything else is refused`() {
        listOf("", "abc12", "abc1234", "xyz123", "https://example.com/abc123", "abc123.example.com").forEach {
            assertNull(NextDns.transport(it), it)
        }
    }

    @Test
    fun `the id is pulled out for the name`() {
        assertEquals("abc123", NextDns.id("https://dns.nextdns.io/abc123"))
    }
}
