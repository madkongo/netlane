package com.babapps.netlane.core

import com.babapps.netlane.core.engine.RuleBook
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.CurrentNetwork
import com.babapps.netlane.core.model.NetworkMatch
import com.babapps.netlane.core.model.NetworkRule
import com.babapps.netlane.core.model.defaultFor
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class NetworkRulesTest {
    private val config = AppConfig(
        defaultProfileId = "cloudflare",
        networkRules = listOf(
            NetworkRule(NetworkMatch.Mobile, "quad9"),
            NetworkRule(NetworkMatch.AnyWifi, "google"),
            NetworkRule(NetworkMatch.Wifi("Home"), "cloudflare-family"),
        ),
        appRules = mapOf("com.game" to AppChoice.UseProfile("adguard")),
    )
    private val known = setOf("cloudflare", "quad9", "google", "cloudflare-family", "adguard")

    @Test
    fun `a named wifi beats any wifi`() {
        assertEquals("cloudflare-family", config.defaultFor(CurrentNetwork.wifi("Home")))
        assertEquals("google", config.defaultFor(CurrentNetwork.wifi("Cafe")))
    }

    @Test
    fun `wifi with an unknown name uses the any-wifi rule`() {
        assertEquals("google", config.defaultFor(CurrentNetwork.wifi(null)))
    }

    @Test
    fun `mobile data uses its rule`() {
        assertEquals("quad9", config.defaultFor(CurrentNetwork.MOBILE))
    }

    @Test
    fun `no matching rule or no network uses the main default`() {
        assertEquals("cloudflare", config.defaultFor(CurrentNetwork.OTHER))
        assertEquals("quad9", AppConfig(defaultProfileId = "quad9").defaultFor(CurrentNetwork.MOBILE))
    }

    @Test
    fun `wifi names match exactly, ignoring surrounding quotes`() {
        assertEquals("cloudflare-family", config.defaultFor(CurrentNetwork.wifi("\"Home\"")))
        assertEquals("google", config.defaultFor(CurrentNetwork.wifi("home")))
    }

    @Test
    fun `a rule for a deleted server is skipped`() {
        val c = config.copy(networkRules = listOf(NetworkRule(NetworkMatch.Mobile, "custom-gone")))
        assertEquals("cloudflare", RuleBook.from(c, known, CurrentNetwork.MOBILE).defaultProfileId)
    }

    @Test
    fun `the rule book uses the network's default, apps keep their own server`() {
        val book = RuleBook.from(config, known, CurrentNetwork.MOBILE)
        assertEquals("quad9", book.profileFor(listOf("com.other")))
        assertEquals("adguard", book.profileFor(listOf("com.game")))
    }

    @Test
    fun `network rules survive saving`() {
        assertEquals(config, ConfigCodec.decode(ConfigCodec.encode(config)))
    }
}
