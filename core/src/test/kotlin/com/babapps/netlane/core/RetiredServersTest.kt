package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.NetworkMatch
import com.babapps.netlane.core.model.NetworkRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test

class RetiredServersTest {
    @Test
    fun `mullvad is no longer offered`() {
        assertFalse(BuiltInServers.all.any { it.id.startsWith("mullvad") })
    }

    @Test
    fun `every saved use of mullvad moves to quad9`() {
        val old = AppConfig(
            defaultProfileId = "mullvad",
            backupProfileId = "mullvad-adblock",
            appRules = mapOf("com.a" to AppChoice.UseProfile("mullvad-adblock"), "com.b" to AppChoice.Bypass),
            networkRules = listOf(NetworkRule(NetworkMatch.Mobile, "mullvad")),
        )
        val loaded = ConfigCodec.decode(ConfigCodec.encode(old))
        assertEquals("quad9", loaded.defaultProfileId)
        assertEquals("quad9", loaded.backupProfileId)
        assertEquals(AppChoice.UseProfile("quad9"), loaded.appRules["com.a"])
        assertEquals(AppChoice.Bypass, loaded.appRules["com.b"])
        assertEquals(listOf(NetworkRule(NetworkMatch.Mobile, "quad9")), loaded.networkRules)
    }

    @Test
    fun `configs without retired servers load unchanged`() {
        val config = AppConfig(defaultProfileId = "google", backupProfileId = "quad9")
        assertEquals(config, ConfigCodec.decode(ConfigCodec.encode(config)))
    }
}
