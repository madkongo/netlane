package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.AutoStartMode
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.NetworkMatch
import com.babapps.netlane.core.model.NetworkRule
import com.babapps.netlane.core.store.ConfigLog
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ConfigLogTest {
    @Test
    fun `each change is one line`() {
        val old = AppConfig(appRules = mapOf("com.a" to AppChoice.Block, "com.b" to AppChoice.Bypass), autoStartApps = setOf("com.x"))
        val new = old.copy(
            enabled = true, defaultProfileId = "quad9",
            appRules = mapOf("com.a" to AppChoice.UseProfile("adguard"), "com.b" to AppChoice.Bypass), autoStartApps = setOf("com.y"),
        )
        assertEquals(
            listOf(
                "on: false -> true", "mainServer: ${old.defaultProfileId} -> quad9", "app com.a: Block -> adguard",
                "auto-start app added: com.y", "auto-start app removed: com.x",
            ),
            ConfigLog.changes(old, new),
        )
        assertEquals(emptyList<String>(), ConfigLog.changes(new, new))
    }

    @Test
    fun `servers the user added and names of Wi-Fi networks stay out`() {
        val config = AppConfig(
            defaultProfileId = "nas.home", backupProfileId = "secret-id", appRules = mapOf("com.a" to AppChoice.UseProfile("nas.home")),
            networkRules = listOf(NetworkRule(NetworkMatch.Wifi("Smith family"), "nas.home")),
            autoStart = AutoStartMode.Picked, autoStartApps = setOf("com.x"), deviceKey = "the-key",
        )
        val text = (ConfigLog.describe(config) + ConfigLog.changes(AppConfig(), config)).joinToString("\n")
        listOf("nas", "secret", "Smith", "the-key").forEach { assertFalse(it in text, text) }
        assertTrue("app com.a: custom" in text && "auto-start app com.x" in text && "on a named Wi-Fi: custom" in text, text)
    }

    @Test
    fun `settings that can't be read are reported, not just replaced`() {
        var problem: Exception? = null
        assertEquals(AppConfig(), ConfigCodec.decode("{ broken", onProblem = { problem = it }))
        assertTrue(problem != null)
    }
}
