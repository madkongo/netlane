package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.NetworkMatch
import com.babapps.netlane.core.model.NetworkRule
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.SettingsFile
import com.babapps.netlane.core.model.Transport
import com.babapps.netlane.core.model.forThisPhone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class SettingsFileTest {
    private val saved = AppConfig(
        enabled = true,
        defaultProfileId = "quad9",
        customProfiles = listOf(ServerProfile("custom-1", "Home", Transport.Plain(listOf("192.168.1.2")))),
        appRules = mapOf("com.a" to AppChoice.Block, "com.b" to AppChoice.UseProfile("custom-1")),
        networkRules = listOf(NetworkRule(NetworkMatch.Mobile, "google")),
        backupProfileId = "auto",
        logQueries = false,
        vpnDisclosureAccepted = true,
        onboardingDone = true,
        pausedUntilMs = 99,
    )

    @Test
    fun `loading a saved file brings back servers and choices`() {
        val here = AppConfig(vpnDisclosureAccepted = false, onboardingDone = true)
        val loaded = SettingsFile.read(SettingsFile.write(saved), here)!!
        assertEquals(saved.defaultProfileId, loaded.defaultProfileId)
        assertEquals(saved.customProfiles, loaded.customProfiles)
        assertEquals(saved.appRules, loaded.appRules)
        assertEquals(saved.networkRules, loaded.networkRules)
        assertEquals(saved.backupProfileId, loaded.backupProfileId)
        assertEquals(false, loaded.logQueries)
    }

    @Test
    fun `this phone's own state is kept, not copied from the file`() {
        val here = AppConfig(enabled = false, vpnDisclosureAccepted = false, onboardingDone = true, pausedUntilMs = 0)
        val loaded = SettingsFile.read(SettingsFile.write(saved), here)!!
        assertEquals(false, loaded.enabled)
        assertEquals(false, loaded.vpnDisclosureAccepted) // Play: the user must agree on this phone
        assertEquals(0L, loaded.pausedUntilMs)
    }

    @Test
    fun `the debug log switch stays with this phone, the update switch travels`() {
        val text = SettingsFile.write(saved.copy(debugLog = true, checkUpdates = false))
        assertEquals(false, SettingsFile.read(text, AppConfig())!!.debugLog)
        assertEquals(true, SettingsFile.read(text, AppConfig(debugLog = true))!!.debugLog)
        assertEquals(false, SettingsFile.read(text, AppConfig())!!.checkUpdates)
    }

    @Test
    fun `loading a file does not bring back release notes already seen here`() {
        val text = SettingsFile.write(saved.copy(notesSeenFor = 5))
        assertEquals(9, SettingsFile.read(text, AppConfig(notesSeenFor = 9))!!.notesSeenFor)
    }

    @Test
    fun `files that are not Netlane settings are refused`() {
        listOf("", "{not json", "{}", """{"hello":1}""", "[1,2]").forEach { assertNull(SettingsFile.read(it, AppConfig()), it) }
    }

    @Test
    fun `a broken server reference falls back safely`() {
        val text = SettingsFile.write(saved.copy(defaultProfileId = "mullvad"))
        assertEquals("quad9", SettingsFile.read(text, AppConfig())!!.defaultProfileId)
    }
}

class RestoredSettingsTest {
    private val mine = AppConfig(enabled = true, vpnDisclosureAccepted = true, appListDisclosureAccepted = true, onboardingDone = true,
        defaultProfileId = "quad9", appRules = mapOf("com.a" to com.babapps.netlane.core.model.AppChoice.Block))

    @Test
    fun `settings from this phone are kept as they are`() {
        val stamped = mine.forThisPhone("phone-1")
        assertEquals(stamped, stamped.forThisPhone("phone-1"))
    }

    @Test
    fun `settings restored on a new phone keep choices but ask for consent again`() {
        val restored = mine.forThisPhone("phone-1").forThisPhone("phone-2")
        assertEquals("quad9", restored.defaultProfileId)
        assertEquals(mine.appRules, restored.appRules)
        assertEquals(false, restored.enabled)
        assertEquals(false, restored.vpnDisclosureAccepted)
        assertEquals(false, restored.appListDisclosureAccepted)
        assertEquals(false, restored.onboardingDone)
        assertEquals("phone-2", restored.deviceKey)
    }

    @Test
    fun `settings saved before the key existed belong to this phone`() {
        val old = mine.copy(deviceKey = null)
        assertEquals(old.copy(deviceKey = "phone-1"), old.forThisPhone("phone-1"))
    }

    @Test
    fun `a settings file of another kind is refused`() {
        val here = AppConfig()
        val saved = SettingsFile.write(here.copy(defaultProfileId = "quad9"))
        assertTrue(saved.contains("\"netlane-settings\""))
        assertEquals("quad9", SettingsFile.read(saved, here)?.defaultProfileId)
        assertNull(SettingsFile.read(saved.replace("\"netlane-settings\"", "\"other-app\""), here))
    }
}
