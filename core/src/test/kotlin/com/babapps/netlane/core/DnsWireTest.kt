package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsQuestion
import com.babapps.netlane.core.dns.DnsWire
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class DnsWireTest {
    private val query = DnsWire.buildQuery("Example.COM", DnsWire.TYPE_A, id = 0x1234)

    @Test
    fun `parses the question of a built query`() {
        assertEquals(DnsQuestion("example.com", 1, 1), DnsWire.question(query))
        assertEquals(0x1234, DnsWire.id(query))
    }

    @Test
    fun `withId changes only the id and copies`() {
        val changed = DnsWire.withId(query, 7)
        assertEquals(7, DnsWire.id(changed))
        assertEquals(0x1234, DnsWire.id(query))
        assertArrayEquals(query.copyOfRange(2, query.size), changed.copyOfRange(2, changed.size))
    }

    @Test
    fun `servfail answers the question with rcode 2 and no records`() {
        val fail = DnsWire.servfail(query)
        assertEquals(0x1234, DnsWire.id(fail))
        assertEquals(2, DnsWire.rcode(fail))
        assertTrue(DnsWire.isResponse(fail))
        assertEquals(DnsWire.question(query), DnsWire.question(fail))
        assertEquals(0, DnsWire.answerCount(fail))
    }

    @Test
    fun `minTtl ignores the OPT record`() {
        val response = TestDns.answerA(query, listOf(300, 60), withOpt = true)
        assertEquals(60L, DnsWire.minTtl(response))
    }

    @Test
    fun `rewriteTtls changes answers but leaves OPT flags alone`() {
        val response = TestDns.answerA(query, listOf(300, 60), withOpt = true)
        val rewritten = DnsWire.rewriteTtls(response) { minOf(it, 5) }!!
        assertEquals(5L, DnsWire.minTtl(rewritten))
        assertEquals(listOf(5L, 5L), DnsWire.answerTtls(rewritten))
        // OPT's extended-flags "TTL" (DO bit 0x8000) is the 4 bytes after its class.
        assertArrayEquals(response.copyOfRange(response.size - 6, response.size), rewritten.copyOfRange(rewritten.size - 6, rewritten.size))
        assertEquals(listOf(300L, 60L), DnsWire.answerTtls(response))
    }

    @Test
    fun `malformed messages give null instead of throwing`() {
        assertNull(DnsWire.question(ByteArray(5)))
        val truncated = TestDns.answerA(query, listOf(300)).let { it.copyOf(it.size - 3) }
        assertNull(DnsWire.rewriteTtls(truncated) { it })
        val pointerLoop = query.copyOf().also { it[12] = 0xC0.toByte(); it[13] = 12 }
        assertNull(DnsWire.question(pointerLoop))
    }

    @Test
    fun `no answers gives null minTtl`() {
        assertNull(DnsWire.minTtl(DnsWire.servfail(query)))
    }
}
