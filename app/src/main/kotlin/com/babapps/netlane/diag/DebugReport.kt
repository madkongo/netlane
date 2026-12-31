package com.babapps.netlane.diag

import android.content.Context
import android.net.VpnService
import android.os.Build
import android.os.PowerManager
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.vpn.PrivateDnsCheck
import com.babapps.netlane.vpn.TunnelControl
import java.time.Instant

/** What the user shares when something is wrong: the phone, the settings without anything private, the last crash and the log. */
object DebugReport {
    /** Off the main thread: reads files. */
    fun build(context: Context): String = buildString {
        appendLine("Netlane ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) ${BuildConfig.FLAVOR} ${BuildConfig.BUILD_TYPE}")
        appendLine("Report made: ${Instant.now()}")
        appendLine("Phone: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        appendLine("\n== State")
        appendLine("status=${TunnelControl.status.value.javaClass.simpleName}")
        appendLine("vpnApproved=${VpnService.prepare(context) == null}")
        appendLine("privateDnsSetByHand=${PrivateDnsCheck.strictHost(context) != null}")
        val power = context.getSystemService(PowerManager::class.java)
        appendLine("batteryUnrestricted=${power.isIgnoringBatteryOptimizations(context.packageName)} batterySaver=${power.isPowerSaveMode}")
        appendLine("\n== Settings")
        settings(AppGraph.config.config.value).forEach { appendLine(it) }
        section("Last crash", AppLog.lastCrash())
        section("Log", AppLog.read())
    }

    private fun StringBuilder.section(title: String, text: String) {
        appendLine("\n== $title")
        appendLine(text.ifBlank { "(none)" })
    }

    private fun settings(config: AppConfig): List<String> {
        val own = config.appRules.values
        return listOf(
            "on=${config.enabled} pausedUntil=${config.pausedUntilMs}",
            "mainServer=${server(config.defaultProfileId)} backupServer=${config.backupProfileId?.let(::server)}",
            "ownServers=${config.customProfiles.map { it.transport.javaClass.simpleName }}",
            "appRules=${own.size} blocked=${own.count { it == AppChoice.Block }} leftOut=${own.count { it == AppChoice.Bypass }}",
            "networkRules=${config.networkRules.size}",
            "autoStart=${config.autoStart} autoStartApps=${config.autoStartApps.size}",
            "startOnBoot=${config.startOnBoot} autoRestart=${config.autoRestart} parentLock=${config.parentLock != null}",
            "keepLog=${config.logQueries} checkUpdates=${config.checkUpdates}",
        )
    }

    private fun server(id: String): String = BuiltInServers.idForLog(id)
}
