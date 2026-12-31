package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsCache
import com.babapps.netlane.core.dns.DnsWire
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class DnsCacheTest {
    private var now = 1_000_000L
    private val cache = DnsCache(maxEntries = 3, clock = { now })
    private val query = DnsWire.buildQuery("example.com", DnsWire.TYPE_A, id = 1)
    private val q = DnsWire.question(query)!!

    @Test
    fun `hit returns the answer with ttl counted down`() {
        cache.put("p1", q, TestDns.answerA(query, listOf(100)))
        now += 30_000
        val hit = cache.get("p1", q)!!
        assertEquals(listOf(70L), DnsWire.answerTtls(hit))
    }

    @Test
    fun `entries are separate per profile`() {
        cache.put("p1", q, TestDns.answerA(query, listOf(100)))
        assertNull(cache.get("p2", q))
    }

    @Test
    fun `expired entry is a miss`() {
        cache.put("p1", q, TestDns.answerA(query, listOf(10)))
        now += 10_000
        assertNull(cache.get("p1", q))
    }

    @Test
    fun `zero ttl and servfail are not cached`() {
        cache.put("p1", q, TestDns.answerA(query, listOf(0)))
        assertNull(cache.get("p1", q))
        cache.put("p1", q, DnsWire.servfail(query))
        assertNull(cache.get("p1", q))
    }

    @Test
    fun `answer without records is cached for the negative ttl`() {
        cache.put("p1", q, TestDns.answerA(query, emptyList(), rcode = 3))
        now += 59_000
        assertNotNull(cache.get("p1", q))
        now += 2_000
        assertNull(cache.get("p1", q))
    }

    @Test
    fun `oldest entry is evicted past the limit`() {
        listOf("a.com", "b.com", "c.com", "d.com").forEach { name ->
            val qq = DnsWire.buildQuery(name, DnsWire.TYPE_A, 1)
            cache.put("p1", DnsWire.question(qq)!!, TestDns.answerA(qq, listOf(100)))
        }
        val first = DnsWire.question(DnsWire.buildQuery("a.com", DnsWire.TYPE_A, 1))!!
        assertNull(cache.get("p1", first))
        assertEquals(3, cache.size)
    }
}
