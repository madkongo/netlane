package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsCache
import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.engine.DnsEngine
import com.babapps.netlane.core.engine.RuleBook
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.upstream.Upstream
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class DnsEngineTest {
    private class FakeUpstream(val ttl: Long = 300, val fail: Boolean = false, val slowMs: Long = 0) : Upstream {
        val received = mutableListOf<ByteArray>()
        override suspend fun exchange(query: ByteArray): ByteArray {
            received += query
            if (slowMs > 0) delay(slowMs)
            if (fail) throw IOException("boom")
            return TestDns.answerA(query, listOf(ttl))
        }
        override fun close() {}
    }

    private val cf = FakeUpstream()
    private val q9 = FakeUpstream()
    private val upstreams = mapOf("cloudflare" to cf, "quad9" to q9)
    private val config = AppConfig(defaultProfileId = "cloudflare", appRules = mapOf("com.game" to AppChoice.UseProfile("quad9")))
    private fun engine(cfg: AppConfig = config, ups: Map<String, Upstream> = upstreams, timeoutMs: Long = 2_000) =
        DnsEngine(upstreamFor = { ups[it] }, cache = DnsCache(), timeoutMs = timeoutMs).apply {
            ruleBook = RuleBook.from(cfg, ups.keys)
        }

    private val query = DnsWire.buildQuery("example.com", DnsWire.TYPE_A, id = 0x4242)

    @Test
    fun `routes the query to the app's profile and keeps the id`() = runBlocking {
        val result = engine().resolve(query, uid = 10123, packages = listOf("com.game"))!!
        assertEquals(1, q9.received.size)
        assertEquals(0, cf.received.size)
        assertEquals(0x4242, DnsWire.id(result.response))
        assertEquals("quad9", result.event.profileId)
        assertEquals("example.com", result.event.name)
        assertEquals(10123, result.event.uid)
    }

    @Test
    fun `ttl is capped when apps use different servers`() = runBlocking {
        val result = engine().resolve(query, uid = 1, packages = listOf("com.other"))!!
        assertEquals(listOf(0L), DnsWire.answerTtls(result.response))
    }

    @Test
    fun `ttl is kept when everyone uses one server`() = runBlocking {
        val result = engine(AppConfig(defaultProfileId = "cloudflare")).resolve(query, null, emptyList())!!
        assertEquals(listOf(300L), DnsWire.answerTtls(result.response))
    }

    @Test
    fun `second identical query is answered from that profile's cache`() = runBlocking {
        val e = engine()
        e.resolve(query, 1, listOf("com.game"))
        val second = e.resolve(DnsWire.withId(query, 9), 1, listOf("com.game"))!!
        assertEquals(1, q9.received.size)
        assertTrue(second.event.fromCache)
        assertEquals(9, DnsWire.id(second.response))
        // The other profile still asks its own server.
        e.resolve(query, 2, listOf("com.other"))
        assertEquals(1, cf.received.size)
    }

    @Test
    fun `upstream failure gives servfail with the error recorded`() = runBlocking {
        val result = engine(ups = mapOf("cloudflare" to FakeUpstream(fail = true))).resolve(query, null, emptyList())!!
        assertEquals(2, DnsWire.rcode(result.response))
        assertNotNull(result.event.error)
    }

    @Test
    fun `slow upstream times out into servfail`() = runBlocking {
        val result = engine(ups = mapOf("cloudflare" to FakeUpstream(slowMs = 500)), timeoutMs = 50).resolve(query, null, emptyList())!!
        assertEquals(2, DnsWire.rcode(result.response))
    }

    @Test
    fun `garbage query is dropped`() = runBlocking {
        assertNull(engine().resolve(ByteArray(4), null, emptyList()))
    }
}
