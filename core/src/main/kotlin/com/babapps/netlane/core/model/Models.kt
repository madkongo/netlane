package com.babapps.netlane.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How a server is reached. Bootstrap IPs let a DoH/DoT host name be found without asking DNS. */
@Serializable
sealed interface Transport {
    @Serializable
    @SerialName("doh")
    data class Doh(val url: String, val bootstrap: List<String> = emptyList()) : Transport

    @Serializable
    @SerialName("dot")
    data class Dot(val host: String, val port: Int = 853, val bootstrap: List<String> = emptyList()) : Transport

    @Serializable
    @SerialName("plain")
    data class Plain(val servers: List<String>, val port: Int = 53) : Transport

    /** Whatever DNS servers the current network hands out (usually the router). Usually unencrypted. */
    @Serializable
    @SerialName("network")
    data object Network : Transport
}

@Serializable
data class ServerProfile(
    val id: String,
    val name: String,
    val transport: Transport,
    val description: String = "",
)

/** What one app uses. */
@Serializable
sealed interface AppChoice {
    @Serializable
    @SerialName("default")
    data object Default : AppChoice

    @Serializable
    @SerialName("profile")
    data class UseProfile(val profileId: String) : AppChoice

    /** Left out of the tunnel: the app keeps the network's own DNS. */
    @Serializable
    @SerialName("bypass")
    data object Bypass : AppChoice

    /** Every lookup gets "no such site", so the app can't reach anything by name. */
    @Serializable
    @SerialName("block")
    data object Block : AppChoice
}

/** Choices Netlane makes for an app until the user picks something else. */
object AutoRules {
    /** Wireless Android Auto refuses to connect while a VPN covers it ("error 21"); left out of the tunnel. */
    const val ANDROID_AUTO = "com.google.android.projection.gearhead"

    val defaults: Map<String, AppChoice> = mapOf(ANDROID_AUTO to AppChoice.Bypass)
}

/** What [pkg] uses: the user's choice, else Netlane's own default for it, else the default server. */
fun AppConfig.choiceFor(pkg: String): AppChoice = appRules[pkg] ?: AutoRules.defaults[pkg] ?: AppChoice.Default

/** The app's look: follow the phone, or always light or dark. */
@Serializable
enum class ThemeMode {
    @SerialName("system") System,
    @SerialName("light") Light,
    @SerialName("dark") Dark,
}

/** Everything the user sets. Rules are keyed by package name so they survive reinstalls (uids can change). */
@Serializable
data class AppConfig(
    val enabled: Boolean = false,
    val defaultProfileId: String = BuiltInServers.DEFAULT_ID,
    val customProfiles: List<ServerProfile> = emptyList(),
    val appRules: Map<String, AppChoice> = emptyMap(),
    val startOnBoot: Boolean = true,
    val logQueries: Boolean = true,
    /** Opt-in: bring the tunnel back after Android kills Netlane's process (see TunnelKeeperService). */
    val autoRestart: Boolean = false,
    /** Play prominent disclosure: the user agreed to the VPN explanation (asked again after a decline). */
    val vpnDisclosureAccepted: Boolean = false,
    /** Play User Data policy: the user agreed to Netlane reading the list of installed apps. */
    val appListDisclosureAccepted: Boolean = false,
    /** First-run walkthrough finished (or skipped). */
    val onboardingDone: Boolean = false,
    /** Use the phone's wallpaper colours (Material You, Android 12+) instead of Netlane's own blue. */
    val useDynamicColor: Boolean = false,
    /** Light, dark, or whatever the phone is set to. */
    val theme: ThemeMode = ThemeMode.System,
    /** While Netlane is on, pause it until this time (epoch ms); 0 = not paused. */
    val pausedUntilMs: Long = 0,
    /** Server to use while the chosen one isn't answering (blocked network, outage). null = no backup. */
    val backupProfileId: String? = null,
    /** Swap the main server by network (mobile data, any Wi-Fi, a named Wi-Fi). Apps with their own server keep it. */
    val networkRules: List<NetworkRule> = emptyList(),
    /** TTL handed to the system resolver when apps use different servers (0 = the system never caches). */
    val ttlCapSeconds: Long = 0,
    /** Which phone wrote these settings, to spot a restore from Android's backup on a new phone. */
    val deviceKey: String? = null,
    /** Parent lock: a PIN to open Netlane; null when off. */
    val parentLock: ParentLock? = null,
    /** Experimental: on only while certain apps are on screen. Works while [enabled] is false. */
    val autoStart: AutoStartMode = AutoStartMode.Off,
    /** The apps for [AutoStartMode.Picked]. */
    val autoStartApps: Set<String> = emptySet(),
    /** Play User Data policy: the user agreed to Netlane seeing which app is on screen (Usage access). */
    val usageDisclosureAccepted: Boolean = false,
    /** Look for a new version on GitHub once a day. Not used in the F-Droid build, which has no updater. */
    val checkUpdates: Boolean = true,
    /** The user is collecting a debug log. */
    val debugLog: Boolean = false,
    /** The version code whose "What's new" this phone has seen; 0 before the notes existed. */
    val notesSeenFor: Int = 0,
) {
    val allProfiles: List<ServerProfile> get() = BuiltInServers.all + customProfiles
}

/** On, but paused for a while from the notification: apps use the network's DNS until [AppConfig.pausedUntilMs]. */
fun AppConfig.isPaused(nowMs: Long): Boolean = enabled && pausedUntilMs > nowMs

/** Which networks a [NetworkRule] applies to. */
@Serializable
sealed interface NetworkMatch {
    @Serializable
    @SerialName("mobile")
    data object Mobile : NetworkMatch

    @Serializable
    @SerialName("any-wifi")
    data object AnyWifi : NetworkMatch

    @Serializable
    @SerialName("wifi")
    data class Wifi(val ssid: String) : NetworkMatch
}

@Serializable
data class NetworkRule(val match: NetworkMatch, val profileId: String)

/** The network the phone is on. [ssid] is null when Android won't tell (no location permission). */
data class CurrentNetwork(val kind: Kind, val ssid: String? = null) {
    enum class Kind { WIFI, MOBILE, OTHER }

    companion object {
        val MOBILE = CurrentNetwork(Kind.MOBILE)
        val OTHER = CurrentNetwork(Kind.OTHER)

        /** Android reports SSIDs in quotes, and "<unknown ssid>" when it hides the name. */
        fun wifi(ssid: String?) = CurrentNetwork(Kind.WIFI, ssid?.removeSurrounding("\"")?.takeIf { it.isNotEmpty() && it != "<unknown ssid>" })
    }
}

/** The main server on [network]: a named Wi-Fi rule, then any Wi-Fi, then mobile data, else [AppConfig.defaultProfileId]. */
fun AppConfig.defaultFor(network: CurrentNetwork, known: Set<String>? = null): String {
    fun usable(rule: NetworkRule?) = rule?.profileId?.takeIf { known == null || it in known }
    val rule = when (network.kind) {
        CurrentNetwork.Kind.WIFI ->
            usable(networkRules.firstOrNull { (it.match as? NetworkMatch.Wifi)?.ssid == network.ssid && network.ssid != null })
                ?: usable(networkRules.firstOrNull { it.match == NetworkMatch.AnyWifi })
        CurrentNetwork.Kind.MOBILE -> usable(networkRules.firstOrNull { it.match == NetworkMatch.Mobile })
        CurrentNetwork.Kind.OTHER -> null
    }
    return rule ?: defaultProfileId
}
