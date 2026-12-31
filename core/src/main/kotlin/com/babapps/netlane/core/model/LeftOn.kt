package com.babapps.netlane.core.model

/** What to do when the app is first opened in a new process and the settings may say "on" while nothing runs. */
enum class LeftOnAction { None, Start, TurnOff }

/**
 * Without this, Home would show "Connecting" for ever after a force-stop or a kill without a restart.
 *
 * [isUpOrStarting]: the tunnel runs, was asked to start in this process (boot, update, tile), or already reported a
 * failure. Then it isn't left over, and switching it off here would undo that start.
 */
fun AppConfig.leftOnAction(nowMs: Long, isUpOrStarting: Boolean, isPrepared: Boolean): LeftOnAction = when {
    !enabled || isUpOrStarting || isPaused(nowMs) -> LeftOnAction.None
    !isPrepared -> LeftOnAction.TurnOff
    pausedUntilMs != 0L -> LeftOnAction.Start // the pause ran out while Netlane was gone: the user expects it back
    restartsAfterDeath -> LeftOnAction.Start
    else -> LeftOnAction.TurnOff
}
