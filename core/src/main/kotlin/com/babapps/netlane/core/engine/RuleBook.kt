package com.babapps.netlane.core.engine

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.AutoRules
import com.babapps.netlane.core.model.Transport
import com.babapps.netlane.core.model.choiceFor
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.CurrentNetwork
import com.babapps.netlane.core.model.defaultFor

/** Immutable snapshot of "which server does this app use", rebuilt whenever the config changes. */
class RuleBook private constructor(
    private val rules: Map<String, String>,
    val defaultProfileId: String,
    /** True when apps use more than one server, so the system resolver's shared cache must be kept short. */
    val capTtl: Boolean,
    val ttlCapSeconds: Long,
    /** The user's backup, or every encrypted server for "Automatic". */
    private val backupIds: List<String>,
    private val automatic: Boolean,
) {
    /**
     * The first of the uid's packages that has a rule wins (apps sharing a uid are rare), except that a block on any
     * of them blocks the uid. [BLOCKED] means block.
     */
    fun profileFor(packages: List<String>): String {
        val chosen = packages.mapNotNull(rules::get)
        return if (BLOCKED in chosen) BLOCKED else chosen.firstOrNull() ?: defaultProfileId
    }

    /** Servers to try when [primary] fails. "Automatic" keeps the same kind of filtering, and never drops a family filter. */
    fun backupsFor(primary: String): List<String> {
        val others = backupIds.filter { it != primary }
        if (!automatic) return others
        val filter = BuiltInServers.filterOf(primary)
        if (filter == BuiltInServers.Filter.Family) return others.filter { BuiltInServers.filterOf(it) == filter }
        return others.sortedBy { if (BuiltInServers.filterOf(it) == filter) 0 else 1 }
    }

    companion object {
        fun from(config: AppConfig, knownProfileIds: Set<String>, network: CurrentNetwork = CurrentNetwork.OTHER): RuleBook {
            val default = config.defaultFor(network, knownProfileIds).takeIf { it in knownProfileIds } ?: BuiltInServers.DEFAULT_ID
            val rules = config.appRules.mapNotNull { (pkg, choice) ->
                when {
                    choice == AppChoice.Block -> pkg to BLOCKED
                    choice is AppChoice.UseProfile && choice.profileId in knownProfileIds && choice.profileId != default ->
                        pkg to choice.profileId
                    else -> null
                }
            }.toMap()
            // Android's resolver shares one cache across apps; short TTLs keep a blocked app from reusing others' answers.
            val capTtl = rules.isNotEmpty()
            // A blocked app must never reuse another app's cached answer, so no caching at all while a block exists.
            val ttlCap = if (BLOCKED in rules.values) 0 else config.ttlCapSeconds
            return RuleBook(rules, default, capTtl, ttlCap, backupsFor(config, knownProfileIds), config.backupProfileId == BuiltInServers.AUTO_BACKUP)
        }

        private fun backupsFor(config: AppConfig, known: Set<String>): List<String> = when (val backup = config.backupProfileId) {
            null -> emptyList()
            BuiltInServers.AUTO_BACKUP -> config.allProfiles
                .filter { (it.transport is Transport.Doh || it.transport is Transport.Dot) && it.id in known }
                .map { it.id }
            else -> listOf(backup).filter { it in known }
        }

        /** Apps left out of the tunnel: the user's "Not routed" choices plus Netlane's own defaults (Android Auto). */
        fun bypassPackages(config: AppConfig): Set<String> =
            (config.appRules.keys + AutoRules.defaults.keys).filter { config.choiceFor(it) == AppChoice.Bypass }.toSet()

        /** Marks a blocked app in [profileFor]; never a real server id. */
        const val BLOCKED = "blocked"
    }
}
