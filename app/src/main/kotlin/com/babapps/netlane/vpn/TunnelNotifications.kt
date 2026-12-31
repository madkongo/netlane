package com.babapps.netlane.vpn

import com.babapps.netlane.core.model.locksTurnOff
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import com.babapps.netlane.diag.AppLog
import java.util.Date
import com.babapps.netlane.R
import com.babapps.netlane.core.model.autoStartActive
import com.babapps.netlane.core.model.isPaused
import com.babapps.netlane.i18n.LocalizedContext
import com.babapps.netlane.ui.MainActivity

/** The "Netlane is on" notification, and the one shown when Android stopped Netlane. */
object TunnelNotifications {
    const val RUNNING_ID = 1
    private const val STOPPED_ID = 2
    private const val CHANNEL_RUNNING = "running"

    /** Up to 0.9.3. It put a dot on the app icon, and Android ignores that change on a channel that already exists. */
    private const val OLD_CHANNEL_RUNNING = "tunnel"
    private const val CHANNEL_ALERTS = "alerts"
    private const val PAUSE_REQUEST_BASE = 100

    fun running(context: Context): Notification {
        val text = createChannels(context)
        val stop = PendingIntent.getService(
            context, 1,
            Intent(context, TunnelKeeperService::class.java).setAction(TunnelKeeperService.ACTION_STOP).fromNotification(),
            PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(text.getString(R.string.notif_on_title))
            .setContentText(text.getString(R.string.notif_on_text))
            .setContentIntent(openApp(context))
            .apply {
                // Parent lock: no way to switch Netlane off from the notification.
                if (!isLocked()) {
                    // Started by auto-start: Stop is the pause, until the next chosen app is opened.
                    if (!isAutoStart()) {
                        addAction(Notification.Action.Builder(null, text.getString(R.string.notif_pause_15), pauseIntent(context, 15)).build())
                        addAction(Notification.Action.Builder(null, text.getString(R.string.notif_pause_60), pauseIntent(context, 60)).build())
                    }
                    addAction(Notification.Action.Builder(null, text.getString(R.string.notif_stop), stop).build())
                }
            }
            .setOngoing(true)
            .build()
    }

    /** Shown while auto-start waits for a chosen app. Android requires a notification for this. */
    fun waiting(context: Context, anotherVpn: Boolean = false): Notification {
        val text = createChannels(context)
        return Notification.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(text.getString(R.string.notif_waiting_title))
            .setContentText(text.getString(if (anotherVpn) R.string.notif_waiting_other_vpn else R.string.common_turns_on_with_app))
            .setContentIntent(openApp(context))
            .setOngoing(true)
            .build()
    }

    /** Replace the foreground service's notification. */
    fun post(context: Context, notification: Notification) =
        context.getSystemService(NotificationManager::class.java).notify(RUNNING_ID, notification)

    private fun isAutoStart(): Boolean = com.babapps.netlane.data.AppGraph.config.config.value.autoStartActive

    /** Shown while paused from the notification; Netlane resumes by itself at [untilMs]. */
    fun paused(context: Context, untilMs: Long): Notification {
        val text = createChannels(context)
        val time = DateFormat.getTimeFormat(text).format(Date(untilMs))
        return Notification.Builder(context, CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(text.getString(R.string.notif_paused_title))
            .setContentText(text.getString(R.string.notif_paused_text, time))
            .setWhen(untilMs)
            .setShowWhen(true)
            .setUsesChronometer(true)
            .setChronometerCountDown(true)
            .setContentIntent(openApp(context))
            .addAction(Notification.Action.Builder(null, text.getString(R.string.notif_resume), keeperIntent(context, TunnelKeeperService.ACTION_RESUME, 2)).build())
            .addAction(Notification.Action.Builder(null, text.getString(R.string.notif_stop), keeperIntent(context, TunnelKeeperService.ACTION_STOP, 1)).build())
            .setOngoing(true)
            .build()
    }

    private fun pauseIntent(context: Context, minutes: Long): PendingIntent = PendingIntent.getService(
        context,
        PAUSE_REQUEST_BASE + minutes.toInt(),
        Intent(context, TunnelKeeperService::class.java)
            .setAction(TunnelKeeperService.ACTION_PAUSE)
            .putExtra(TunnelKeeperService.EXTRA_PAUSE_MS, minutes * 60_000L)
            .fromNotification(),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun keeperIntent(context: Context, action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        context,
        requestCode,
        Intent(context, TunnelKeeperService::class.java).setAction(action).fromNotification(),
        PendingIntent.FLAG_IMMUTABLE,
    )

    private fun Intent.fromNotification(): Intent = putExtra(TunnelKeeperService.EXTRA_FROM_NOTIFICATION, true)

    private fun isLocked(): Boolean = com.babapps.netlane.data.AppGraph.config.config.value.locksTurnOff

    /** Re-post the running notification, e.g. after the parent lock is turned on or off. */
    fun refreshRunning(context: Context) {
        if (!TunnelControl.isRunning) return
        context.getSystemService(NotificationManager::class.java).notify(RUNNING_ID, running(context))
    }

    /** Re-post whichever ongoing notification is showing (on, paused or waiting): the language changed, or another VPN came or went. */
    fun refreshOngoing(context: Context) {
        val config = com.babapps.netlane.data.AppGraph.config.config.value
        val notification = when {
            config.enabled && config.isPaused(System.currentTimeMillis()) -> paused(context, config.pausedUntilMs)
            TunnelControl.isRunning -> running(context)
            TunnelKeeperService.isWatching -> waiting(context, anotherVpn = VpnAccess.isAnotherOn(context))
            else -> return
        }
        post(context, notification)
    }

    /** Shown when Android killed Netlane and the user hasn't opted in to automatic restarts. */
    fun postStopped(context: Context) {
        val text = createChannels(context)
        val notification = Notification.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(text.getString(R.string.notif_stopped_title))
            .setContentText(text.getString(R.string.notif_stopped_text))
            .setStyle(Notification.BigTextStyle().bigText(text.getString(R.string.notif_stopped_long)))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(STOPPED_ID, notification)
    }

    /** Auto-start can't work any more because Usage access was switched off. */
    fun postAccessLost(context: Context) {
        val text = createChannels(context)
        val notification = Notification.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_tile)
            .setContentTitle(text.getString(R.string.notif_access_lost_title))
            .setContentText(text.getString(R.string.notif_access_lost_text))
            .setContentIntent(openApp(context))
            .setAutoCancel(true)
            .build()
        context.getSystemService(NotificationManager::class.java).notify(STOPPED_ID, notification)
    }

    fun clearStopped(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(STOPPED_ID)

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    /**
     * Creates (or renames, after a language change) the channels, and returns the context to read notification text
     * from: in the language picked in Netlane, which a service's own context does not follow.
     */
    private fun createChannels(context: Context): Context {
        val text = LocalizedContext.of(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        // Someone who silenced or hid the old channel keeps that choice.
        val importance = nm.getNotificationChannel(OLD_CHANNEL_RUNNING)?.importance ?: NotificationManager.IMPORTANCE_LOW
        val running = NotificationChannel(CHANNEL_RUNNING, text.getString(R.string.notif_channel_running), importance)
        running.setShowBadge(false) // it is there all the time: a dot would look like something needs attention
        nm.createNotificationChannel(running)
        deleteOldChannel(nm)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ALERTS, text.getString(R.string.notif_channel_alerts), NotificationManager.IMPORTANCE_DEFAULT))
        return text
    }

    private fun deleteOldChannel(nm: NotificationManager) {
        if (nm.getNotificationChannel(OLD_CHANNEL_RUNNING) == null) return
        try {
            nm.deleteNotificationChannel(OLD_CHANNEL_RUNNING)
        } catch (e: SecurityException) {
            // Android refuses while a foreground service still shows it; the next notification tries again.
            AppLog.w("Netlane", "old notification channel still in use", e)
        }
    }
}
