package com.babapps.netlane.vpn

import com.babapps.netlane.core.model.restartsAfterDeath
import com.babapps.netlane.core.model.locksTurnOff
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.core.model.autoStartActive
import com.babapps.netlane.core.model.isPaused
import com.babapps.netlane.data.AppGraph
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Owns the foreground notification and starts/stops [DnsVpnService].
 *
 * Why it exists (root cause, 2026-12-20): when Netlane's process dies, the kernel removes tun0 and Android's VPN manager
 * unbinds the VPN service (Vpn.interfaceRemoved → unbindService), so Android never restarts a VpnService by itself, even
 * with START_STICKY. A plain sticky service in the same process *is* restarted (seen in 1–4 s on Android 15 and the OP9).
 * So this service is the one Android brings back; on that restart it either re-creates the tunnel (user opted in to
 * "Auto-restart") or tells the user Netlane was stopped, instead of staying silently off.
 */
class TunnelKeeperService : Service() {
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val resumeIfDue = Runnable { resumeIfDue() }
    private var screenOnReceiver: android.content.BroadcastReceiver? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var statusJob: Job? = null
    private val watcher by lazy {
        AutoStartWatcher(this, scope, onStart = ::autoStart, onStop = ::autoStop, onAccessLost = ::accessLost)
    }

