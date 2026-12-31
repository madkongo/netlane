package com.babapps.netlane.debug

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.babapps.netlane.R

/** Debug-only control: a plain sticky foreground service, to compare restart-after-death with the VPN service. */
class ProbeStickyService : Service() {
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Log.i("Netlane", "probe onStartCommand intent=$intent flags=$flags startId=$startId")
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("probe", "Probe", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "probe").setSmallIcon(R.drawable.ic_tile).setContentTitle("probe").build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) else startForeground(2, n)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
