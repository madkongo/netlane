package com.babapps.netlane.vpn

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.core.model.isPaused
import com.babapps.netlane.core.model.startsOnBoot
import com.babapps.netlane.data.AppGraph

/** Turns the tunnel back on after a reboot or an app update, if it was on and the user already approved the VPN. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AppGraph.init(context)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) TunnelControl.takeUpdate(context)
        val config = AppGraph.config.config.value
        val wanted = when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> config.enabled && config.startsOnBoot
            Intent.ACTION_MY_PACKAGE_REPLACED -> config.enabled
            else -> false
        }
        AppLog.i("Netlane", "${intent.action?.substringAfterLast('.')}: on=${config.enabled} startOnBoot=${config.startsOnBoot} approved=${VpnAccess.isApproved(context)} anotherVpn=${VpnAccess.isAnotherOn(context)}")
        if (!wanted) {
            val mayWatch = intent.action == Intent.ACTION_MY_PACKAGE_REPLACED || config.startsOnBoot
            if (mayWatch) TunnelControl.syncAutoStart(context) // does nothing unless auto-start is set up
            return
        }
        if (config.isPaused(System.currentTimeMillis()) && VpnAccess.isApproved(context)) {
            TunnelControl.keepPause(context)
            return
        }
        if (!TunnelControl.mayStart(context)) {
            AppLog.i("Netlane", "not approved, or another VPN is on; not starting")
            return
        }
        TunnelControl.start(context)
    }
}
