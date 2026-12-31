package com.babapps.netlane.core.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * "Save settings" / "Load settings": the user's servers and choices as a file, to move to a new phone or survive a
 * reinstall. Phone-specific state (on/off, pause, Play consents, first-run) is never taken from the file.
 */
object SettingsFile {
    private const val KIND = "netlane-settings"
    private const val VERSION = 1

    @Serializable
    private data class Envelope(
        @SerialName("kind") val kind: String,
        @SerialName("version") val version: Int,
        @SerialName("settings") val settings: AppConfig,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    /** Only the user's choices go in the file; this phone's own state stays out. */
    fun write(config: AppConfig): String {
        val fresh = AppConfig()
        val choices = config.copy(
            enabled = fresh.enabled, pausedUntilMs = fresh.pausedUntilMs, vpnDisclosureAccepted = fresh.vpnDisclosureAccepted,
            appListDisclosureAccepted = fresh.appListDisclosureAccepted, onboardingDone = fresh.onboardingDone, deviceKey = null,
            parentLock = null, autoStart = fresh.autoStart, usageDisclosureAccepted = fresh.usageDisclosureAccepted,
            debugLog = fresh.debugLog, notesSeenFor = fresh.notesSeenFor,
        )
        return json.encodeToString(Envelope.serializer(), Envelope(KIND, VERSION, choices))
    }

    /** The settings from [text] applied over [here], or null if [text] isn't a Netlane settings file. */
    fun read(text: String, here: AppConfig): AppConfig? {
        val envelope = try {
            json.decodeFromString(Envelope.serializer(), text)
        } catch (e: SerializationException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        if (envelope.kind != KIND) return null
        return envelope.settings.withoutRetiredServers().safeProfiles().copy(
            enabled = here.enabled,
            pausedUntilMs = here.pausedUntilMs,
            vpnDisclosureAccepted = here.vpnDisclosureAccepted,
            appListDisclosureAccepted = here.appListDisclosureAccepted,
            onboardingDone = here.onboardingDone,
            deviceKey = here.deviceKey,
            parentLock = here.parentLock,
            autoStart = here.autoStart,
            usageDisclosureAccepted = here.usageDisclosureAccepted,
            debugLog = here.debugLog,
            notesSeenFor = here.notesSeenFor,
        )
    }
}

/**
 * Settings written on another phone (Android's backup restored them here) keep the servers and choices, but this
 * phone's state starts fresh: Netlane is off and the Play disclosures and first-run are shown again.
 */
fun AppConfig.forThisPhone(key: String): AppConfig {
    if (deviceKey == null || deviceKey == key) return copy(deviceKey = key)
    val fresh = AppConfig()
    return copy(
        enabled = fresh.enabled,
        pausedUntilMs = fresh.pausedUntilMs,
        vpnDisclosureAccepted = fresh.vpnDisclosureAccepted,
        appListDisclosureAccepted = fresh.appListDisclosureAccepted,
        onboardingDone = fresh.onboardingDone,
        autoStart = fresh.autoStart,
        usageDisclosureAccepted = fresh.usageDisclosureAccepted,
        debugLog = fresh.debugLog,
        notesSeenFor = fresh.notesSeenFor,
        deviceKey = key,
    )
}
