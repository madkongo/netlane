package com.babapps.netlane.diag

import android.app.ActivityManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.core.store.ConfigLog
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.vpn.ForegroundApp
import com.babapps.netlane.vpn.PrivateDnsCheck
import com.babapps.netlane.vpn.TunnelControl
import com.babapps.netlane.vpn.TunnelKeeperService
import com.babapps.netlane.vpn.VpnAccess
import java.time.Instant
import java.time.OffsetDateTime

/** What the user shares when something is wrong: the phone, the settings without anything private, the last crash and the log. */
object DebugReport {
    /** Off the main thread: reads files. */
    fun build(context: Context): String = buildString {
        appendLine("Netlane ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.FLAVOR} ${BuildConfig.BUILD_TYPE}")
        appendLine("Report made: ${Instant.now()}, on the phone ${OffsetDateTime.now()}") // the log uses the phone's time
        appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ${Build.DISPLAY}")
        appendLine("\n== State")
        appendLine("status=${TunnelControl.status.value.javaClass.simpleName}")
        appendLine("vpnApproved=${VpnAccess.isApproved(context)} anotherVpn=${VpnAccess.isAnotherOn(context)}")
        appendLine("privateDnsSetByHand=${PrivateDnsCheck.strictHost(context) != null}")
        appendLine("usageAccess=${ForegroundApp.isAllowed(context)} watching=${TunnelKeeperService.isWatching}")
        appendLine("notifications=${context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()}")
        appendLine("network: ${AppGraph.networks.describe()}")
        appendLine("serversDown=${AppGraph.health.down.value.map(AppGraph::serverForLog)}")
        appendLine("phoneUpMinutes=${SystemClock.elapsedRealtime() / 60_000} appUpMinutes=${(SystemClock.elapsedRealtime() - Process.getStartElapsedRealtime()) / 60_000}")
        appendLine("backgroundRestricted=${context.getSystemService(ActivityManager::class.java).isBackgroundRestricted}")
        val power = context.getSystemService(PowerManager::class.java)
        appendLine("batteryUnrestricted=${power.isIgnoringBatteryOptimizations(context.packageName)} batterySaver=${power.isPowerSaveMode}")
        appendLine("\n== Settings")
        ConfigLog.describe(AppGraph.config.config.value).forEach { appendLine(it) }
        section("Why Android ended Netlane", ExitReasons.read(context))
        section("Last crash", AppLog.lastCrash())
        section("Last problem with the settings", AppLog.lastProblem())
        section("Log", AppLog.read())
    }

    private fun StringBuilder.section(title: String, text: String) {
        appendLine("\n== $title")
        appendLine(text.ifBlank { "(none)" })
    }
}
