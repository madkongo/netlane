package com.babapps.netlane.core.model

/**
 * Drops custom servers that can't work or would clash: a settings file is outside input. Keeps only servers whose
 * address Netlane's own "Add" dialog would accept, with IP-only bootstraps and ids that no built-in or reserved
 * name uses. A default that points at nothing usable goes back to the built-in default.
 */
fun AppConfig.safeProfiles(): AppConfig {
    val seen = HashSet<String>()
    val kept = customProfiles.filter { p ->
        p.id.isNotBlank() && p.id !in BuiltInServers.reservedIds && seen.add(p.id) && isUsable(p.transport)
    }
    val known = (BuiltInServers.all + kept).map { it.id }.toSet()
    return copy(
        customProfiles = kept,
        defaultProfileId = defaultProfileId.takeIf { it in known } ?: BuiltInServers.DEFAULT_ID,
    )
}

private fun isIps(list: List<String>): Boolean =
    list.isEmpty() || (ServerAddress.parse(list.joinToString(",")) as? Transport.Plain)?.servers?.size == list.size

private fun isUsable(t: Transport): Boolean = when (t) {
    is Transport.Doh -> ServerAddress.parse(t.url) is Transport.Doh && isIps(t.bootstrap)
    is Transport.Dot -> t.port in 1..65535 && ServerAddress.parse("tls://${t.host}") is Transport.Dot && isIps(t.bootstrap)
    is Transport.Plain -> t.port in 1..65535 && t.servers.isNotEmpty() && isIps(t.servers)
    Transport.Network -> false // only the built-in entry
}
