package com.babapps.netlane.vpn

import com.babapps.netlane.core.model.locksTurnOff
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import com.babapps.netlane.core.engine.AutoStartPolicy
import com.babapps.netlane.core.engine.AutoStartPolicy.Action
import com.babapps.netlane.core.model.autoStartActive
import com.babapps.netlane.core.model.autoStartsFor
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.diag.AppLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Experimental auto-start: while it runs, looks once a second at which app is on screen and asks for the tunnel to go
 * up or down. Runs inside [TunnelKeeperService], because Android only lets an app start its VPN from the background
 * while it already has a foreground service. Sleeps while the screen is off, leaving the tunnel as it was: music and
 * downloads of a chosen app keep their server.
 */
class AutoStartWatcher(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onStart: () -> Unit,
    private val onStop: () -> Unit,
    /** Usage access was taken away: nothing left to watch with. */
    private val onAccessLost: () -> Unit,
) {
    private val policy = AutoStartPolicy()
    private val foreground = ForegroundApp(context)
    private val screenOn = MutableStateFlow(context.getSystemService(PowerManager::class.java).isInteractive)
    private var job: Job? = null
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            screenOn.value = i.action == Intent.ACTION_SCREEN_ON
        }
    }

    val isRunning: Boolean get() = job != null

    fun start() {
        if (job != null) return
        context.registerReceiver(
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_SCREEN_OFF) },
        )
        job = scope.launch { watch() }
    }

    fun stop() {
        job?.cancel() ?: return
        job = null
        runCatching { context.unregisterReceiver(screenReceiver) }
    }

    /** The user pressed Stop while a chosen app is open. */
    fun hold() = policy.hold()

    private suspend fun watch() {
        var wasHeld = false
        while (true) {
            if (!policy.isLeaving) screenOn.first { it }
            if (!withContext(Dispatchers.Default) { ForegroundApp.isAllowed(context) }) {
                onAccessLost()
                return
            }
            val (onScreen, homeApp) = withContext(Dispatchers.Default) { foreground.current() to ForegroundApp.homeApp(context) }
            val config = AppGraph.config.config.value
            if (config.autoStartActive) {
                val action = policy.step(
                    nowMs = android.os.SystemClock.elapsedRealtime(),
                    onScreen = onScreen,
                    wanted = { config.autoStartsFor(it, homeApp) },
                    isUp = TunnelControl.isRunning,
                    restartIfStopped = config.locksTurnOff,
                )
                if (action == Action.Start) AppLog.note(TAG, "auto-start: $onScreen is open")
                if (policy.isHeld && !wasHeld) AppLog.i(TAG, "auto-start: stays off until another app is opened")
                wasHeld = policy.isHeld
                when (action) {
                    Action.Start -> onStart()
                    Action.Stop -> onStop()
                    Action.None -> Unit
                }
            }
            delay(LOOK_EVERY_MS)
        }
    }

    private companion object {
        const val TAG = "Netlane"
        const val LOOK_EVERY_MS = 1_000L
    }
}
