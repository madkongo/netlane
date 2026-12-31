package com.babapps.netlane.core

import com.babapps.netlane.core.engine.RuleBook
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.SettingsFile
import com.babapps.netlane.core.model.Transport
import com.babapps.netlane.core.model.safeProfiles
import com.babapps.netlane.core.upstream.UpstreamRegistry
import okhttp3.OkHttpClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReviewFixesTest {
    private val good = ServerProfile("custom-1", "Home", Transport.Dot("dns.example.org"))

    @Test
    fun `broken or clashing servers from a file are dropped`() {
        val bad = listOf(
            ServerProfile("custom-2", "Bad url", Transport.Doh("ftp://x")),
            ServerProfile("custom-3", "Name bootstrap", Transport.Doh("https://ok.example/dns-query", listOf("not-an-ip.example"))),
            ServerProfile("custom-4", "Bad port", Transport.Plain(listOf("9.9.9.9"), port = 70000)),
            ServerProfile("custom-5", "Bad ip", Transport.Plain(listOf("999.1.1.1"))),
            ServerProfile("cloudflare", "Fake built-in", Transport.Dot("evil.example")),
            ServerProfile(BuiltInServers.NETWORK_ID, "Reserved", Transport.Dot("evil.example")),
            ServerProfile("blocked", "Reserved", Transport.Dot("evil.example")),
            ServerProfile("auto", "Reserved", Transport.Dot("evil.example")),
            good.copy(name = "Duplicate"),
        )
        val config = AppConfig(customProfiles = listOf(good) + bad, defaultProfileId = "blocked")
        val loaded = SettingsFile.read(SettingsFile.write(config), AppConfig())!!
        assertEquals(listOf(good), loaded.customProfiles)
        assertEquals(BuiltInServers.DEFAULT_ID, loaded.defaultProfileId)
    }

    @Test
    fun `a good file loads unchanged`() {
        val config = AppConfig(customProfiles = listOf(good), defaultProfileId = "custom-1")
        assertEquals(config, config.safeProfiles())
    }

    @Test
    fun `a server that can't be built is unknown, not a crash`() {
        val registry = UpstreamRegistry(OkHttpClient())
        registry.update(listOf(ServerProfile("x", "X", Transport.Doh("ftp://x", listOf("1.1.1.1")))))
        assertNull(registry.get("x"))
    }

    @Test
    fun `block wins for apps sharing a uid`() {
        val book = RuleBook.from(
            AppConfig(appRules = mapOf("com.a" to AppChoice.UseProfile("quad9"), "com.b" to AppChoice.Block)),
            setOf("cloudflare", "quad9"),
        )
        assertEquals(RuleBook.BLOCKED, book.profileFor(listOf("com.a", "com.b")))
    }

    @Test
    fun `automatic backup keeps a family filter a family filter`() {
        val known = BuiltInServers.all.map { it.id }.toSet()
        val book = RuleBook.from(AppConfig(backupProfileId = BuiltInServers.AUTO_BACKUP), known)
        val forFamily = book.backupsFor("cloudflare-family")
        assertTrue(forFamily.isNotEmpty())
        assertTrue(forFamily.all { BuiltInServers.filterOf(it) == BuiltInServers.Filter.Family }, forFamily.toString())
        val forPlain = book.backupsFor("cloudflare")
        assertEquals(BuiltInServers.Filter.None, BuiltInServers.filterOf(forPlain.first()))
        assertTrue("cloudflare" !in forPlain)
    }
}
