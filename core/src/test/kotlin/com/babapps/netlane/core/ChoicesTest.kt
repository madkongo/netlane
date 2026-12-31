package com.babapps.netlane.core

import com.babapps.netlane.core.dns.DnsWire
import com.babapps.netlane.core.dns.DnsCache
import com.babapps.netlane.core.engine.DnsEngine
import com.babapps.netlane.core.engine.RuleBook
import com.babapps.netlane.core.engine.ServerHealth
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.AutoRules
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.choiceFor
import com.babapps.netlane.core.upstream.Upstream
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.IOException

class ChoicesTest {
    private class Fake(var fail: Boolean = false) : Upstream {
        var calls = 0
        override suspend fun exchange(query: ByteArray): ByteArray {
            calls++
            if (fail) throw IOException("blocked")
            return TestDns.answerA(query, listOf(300))
        }
        override fun close() {}
    }

    private val auto = AutoRules.ANDROID_AUTO

    @Test
    fun `android auto bypasses by default but the user can change it`() {
        assertEquals(AppChoice.Bypass, AppConfig().choiceFor(auto))
        assertTrue(auto in RuleBook.bypassPackages(AppConfig()))
        val routed = AppConfig(appRules = mapOf(auto to AppChoice.Default))
        assertEquals(AppChoice.Default, routed.choiceFor(auto))
        assertFalse(auto in RuleBook.bypassPackages(routed))
        assertEquals(AppChoice.Default, AppConfig().choiceFor("com.other"))
    }

    @Test
    fun `a blocked app gets no answers and its server is never asked`() = runBlocking {
        val cloudflare = Fake()
        val engine = DnsEngine(upstreamFor = { mapOf("cloudflare" to cloudflare)[it] }, cache = DnsCache()).apply {
            ruleBook = RuleBook.from(AppConfig(appRules = mapOf("com.game" to AppChoice.Block)), setOf("cloudflare"))
        }
        val r = engine.resolve(DnsWire.buildQuery("ads.example", DnsWire.TYPE_A, id = 7), 10_100, listOf("com.game"))!!
        assertEquals(DnsWire.RCODE_NXDOMAIN, DnsWire.rcode(r.response))
        assertEquals(7, DnsWire.id(r.response))
        assertEquals(RuleBook.BLOCKED, r.event.profileId)
        assertEquals(0, cloudflare.calls)
        val other = engine.resolve(DnsWire.buildQuery("ok.example", DnsWire.TYPE_A, id = 8), 10_200, listOf("com.other"))!!
        assertEquals(DnsWire.RCODE_NOERROR, DnsWire.rcode(other.response))
    }

    @Test
    fun `block survives saving`() {
        val config = AppConfig(appRules = mapOf("com.game" to AppChoice.Block), backupProfileId = BuiltInServers.AUTO_BACKUP)
        assertEquals(config, ConfigCodec.decode(ConfigCodec.encode(config)))
    }

    @Test
    fun `automatic backup tries another encrypted server when the main one is blocked`() = runBlocking {
        val ups = mapOf("cloudflare" to Fake(fail = true), "google" to Fake(fail = true), "quad9" to Fake(), BuiltInServers.NETWORK_ID to Fake())
        val health = ServerHealth()
        val engine = DnsEngine(upstreamFor = { ups[it] }, cache = DnsCache(), health = health).apply {
            ruleBook = RuleBook.from(AppConfig(backupProfileId = BuiltInServers.AUTO_BACKUP), ups.keys)
        }
        // Cloudflare fails fast; the first automatic backup (Google) fails too and is marked down after a few tries;
        // from then on Quad9 answers. Network DNS (unencrypted) is never used as an automatic backup.
        val servers = (1..6).map { n ->
            engine.resolve(DnsWire.buildQuery("s$n.example", DnsWire.TYPE_A, id = n), 10_100, listOf("com.app"))!!.event.profileId
        }
        assertEquals("quad9", servers.last())
        assertFalse(BuiltInServers.NETWORK_ID in servers)
        assertEquals(0, (ups.getValue(BuiltInServers.NETWORK_ID) as Fake).calls)
    }
}
