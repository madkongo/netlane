package com.babapps.netlane.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.res.stringResource
import com.babapps.netlane.R
import com.babapps.netlane.core.model.LockedAction
import com.babapps.netlane.core.model.ParentLock

/**
 * Runs an action now, or first asks for the parent PIN when the lock guards it. One right PIN unlocks the app until it
 * leaves the screen.
 */
interface PinGate {
    fun check(action: LockedAction, run: () -> Unit)

    /** The parent just chose the PIN, so there's no need to ask for it again straight away. */
    fun unlock()
}

/** No lock: everything runs straight away. MainActivity provides the real gate. */
val LocalPinGate = staticCompositionLocalOf<PinGate> {
    object : PinGate {
        override fun check(action: LockedAction, run: () -> Unit) = run()
        override fun unlock() = Unit
    }
}

/**
 * Netlane opened another screen on purpose (file picker, Android settings). Leaving for it doesn't lock the app, unless
 * the trip takes longer than [MAX_MS]: then the phone may have changed hands.
 */
object ExternalTrip {
    private const val MAX_MS = 2 * 60_000L
    private const val LEAVE_WINDOW_MS = 5_000L
    private var startedAtMs = 0L

    fun start() {
        startedAtMs = System.currentTimeMillis()
    }

    /** Called when Netlane leaves the screen: true if that is the trip that just started. */
    fun isLeaving(nowMs: Long = System.currentTimeMillis()): Boolean = nowMs - startedAtMs in 0..LEAVE_WINDOW_MS

    /** Called when Netlane is back: true if the trip was short enough to stay unlocked. Ends the trip. */
    fun endedInTime(nowMs: Long = System.currentTimeMillis()): Boolean {
        val inTime = startedAtMs != 0L && nowMs - startedAtMs <= MAX_MS
        startedAtMs = 0L
        return inTime
    }
}

/** Asks for the PIN in a dialog, then runs the action that was waiting for it. */
@Composable
fun PinDialog(lock: ParentLock, onUnlock: () -> Unit, onDismiss: () -> Unit) {
    BabaDialog(title = stringResource(R.string.lock_parent_pin), onDismiss = onDismiss) {
        PinEntry(lock, onUnlock, buttonText = stringResource(R.string.lock_ok))
    }
}
