package com.babapps.netlane.core

import com.babapps.netlane.core.engine.AutoStartPolicy
import com.babapps.netlane.core.engine.AutoStartPolicy.Action
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.AutoRules
import com.babapps.netlane.core.model.AutoStartMode
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.SettingsFile
import com.babapps.netlane.core.model.autoStartActive
import com.babapps.netlane.core.model.autoStartsFor
import com.babapps.netlane.core.model.forThisPhone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AutoStartPolicyTest {
    private val policy = AutoStartPolicy(leaveGraceMs = 10_000, startTimeoutMs = 8_000)
    private val wanted: (String) -> Boolean = { it.startsWith("game") }
    private fun at(sec: Int, app: String?, up: Boolean, restart: Boolean = false) =
        policy.step(sec * 1_000L, app, wanted, up, restart)

    @Test
    fun `starts once when the app opens and stops 10 s after it is left`() {
        assertEquals(Action.None, at(0, "home", false))
        assertEquals(Action.Start, at(1, "game", false))
        assertEquals(Action.None, at(2, "game", false)) // still connecting
        assertEquals(Action.None, at(3, "game", true))
        assertEquals(Action.None, at(60, "home", true))
        assertTrue(policy.isLeaving)
        assertEquals(Action.None, at(69, "home", true))
        assertEquals(Action.Stop, at(70, "home", true))
        assertEquals(Action.None, at(71, "home", false))
        assertEquals(Action.Start, at(80, "game", false))
    }

    @Test
    fun `a quick look at another app keeps it on`() {
        at(0, "game", false); at(1, "game", true)
        assertEquals(Action.None, at(5, "chat", true))
        assertEquals(Action.None, at(9, "game", true))
        assertEquals(Action.None, at(19, "game", true))
        assertFalse(policy.isLeaving)
        at(20, "chat", true)
        assertEquals(Action.None, at(25, "chat", true)) // counts from the second time it was left
    }

    @Test
    fun `an unknown app on screen changes nothing`() {
        at(0, "game", false); at(1, "game", true)
        assertEquals(Action.None, at(100, null, true))
        assertFalse(policy.isLeaving)
    }

    @Test
    fun `stop by the user holds until another app is opened`() {
        at(0, "game", false); at(1, "game", true)
        policy.hold()
        assertEquals(Action.None, at(2, "game", true)) // still going down
        assertEquals(Action.None, at(3, "game", false))
        assertEquals(Action.None, at(30, "game", false))
        at(31, "home", false)
        assertEquals(Action.Start, at(32, "game", false))
        assertEquals(Action.None, at(33, "game", false)) // connecting: the earlier stop must not count against it
        assertFalse(policy.isHeld)
    }

    @Test
    fun `stopped from Android's settings holds, unless parent-locked`() {
        at(0, "game", false); at(1, "game", true)
        assertEquals(Action.None, at(2, "game", false))
        assertTrue(policy.isHeld)
        at(3, "home", false); at(4, "game", false); at(5, "game", true)
        assertEquals(Action.Start, at(6, "game", false, restart = true))
    }

    @Test
    fun `a start that never works isn't retried in a loop, even when parent-locked`() {
        assertEquals(Action.Start, at(0, "game", false, restart = true))
        assertEquals(Action.None, at(7, "game", false, restart = true))
        assertEquals(Action.None, at(8, "game", false, restart = true))
        assertEquals(Action.None, at(60, "game", false, restart = true))
    }

    @Test
    fun `leaving while still connecting still stops it`() {
        at(0, "game", false)
        at(1, "home", false)
        assertEquals(Action.None, at(2, "home", true))
        assertEquals(Action.Stop, at(11, "home", true))
    }

    @Test
    fun `a tunnel found running for an unwanted app is stopped`() {
        assertEquals(Action.None, at(0, "home", true))
        assertEquals(Action.Stop, at(10, "home", true))
    }
}

class AutoStartModeTest {
    private val config = AppConfig(
        appRules = mapOf("own" to AppChoice.UseProfile("quad9"), "blocked" to AppChoice.Block, "skip" to AppChoice.Bypass),
        autoStartApps = setOf("picked", "skip"),
    )
    private fun on(mode: AutoStartMode) = listOf("own", "blocked", "skip", "picked", "other", "launcher", AutoRules.ANDROID_AUTO)
        .filter { config.copy(autoStart = mode).autoStartsFor(it, homeApp = "launcher") }

    @Test
    fun `each mode picks its apps and never one that skips Netlane`() {
        assertEquals(emptyList<String>(), on(AutoStartMode.Off))
        assertEquals(listOf("own", "blocked", "picked", "other"), on(AutoStartMode.AnyApp))
        assertEquals(listOf("own", "blocked"), on(AutoStartMode.OwnServer))
        assertEquals(listOf("picked"), on(AutoStartMode.Picked))
    }

    @Test
    fun `switched on by hand wins over auto-start`() {
        assertTrue(config.copy(autoStart = AutoStartMode.AnyApp).autoStartActive)
        assertFalse(config.copy(autoStart = AutoStartMode.AnyApp, enabled = true).autoStartActive)
        assertFalse(config.autoStartActive)
    }

    @Test
    fun `the retired own-server mode becomes marked apps, keeping the same apps on`() {
        val old = config.copy(autoStart = AutoStartMode.OwnServer)
        val moved = ConfigCodec.decode(ConfigCodec.encode(old))
        assertEquals(AutoStartMode.Picked, moved.autoStart)
        assertEquals(setOf("picked", "skip", "own", "blocked"), moved.autoStartApps)
        assertEquals(listOf("own", "blocked", "picked"), listOf("own", "blocked", "skip", "picked", "other").filter { moved.autoStartsFor(it, "launcher") })
    }

    @Test
    fun `the retired all-apps mode becomes chosen apps, keeping the list`() {
        val moved = ConfigCodec.decode(ConfigCodec.encode(config.copy(autoStart = AutoStartMode.AnyApp)))
        assertEquals(AutoStartMode.Picked, moved.autoStart)
        assertEquals(config.autoStartApps, moved.autoStartApps)
    }

    @Test
    fun `off and chosen apps load unchanged`() {
        for (mode in listOf(AutoStartMode.Off, AutoStartMode.Picked)) {
            val loaded = ConfigCodec.decode(ConfigCodec.encode(config.copy(autoStart = mode)))
            assertEquals(mode, loaded.autoStart)
            assertEquals(config.autoStartApps, loaded.autoStartApps)
        }
    }

    @Test
    fun `a settings file or a new phone keeps the picked apps but not the switch or the consent`() {
        val mine = config.copy(autoStart = AutoStartMode.Picked, usageDisclosureAccepted = true, deviceKey = "a")
        val loaded = SettingsFile.read(SettingsFile.write(mine), AppConfig())!!
        val restored = mine.forThisPhone("b")
        listOf(loaded, restored).forEach {
            assertEquals(AutoStartMode.Off, it.autoStart)
            assertFalse(it.usageDisclosureAccepted)
            assertEquals(mine.autoStartApps, it.autoStartApps)
        }
    }
}
