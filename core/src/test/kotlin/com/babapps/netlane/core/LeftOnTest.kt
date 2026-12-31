package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.LeftOnAction
import com.babapps.netlane.core.model.leftOnAction
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Assertions.assertEquals

class LeftOnTest {
    private val now = 1_000_000L
    private val leftOn = AppConfig(enabled = true, autoRestart = false)

    private fun AppConfig.action(isUpOrStarting: Boolean = false, isPrepared: Boolean = true) =
        leftOnAction(now, isUpOrStarting, isPrepared)

    @Test
    fun `left on without auto-restart shows off`() = assertEquals(LeftOnAction.TurnOff, leftOn.action())

    @Test
    fun `left on with auto-restart starts again`() =
        assertEquals(LeftOnAction.Start, leftOn.copy(autoRestart = true).action())

    @Test
    fun `a start already under way is left alone`() =
        assertEquals(LeftOnAction.None, leftOn.action(isUpOrStarting = true))

    @Test
    fun `switched off stays off`() =
        assertEquals(LeftOnAction.None, leftOn.copy(enabled = false, autoRestart = true).action())

    @Test
    fun `a pause that is still running is kept, and ends on time`() {
        val paused = leftOn.copy(pausedUntilMs = now + 1)
        assertEquals(LeftOnAction.KeepPause, paused.action())
        assertEquals(LeftOnAction.KeepPause, paused.leftOnAction(now, isUpOrStarting = false, isPrepared = true, isAfterUpdate = true))
        assertEquals(LeftOnAction.None, paused.action(isUpOrStarting = true))
        assertEquals(LeftOnAction.TurnOff, paused.action(isPrepared = false))
    }

    @Test
    fun `a pause that ran out resumes even without auto-restart`() =
        assertEquals(LeftOnAction.Start, leftOn.copy(pausedUntilMs = now - 1).action())

    @Test
    fun `without VPN approval it shows off instead of connecting for ever`() {
        assertEquals(LeftOnAction.TurnOff, leftOn.copy(autoRestart = true).action(isPrepared = false))
        assertEquals(LeftOnAction.TurnOff, leftOn.copy(pausedUntilMs = now - 1).action(isPrepared = false))
    }

    @Test
    fun `opened right after an update, it starts again even without auto-restart`() {
        val config = AppConfig(enabled = true, autoRestart = false)
        assertEquals(LeftOnAction.Start, config.leftOnAction(0, isUpOrStarting = false, isPrepared = true, isAfterUpdate = true))
        assertEquals(LeftOnAction.TurnOff, config.leftOnAction(0, isUpOrStarting = false, isPrepared = false, isAfterUpdate = true))
        assertEquals(LeftOnAction.None, config.leftOnAction(0, isUpOrStarting = true, isPrepared = true, isAfterUpdate = true))
        assertEquals(LeftOnAction.None, AppConfig(enabled = false).leftOnAction(0, isUpOrStarting = false, isPrepared = true, isAfterUpdate = true))
    }
}
