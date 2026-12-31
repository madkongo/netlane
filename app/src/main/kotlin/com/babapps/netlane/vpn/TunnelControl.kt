package com.babapps.netlane.vpn

import com.babapps.netlane.core.model.LeftOnAction
import com.babapps.netlane.core.model.isPaused
import com.babapps.netlane.core.model.leftOnAction
import com.babapps.netlane.core.model.locksTurnOff
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.quicksettings.TileService
import com.babapps.netlane.core.model.autoStartActive
import com.babapps.netlane.diag.AppLog
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface TunnelStatus {
    data object Stopped : TunnelStatus
    data class Running(val sinceMs: Long) : TunnelStatus
    /** [message]: a string resource, so Home shows it in the language on screen. */
    data class Failed(@androidx.annotation.StringRes val message: Int) : TunnelStatus
}

/** Starting and stopping the tunnel from the UI, the tile and the boot receiver. */
object TunnelControl {
    private const val PREFS = "tunnel"
    private const val KEY_UPDATE = "last_update"
    private val state = MutableStateFlow<TunnelStatus>(TunnelStatus.Stopped)
    val status: StateFlow<TunnelStatus> = state.asStateFlow()
    val isRunning: Boolean get() = state.value is TunnelStatus.Running

    /**
     * Netlane may start by itself: the user approved it as their VPN, and no other VPN is on. With a parent lock it may
     * take over from another VPN, or the lock would be easy to get around. Only looks.
     */
    fun mayStart(context: Context): Boolean = VpnAccess.isApproved(context) &&
        (com.babapps.netlane.data.AppGraph.config.config.value.locksTurnOff || !VpnAccess.isAnotherOn(context))

    /** False if Android refused (e.g. a start from the background it doesn't allow). */
    fun start(context: Context): Boolean = startKeeper(context, action = null)

    /** After an update, a restart of the phone or a force-stop: the pause goes on, and still ends on time. */
    fun keepPause(context: Context): Boolean = startKeeper(context, TunnelKeeperService.ACTION_KEEP_PAUSE)

    private fun startKeeper(context: Context, action: String?): Boolean = try {
        context.startForegroundService(Intent(context, TunnelKeeperService::class.java).setAction(action))
        hasAskedToStart = true
        true
    } catch (e: IllegalStateException) { // ForegroundServiceStartNotAllowedException on Android 12+
        AppLog.w("Netlane", "Android refused to start Netlane", e)
        false
    }

    /** Opening the app after a pause's time has passed (e.g. the phone slept through the alarm): resume now. */
    fun resumeIfPauseOver(context: Context) {
        val config = com.babapps.netlane.data.AppGraph.config.config.value
        val over = config.enabled && config.pausedUntilMs != 0L && config.pausedUntilMs <= System.currentTimeMillis()
        if (over && mayStart(context)) start(context)
    }

    private var hasCheckedLeftOn = false

    /** The keeper was asked to start in this process; the tunnel may not have reported Running yet. */
    private var hasAskedToStart = false

    /**
     * First opening of the app in a new process: the settings may say "on" while nothing runs, because the app was
     * force-stopped or killed without a restart. Home would then show "Connecting" for ever. Follow the
     * "Restart after a crash" setting, as the keeper does when Android restarts it: start again, or show Off.
     */
    fun recoverIfLeftOn(context: Context) {
        if (hasCheckedLeftOn) return
        hasCheckedLeftOn = true
        val config = com.babapps.netlane.data.AppGraph.config.config.value
        val isUpOrStarting = hasAskedToStart || TunnelKeeperService.isAlive || state.value !is TunnelStatus.Stopped
        val isAfterUpdate = takeUpdate(context)
        val now = System.currentTimeMillis()
        // Another VPN doesn't matter yet while paused: the keeper looks again when the pause is over.
        val isAllowed = if (config.isPaused(now)) VpnAccess.isApproved(context) else mayStart(context)
        val action = config.leftOnAction(now, isUpOrStarting, isAllowed, isAfterUpdate)
        if (action != LeftOnAction.None) AppLog.i("Netlane", "opened, on but not running: $action (after an update: $isAfterUpdate)")
        when (action) {
            LeftOnAction.None -> Unit
            LeftOnAction.Start -> if (!start(context)) switchOff()
            LeftOnAction.KeepPause -> if (!keepPause(context)) switchOff()
            LeftOnAction.TurnOff -> switchOff()
        }
    }

    /** True once after each update (or install) of the app: for whoever sees it first, the boot receiver or the opened app. */
    internal fun takeUpdate(context: Context): Boolean {
        val installed = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_UPDATE, 0) == installed) return false
        prefs.edit { putLong(KEY_UPDATE, installed) }
        return true
    }

    private fun switchOff() {
        com.babapps.netlane.data.AppGraph.config.update { it.copy(enabled = false, pausedUntilMs = 0) }
    }

    fun stop(context: Context) {
        context.startService(Intent(context, TunnelKeeperService::class.java).setAction(TunnelKeeperService.ACTION_STOP))
    }

    /**
     * Start or stop watching for auto-start apps to match the settings. Safe to call any time; does nothing while
     * Netlane is switched on by hand.
     */
    fun syncAutoStart(context: Context) {
        val config = com.babapps.netlane.data.AppGraph.config.config.value
        if (config.enabled) return
        val watch = config.autoStartActive && VpnAccess.isApproved(context) && ForegroundApp.isAllowed(context)
        if (watch == TunnelKeeperService.isWatching) {
            if (watch) TunnelNotifications.refreshOngoing(context) // another VPN may have come or gone
            return
        }
        if (watch) startKeeper(context, TunnelKeeperService.ACTION_WATCH) else stop(context)
    }

    internal fun report(context: Context, status: TunnelStatus) {
        val before = state.value
        if (before.javaClass != status.javaClass) {
            val why = if (status is TunnelStatus.Failed) " (${context.resources.getResourceEntryName(status.message)})" else ""
            AppLog.i("Netlane", "tunnel: ${before.javaClass.simpleName} -> ${status.javaClass.simpleName}$why")
        }
        state.value = status
        TileService.requestListeningState(context, ComponentName(context, DnsTileService::class.java))
    }
}