    override fun onCreate() {
        super.onCreate()
        isAlive = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        AppGraph.init(this)
        val fromNotification = intent?.getBooleanExtra(EXTRA_FROM_NOTIFICATION, false) == true
        val locked = AppGraph.config.config.value.locksTurnOff
        val asked = if (intent == null) "restarted by Android" else intent.action?.substringAfterLast('.') ?: "start"
        AppLog.i(TAG, "keeper: $asked${if (fromNotification) " from the notification" else ""}")
        if (fromNotification && locked && intent?.action in setOf(ACTION_STOP, ACTION_PAUSE)) {
            // An older notification's button, from before the parent lock was turned on.
            TunnelNotifications.refreshRunning(this)
            return START_STICKY
        }
        when (intent?.action) {
            ACTION_WATCH -> return watch()
            ACTION_STOP -> {
                stopPauseTimers()
                AppGraph.config.update { it.copy(enabled = false, pausedUntilMs = 0) }
                if (canWatch()) {
                    // Auto-start stays ready: off now, and on again when a chosen app is next opened.
                    takeTunnelDown()
                    return watch().also { watcher.hold() }
                }
                stopWatching()
                startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_STOP))
                stopEverything()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_OVER -> return pauseOver()
            ACTION_KEEP_PAUSE -> return keepPause()
            ACTION_PAUSE -> return pause(intent.getLongExtra(EXTRA_PAUSE_MS, DEFAULT_PAUSE_MS))
            null -> return if (intent == null) restartedAfterDeath() else startTunnel()
            else -> return startTunnel() // ACTION_RESUME, and a plain start from the app, tile or boot
        }
    }

    /** Switched on (or resumed): any pause is over. */
    private fun startTunnel(): Int {
        stopPauseTimers()
        stopWatching()
        if (AppGraph.config.config.value.pausedUntilMs != 0L) AppGraph.config.update { it.copy(pausedUntilMs = 0) }
        if (!goForeground()) return START_NOT_STICKY
        TunnelNotifications.clearStopped(this)
        startService(Intent(this, DnsVpnService::class.java))
        return START_STICKY
    }

    private fun canWatch(): Boolean =
        AppGraph.config.config.value.autoStartActive && VpnAccess.isApproved(this) && ForegroundApp.isAllowed(this)

    /** Auto-start: stay in the foreground, tunnel down, until a chosen app is opened. */
    private fun watch(): Int {
        if (!goForeground(TunnelNotifications.waiting(this))) return START_NOT_STICKY
        if (!canWatch()) { // settings changed since we were asked
            AppLog.i(TAG, "auto-start: can't watch, approved=${VpnAccess.isApproved(this)} usageAccess=${ForegroundApp.isAllowed(this)}")
            stopWatchingForGood()
            return START_NOT_STICKY
        }
        TunnelNotifications.clearStopped(this)
        watcher.start()
        isWatching = true
        if (statusJob == null) statusJob = scope.launch { TunnelControl.status.collect(::showAutoStartState) }
        return START_STICKY
    }

    private fun autoStart() {
        if (!TunnelControl.mayStart(this)) { // the other VPN is the user's choice
            AppLog.i(TAG, "auto-start: another VPN is in charge")
            showAutoStartState(TunnelStatus.Stopped)
            watcher.hold()
            return
        }
        startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_AUTO_START))
    }

    private fun autoStop() {
        AppLog.i(TAG, "auto-start: the chosen app was left")
        takeTunnelDown()
    }

    /** While watching, the notification follows the tunnel itself, whoever stopped it (us, Settings, another VPN). */
    private fun showAutoStartState(status: TunnelStatus) {
        val notification = if (status is TunnelStatus.Running) {
            TunnelNotifications.running(this)
        } else {
            TunnelNotifications.waiting(this, anotherVpn = VpnAccess.isAnotherOn(this))
        }
        TunnelNotifications.post(this, notification)
    }

    private fun takeTunnelDown() {
        startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_PAUSE))
    }

    private fun stopWatching() {
        if (!isWatching) return
        watcher.stop()
        statusJob?.cancel()
        statusJob = null
        isWatching = false
    }

    /** Usage access was switched off in Android's settings: say so, or Netlane would just silently stop turning on. */
    private fun accessLost() {
        AppLog.w(TAG, "auto-start: usage access is gone")
        stopWatchingForGood()
        TunnelNotifications.postAccessLost(this)
    }

    private fun stopWatchingForGood() {
        stopWatching()
        takeTunnelDown()
        stopEverything()
    }

    /** Take the tunnel down for [durationMs]; this service stays, showing "paused" and holding the resume alarm. */
    private fun pause(durationMs: Long): Int = pauseUntil(System.currentTimeMillis() + durationMs)

    /** The process is new, but the pause isn't: carry on with it, or end it if its time has passed. */
    private fun keepPause(): Int {
        val config = AppGraph.config.config.value
        if (config.isPaused(System.currentTimeMillis())) return pauseUntil(config.pausedUntilMs)
        if (config.enabled) return pauseOver()
        if (goForeground()) stopEverything() // switched off meanwhile; Android wants to see the notification once
        return START_NOT_STICKY
    }

    private fun pauseUntil(until: Long): Int {
        if (!AppGraph.config.config.value.enabled) {
            if (isWatching) return START_STICKY // an old notification's button; auto-start is in charge now
            stopSelf()
            return START_NOT_STICKY
        }
        AppGraph.config.update { it.copy(pausedUntilMs = until) }
        if (!goForeground(TunnelNotifications.paused(this, until))) return START_NOT_STICKY
        startService(Intent(this, DnsVpnService::class.java).setAction(DnsVpnService.ACTION_PAUSE))
        startPauseTimers(until)
        return START_STICKY
    }

    /**
     * Android gives an ordinary app's alarm a delivery window of several minutes (11 min seen on the OP9), and exact
     * alarms need a permission meant for alarm-clock apps. So: an in-process timer ends the pause on time while the
     * phone is awake, screen-on checks after a sleep, and the alarm is only the backstop.
     */
    private fun startPauseTimers(untilMs: Long) {
        handler.removeCallbacks(resumeIfDue)
        handler.postDelayed(resumeIfDue, (untilMs - System.currentTimeMillis()).coerceAtLeast(0))
        PauseAlarm.set(this, untilMs)
        if (screenOnReceiver == null) {
            val receiver = object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) = resumeIfDue()
            }
            registerReceiver(receiver, android.content.IntentFilter(Intent.ACTION_SCREEN_ON))
            screenOnReceiver = receiver
        }
    }

    private fun stopPauseTimers() {
        handler.removeCallbacks(resumeIfDue)
        PauseAlarm.cancel(this)
        screenOnReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenOnReceiver = null
    }

    private fun resumeIfDue() {
        val config = AppGraph.config.config.value
        if (config.enabled && config.pausedUntilMs != 0L && !config.isPaused(System.currentTimeMillis())) {
            pauseOver()
        }
    }

    private fun pauseOver(): Int {
        val isLocked = AppGraph.config.config.value.locksTurnOff
        val anotherVpn = VpnAccess.isAnotherOn(this)
        AppLog.i(TAG, "the pause is over, anotherVpn=$anotherVpn")
        if (!anotherVpn || isLocked) return startTunnel()
        // The user turned on another VPN during the pause: leave it on.
        stopPauseTimers()
        AppGraph.config.update { it.copy(enabled = false, pausedUntilMs = 0) }
        if (canWatch()) return watch()
        if (goForeground()) stopEverything() // Android wants to see the notification once, even for this
        return START_NOT_STICKY
    }

    /** Also called when the language is changed in Android's own settings, where our picker isn't involved. */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        TunnelNotifications.refreshOngoing(this)
    }

    override fun onDestroy() {
        isAlive = false
        stopPauseTimersQuietly()
        stopWatching()
        scope.cancel()
        super.onDestroy()
    }

    /** Leaves the alarm in place: if the process is going away mid-pause, the alarm still has to end the pause. */
    private fun stopPauseTimersQuietly() {
        handler.removeCallbacks(resumeIfDue)
        screenOnReceiver?.let { runCatching { unregisterReceiver(it) } }
        screenOnReceiver = null
    }

    /** Android restarted us after the process died. The tunnel is gone at this point. */
    private fun restartedAfterDeath(): Int {
        val config = AppGraph.config.config.value
        AppLog.i(TAG, "restarted after process death: enabled=${config.enabled} autoRestart=${config.autoRestart}")
        if (!config.enabled) {
            if (canWatch()) return watch()
            stopSelf()
            return START_NOT_STICKY
        }
        // Paused by the user: keep the pause, or end it now if its time already passed while we were dead.
        if (config.pausedUntilMs != 0L && VpnAccess.isApproved(this)) {
            return keepPause()
        }
        if (config.restartsAfterDeath && TunnelControl.mayStart(this) && goForeground()) {
            startService(Intent(this, DnsVpnService::class.java))
            return START_STICKY
        }
        AppGraph.config.update { it.copy(enabled = false) }
        if (canWatch()) return watch().also { TunnelNotifications.postStopped(this) }
        TunnelNotifications.postStopped(this)
        stopSelf()
        return START_NOT_STICKY
    }

    private fun goForeground(notification: android.app.Notification = TunnelNotifications.running(this)): Boolean =
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(TunnelNotifications.RUNNING_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            } else {
                startForeground(TunnelNotifications.RUNNING_ID, notification)
            }
            true
        } catch (e: IllegalStateException) {
            // Includes ForegroundServiceStartNotAllowedException.
            AppLog.w(TAG, "Android refused the foreground service", e)
            refused()
        } catch (e: SecurityException) {
            // The systemExempted type is only allowed while we are the VPN app, e.g. not after another VPN took over.
            AppLog.w(TAG, "Android refused the foreground service type", e)
            refused()
        }

    private fun refused(): Boolean {
        TunnelControl.report(this, TunnelStatus.Failed(com.babapps.netlane.R.string.home_failed_background))
        stopSelf()
        return false
    }

    private fun stopEverything() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val ACTION_STOP = "com.babapps.netlane.KEEPER_STOP"
        const val ACTION_PAUSE = "com.babapps.netlane.KEEPER_PAUSE"
        const val ACTION_RESUME = "com.babapps.netlane.KEEPER_RESUME"
        const val ACTION_PAUSE_OVER = "com.babapps.netlane.KEEPER_PAUSE_OVER"
        const val ACTION_KEEP_PAUSE = "com.babapps.netlane.KEEPER_KEEP_PAUSE"
        const val ACTION_WATCH = "com.babapps.netlane.KEEPER_WATCH"
        const val EXTRA_PAUSE_MS = "pauseMs"
        const val EXTRA_FROM_NOTIFICATION = "fromNotification"
        private const val DEFAULT_PAUSE_MS = 15 * 60_000L
        private const val TAG = "Netlane"

        /** The service exists, so a start is under way or done (also when Android restarted it by itself). */
        @Volatile
        var isAlive = false
            private set

        /** Auto-start is watching for its apps. */
        @Volatile
        var isWatching = false
            private set

        /** Used when Android starts the VPN directly (always-on): the keeper must hold the notification. */
        fun ensureRunning(context: Context) {
            try {
                context.startForegroundService(Intent(context, TunnelKeeperService::class.java))
            } catch (e: IllegalStateException) { // ForegroundServiceStartNotAllowedException (API 31+) is an IllegalStateException
                AppLog.w(TAG, "could not start the keeper from the background", e)
            }
        }
    }
}
