package com.babapps.netlane.core.model

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

object ConfigCodec {
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
    }

    fun encode(config: AppConfig): String = json.encodeToString(AppConfig.serializer(), config)

    /** A missing or broken file gives the defaults rather than a crash at start-up. */
    fun decode(text: String, onProblem: (Exception) -> Unit = {}): AppConfig =
        try {
            json.decodeFromString(AppConfig.serializer(), text).withoutRetiredServers().withMarkedAutoStart()
        } catch (e: SerializationException) {
            onProblem(e)
            AppConfig()
        } catch (e: IllegalArgumentException) {
            onProblem(e)
            AppConfig()
        }
}

/** Points every saved use of a retired built-in server at its replacement. */
fun AppConfig.withoutRetiredServers(): AppConfig {
    val moved = BuiltInServers.RETIRED
    fun fix(id: String) = moved[id] ?: id
    return copy(
        defaultProfileId = fix(defaultProfileId),
        backupProfileId = backupProfileId?.let(::fix),
        appRules = appRules.mapValues { (_, c) -> if (c is AppChoice.UseProfile) AppChoice.UseProfile(fix(c.profileId)) else c },
        networkRules = networkRules.map { it.copy(profileId = fix(it.profileId)) },
    )
}
