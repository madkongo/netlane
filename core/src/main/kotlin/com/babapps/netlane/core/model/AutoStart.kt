package com.babapps.netlane.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Experimental: Netlane switches itself on while certain apps are on screen, and off again after. */
@Serializable
enum class AutoStartMode {
    @SerialName("off") Off,

    /** Any app except the home screen. */
    /** Retired 2026-12-23: loads as [Picked], see [withMarkedAutoStart]. */
    @SerialName("any") AnyApp,

    /** Retired 2026-12-23 (one list, marked on the Apps page): loads as [Picked], see [withMarkedAutoStart]. */
    @SerialName("own-server") OwnServer,

    /** Only [AppConfig.autoStartApps]. */
    @SerialName("picked") Picked,
}

/** Should Netlane be on while [pkg] is on screen? Apps left out of the tunnel never need it. */
fun AppConfig.autoStartsFor(pkg: String, homeApp: String?): Boolean {
    if (choiceFor(pkg) == AppChoice.Bypass) return false
    return when (autoStart) {
        AutoStartMode.Off -> false
        AutoStartMode.AnyApp -> pkg != homeApp
        AutoStartMode.OwnServer -> choiceFor(pkg) != AppChoice.Default
        AutoStartMode.Picked -> pkg in autoStartApps
    }
}

/**
 * Two modes are retired (2026-12-23): auto-start is now only for chosen apps, marked on the Apps page.
 * "Apps with their own server" carries over with those apps marked; "all apps" keeps whatever list there was.
 */
fun AppConfig.withMarkedAutoStart(): AppConfig = when (autoStart) {
    AutoStartMode.OwnServer -> {
        val ownServer = appRules.filterValues { it != AppChoice.Default && it != AppChoice.Bypass }.keys
        copy(autoStart = AutoStartMode.Picked, autoStartApps = autoStartApps + ownServer)
    }
    AutoStartMode.AnyApp -> copy(autoStart = AutoStartMode.Picked)
    else -> this
}

/** Auto-start is in charge: it is set, and the user hasn't switched Netlane on by hand (which keeps it on). */
val AppConfig.autoStartActive: Boolean get() = autoStart != AutoStartMode.Off && !enabled
