package com.babapps.netlane.core.store

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.AutoStartMode
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.NetworkMatch
import com.babapps.netlane.core.model.NetworkRule

/** Settings as lines for the debug log. Never in here: the PIN, a server the user added, a Wi-Fi's name. */
object ConfigLog {
    fun describe(config: AppConfig): List<String> = values(config).map { (name, value) -> "$name=$value" } +
        config.appRules.toSortedMap().map { (app, choice) -> "app $app: ${config.choice(choice)}" } +
        config.networkRules.map { config.rule(it) } +
        (if (config.autoStart == AutoStartMode.Picked) config.autoStartApps.sorted().map { "auto-start app $it" } else emptyList())

    /** What the user (or Netlane itself) changed, one line each. */
    fun changes(old: AppConfig, new: AppConfig): List<String> {
        val before = values(old).toMap()
        val single = values(new).filter { (name, value) -> before[name] != value }.map { (name, value) -> "$name: ${before[name]} -> $value" }
        val apps = (old.appRules.keys + new.appRules.keys).sorted().filter { old.appRules[it] != new.appRules[it] }
            .map { "app $it: ${old.choice(old.appRules[it])} -> ${new.choice(new.appRules[it])}" }
        val networks = if (old.networkRules == new.networkRules) emptyList() else listOf("network rules: ${new.networkRules.map { new.rule(it) }}")
        val autoStart = (new.autoStartApps - old.autoStartApps).sorted().map { "auto-start app added: $it" } +
            (old.autoStartApps - new.autoStartApps).sorted().map { "auto-start app removed: $it" }
        return single + apps + networks + autoStart
    }

    private fun values(c: AppConfig): List<Pair<String, String>> = listOf(
        "on" to c.enabled,
        "pausedUntil" to c.pausedUntilMs,
        "mainServer" to c.server(c.defaultProfileId),
        "backupServer" to c.backupProfileId?.let { c.server(it) },
        "ownServers" to c.customProfiles.map { it.transport.javaClass.simpleName },
        "autoStart" to c.autoStart,
        "startOnBoot" to c.startOnBoot,
        "autoRestart" to c.autoRestart,
        "parentLock" to (c.parentLock != null),
        "debugLog" to c.debugLog,
        "keepLog" to c.logQueries,
        "checkUpdates" to c.checkUpdates,
    ).map { (name, value) -> name to value.toString() }

    private fun AppConfig.server(id: String): String = BuiltInServers.idForLog(id, customProfiles)

    private fun AppConfig.choice(choice: AppChoice?): String = when (choice) {
        null -> "default"
        is AppChoice.UseProfile -> server(choice.profileId)
        else -> choice.javaClass.simpleName
    }

    private fun AppConfig.rule(rule: NetworkRule): String {
        val network = if (rule.match is NetworkMatch.Wifi) "a named Wi-Fi" else rule.match.javaClass.simpleName
        return "on $network: ${server(rule.profileId)}"
    }
}
