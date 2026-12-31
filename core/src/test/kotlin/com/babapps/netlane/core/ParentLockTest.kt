package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.ParentLock
import com.babapps.netlane.core.model.locksTurnOff
import com.babapps.netlane.core.model.restartsAfterDeath
import com.babapps.netlane.core.model.startsOnBoot
import com.babapps.netlane.core.model.SettingsFile
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ParentLockTest {
    @Test
    fun `undoing protection asks when either turning off or changing is guarded`() {
        val lock = ParentLock.create("4821")!!.copy(asksToOpen = true, asksToTurnOff = false, asksToChange = false)
        assertFalse(lock.asksFor(LockedAction.TurnOffOrChange))
        assertTrue(lock.copy(asksToTurnOff = true).asksFor(LockedAction.TurnOffOrChange))
        assertTrue(lock.copy(asksToChange = true).asksFor(LockedAction.TurnOffOrChange))
    }

    @Test
    fun `the last choice can't be switched off`() {
        val onlyOff = ParentLock.create("4821")!!.copy(asksToOpen = false, asksToChange = false)
        assertEquals(onlyOff, onlyOff.with(LockedAction.TurnOff, false))
        val two = onlyOff.copy(asksToChange = true)
        assertFalse(two.with(LockedAction.TurnOff, false).asksToTurnOff)
        assertTrue(two.with(LockedAction.Open, true).asksToOpen)
    }

    @Test
    fun `with turning off guarded, Netlane starts with the phone and restarts whatever those switches say`() {
        val off = AppConfig(startOnBoot = false, autoRestart = false)
        assertFalse(off.startsOnBoot)
        assertFalse(off.restartsAfterDeath)
        val locked = off.copy(parentLock = ParentLock.create("4821"))
        assertTrue(locked.startsOnBoot)
        assertTrue(locked.restartsAfterDeath)
        val openOnly = off.copy(parentLock = ParentLock.create("4821")!!.copy(asksToTurnOff = false))
        assertFalse(openOnly.startsOnBoot)
    }

    @Test
    fun `a new lock asks for everything, and its own settings always need the pin`() {
        val lock = ParentLock.create("4821")!!
        LockedAction.entries.forEach { assertTrue(lock.asksFor(it), it.name) }
        val none = lock.copy(asksToOpen = false, asksToTurnOff = false, asksToChange = false)
        assertTrue(none.asksFor(LockedAction.LockSettings))
        assertFalse(none.asksFor(LockedAction.Open))
    }

    @Test
    fun `each choice guards only its own action`() {
        val lock = ParentLock.create("4821")!!.copy(asksToOpen = false, asksToChange = false)
        assertFalse(lock.asksFor(LockedAction.Open))
        assertTrue(lock.asksFor(LockedAction.TurnOff))
        assertFalse(lock.asksFor(LockedAction.Change))
        assertTrue(AppConfig(parentLock = lock).locksTurnOff)
        assertFalse(AppConfig(parentLock = lock.copy(asksToTurnOff = false)).locksTurnOff)
        assertFalse(AppConfig().locksTurnOff)
    }

    @Test
    fun `a lock saved before the choices existed still asks for everything`() {
        val lock = ParentLock.create("4821")!!
        val old = ConfigCodec.encode(AppConfig(parentLock = lock))
            .replace(Regex(",?\"asksTo(Open|TurnOff|Change)\":(true|false)"), "")
        val decoded = ConfigCodec.decode(old).parentLock!!
        LockedAction.entries.forEach { assertTrue(decoded.asksFor(it), it.name) }
    }

    @Test
    fun `the right pin opens it, a wrong one doesn't`() {
        val lock = ParentLock.create("4821")!!
        assertTrue(lock.opens("4821"))
        assertFalse(lock.opens("4822"))
        assertFalse(lock.opens(""))
    }

    @Test
    fun `the pin itself is never stored`() {
        val lock = ParentLock.create("4821")!!
        assertFalse(ConfigCodec.encode(AppConfig(parentLock = lock)).contains("4821"))
        assertNotEquals(ParentLock.create("4821")!!.hash, lock.hash) // salted
    }

    @Test
    fun `pins must be 4 to 8 digits`() {
        listOf("123", "123456789", "12a4", "", "    ").forEach { assertNull(ParentLock.create(it), it) }
        assertTrue(ParentLock.create("12345678") != null)
    }

    @Test
    fun `the lock survives a restart but never goes into a settings file`() {
        val config = AppConfig(parentLock = ParentLock.create("4821"))
        assertEquals(config, ConfigCodec.decode(ConfigCodec.encode(config)))
        val here = AppConfig()
        assertNull(SettingsFile.read(SettingsFile.write(config), here)!!.parentLock)
        val lockedHere = AppConfig(parentLock = ParentLock.create("1111"))
        assertEquals(lockedHere.parentLock, SettingsFile.read(SettingsFile.write(config), lockedHere)!!.parentLock)
    }
}
