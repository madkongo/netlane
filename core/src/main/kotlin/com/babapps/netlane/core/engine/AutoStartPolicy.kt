package com.babapps.netlane.core.engine

/**
 * Decides when auto-start switches the tunnel on and off. Pure: told the app on screen about once a second, it answers
 * what to do. Not thread-safe; use from one thread.
 */
class AutoStartPolicy(
    /** How long after leaving the app the tunnel stays, so a quick look elsewhere doesn't restart it. */
    private val leaveGraceMs: Long = 10_000,
    /** A start that hasn't worked by now has failed. */
    private val startTimeoutMs: Long = 8_000,
) {
    enum class Action { None, Start, Stop }

    private var front: String? = null
    private var heldFor: String? = null
    private var leftAtMs: Long? = null
    private var startedAtMs: Long? = null
    private var wasUp = false

    /** The app is gone from the screen and the tunnel is about to stop. */
    val isLeaving: Boolean get() = leftAtMs != null

    /** The app on screen that Netlane was told to stay off for, or failed to start for. */
    val isHeld: Boolean get() = heldFor != null

    /**
     * @param onScreen the app on screen, or null if unknown or not a real switch (Netlane itself, a permission prompt):
     *   nothing changes then.
     * @param restartIfStopped come back when something other than Netlane stopped the tunnel (parent lock).
     */
    fun step(nowMs: Long, onScreen: String?, wanted: (String) -> Boolean, isUp: Boolean, restartIfStopped: Boolean = false): Action {
        if (onScreen != null && onScreen != front) {
            front = onScreen
            heldFor = null
        }
        noticeOutsideStop(nowMs, isUp, restartIfStopped)
        val app = front ?: return Action.None
        return if (wanted(app)) stay(nowMs, app, isUp) else leave(nowMs, isUp)
    }

    /** The user pressed Stop: stay off until another app comes to the front. */
    fun hold() {
        heldFor = front
        forgetTunnel()
    }

    private fun stay(nowMs: Long, app: String, isUp: Boolean): Action {
        leftAtMs = null
        if (isUp || startedAtMs != null || heldFor == app) return Action.None
        startedAtMs = nowMs
        wasUp = false
        return Action.Start
    }

    private fun leave(nowMs: Long, isUp: Boolean): Action {
        if (!isUp && startedAtMs == null) {
            leftAtMs = null
            return Action.None
        }
        val since = leftAtMs ?: nowMs.also { leftAtMs = it }
        if (nowMs - since < leaveGraceMs) return Action.None
        forgetTunnel()
        return Action.Stop
    }

    private fun noticeOutsideStop(nowMs: Long, isUp: Boolean, restartIfStopped: Boolean) {
        if (isUp) {
            wasUp = true
            return
        }
        val started = startedAtMs ?: return
        if (wasUp) {
            forgetTunnel()
            if (!restartIfStopped) heldFor = front
        } else if (nowMs - started >= startTimeoutMs) {
            forgetTunnel()
            heldFor = front
        }
    }

    private fun forgetTunnel() {
        startedAtMs = null
        wasUp = false
        leftAtMs = null
    }
}
