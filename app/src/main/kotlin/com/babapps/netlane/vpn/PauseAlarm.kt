package com.babapps.netlane.vpn

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * Wakes the keeper when a pause ends. A while-idle alarm, so Doze can't hold it back by much, and one that may
 * start a foreground service. It needs no exact-alarm permission; Android may fire it a little late.
 */
object PauseAlarm {
    fun set(context: Context, atMs: Long) {
        context.getSystemService(AlarmManager::class.java).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMs, intent(context))
    }

    fun cancel(context: Context) = context.getSystemService(AlarmManager::class.java).cancel(intent(context))

    private fun intent(context: Context): PendingIntent = PendingIntent.getForegroundService(
        context,
        REQUEST_CODE,
        Intent(context, TunnelKeeperService::class.java).setAction(TunnelKeeperService.ACTION_PAUSE_OVER),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private const val REQUEST_CODE = 7
}
