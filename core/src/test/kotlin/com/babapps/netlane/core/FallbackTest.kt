package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsCache
import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.engine.DnsEngine
import com.babapps.netlane.core.engine.RuleBook
import com.babapps.netlane.core.engine.ServerHealth
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.upstream.Upstream
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class FallbackTest {
    private class Fake(var fail: Boolean = false) : Upstream {
        var calls = 0
        override suspend fun exchange(query: ByteArray): ByteArray {
            calls++
            if (fail) throw IOException("blocked")
            return TestDns.answerA(query, listOf(300))
        }
        override fun close() {}
    }

    private var now = 1_000_000L
    private val health = ServerHealth(clock = { now })
    private val cloudflare = Fake(fail = true)
    private val quad9 = Fake()
    private val family = Fake(fail = true)
    private val ups = mapOf("cloudflare" to cloudflare, "quad9" to quad9, "cloudflare-family" to family)

    private fun engine(backup: String? = "quad9", rules: Map<String, AppChoice> = emptyMap()) =
        DnsEngine(upstreamFor = { ups[it] }, cache = DnsCache(), timeoutMs = 2_000, clock = { now }, health = health).apply {
            ruleBook = RuleBook.from(AppConfig(defaultProfileId = "cloudflare", backupProfileId = backup, appRules = rules), ups.keys)
        }

    private fun query(n: Int) = DnsWire.buildQuery("site$n.com", DnsWire.TYPE_A, id = n)

    @Test
    fun `a fast failure is retried on the chosen backup at once`() = runBlocking {
        val r = engine().resolve(query(1), uid = 10_100, packages = listOf("com.app"))!!
        assertEquals(DnsWire.RCODE_NOERROR, DnsWire.rcode(r.response))
        assertEquals("quad9", r.event.profileId)
        assertEquals("cloudflare", r.event.backupFor)
        assertNull(r.event.error)
    }

    @Test
    fun `the debug log says why the backup answered`() = runBlocking {
        val engine = engine()
        val first = engine.resolve(query(1), 10_100, listOf("com.app"))!!
        assertEquals("java.io.IOException: blocked", first.event.errorKind)
        repeat(3) { engine.resolve(query(it + 2), 10_100, listOf("com.app")) }
        assertEquals("marked down", engine.resolve(query(9), 10_100, listOf("com.app"))!!.event.errorKind)
        cloudflare.fail = false
        health.reset()
        assertNull(engine.resolve(query(10), 10_100, listOf("com.app"))!!.event.errorKind)
    }

    @Test
    fun `apps with their own server also fall back to the backup`() = runBlocking {
        val r = engine(rules = mapOf("com.kid" to AppChoice.UseProfile("cloudflare-family")))
            .resolve(query(1), 10_200, listOf("com.kid"))!!
        assertEquals("quad9", r.event.profileId)
        assertEquals("cloudflare-family", r.event.backupFor)
    }

    @Test
    fun `no backup chosen means a failure stays a failure`() = runBlocking {
        val r = engine(backup = null).resolve(query(1), 10_100, listOf("com.app"))!!
        assertEquals(DnsWire.RCODE_SERVFAIL, DnsWire.rcode(r.response))
        assertEquals(0, quad9.calls)
    }

    @Test
    fun `a backup that no longer exists is ignored`() = runBlocking {
        val r = engine(backup = "custom-deleted").resolve(query(1), 10_100, listOf("com.app"))!!
        assertEquals(DnsWire.RCODE_SERVFAIL, DnsWire.rcode(r.response))
    }

    @Test
    fun `after repeated failures the server is skipped for a while, then tried again`() = runBlocking {
        val e = engine()
        repeat(ServerHealth.FAILURES_TO_MARK_DOWN) { e.resolve(query(it), 10_100, listOf("com.app")) }
        assertTrue(health.isDown("cloudflare"))
        val before = cloudflare.calls
        e.resolve(query(50), 10_100, listOf("com.app"))
        assertEquals(before, cloudflare.calls, "a down server is not asked")
        now += ServerHealth.COOLDOWN_MS + 1
        cloudflare.fail = false
        val r = e.resolve(query(51), 10_100, listOf("com.app"))!!
        assertEquals("cloudflare", r.event.profileId)
        assertFalse(health.isDown("cloudflare"))
    }

    @Test
    fun `health reports which servers are down`() {
        repeat(ServerHealth.FAILURES_TO_MARK_DOWN) { health.failed("cloudflare") }
        assertEquals(setOf("cloudflare"), health.down.value)
        health.succeeded("cloudflare")
        assertEquals(emptySet<String>(), health.down.value)
    }
}
