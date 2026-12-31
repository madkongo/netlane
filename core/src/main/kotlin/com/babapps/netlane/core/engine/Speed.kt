package com.babapps.netlane.core.engine

import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.Transport

/** "Test all": how fast each server is from this phone, and which one to suggest. */
object Speed {
    /** Tries per server; the first one includes setting up the connection, so it is usually slow. */
    const val TRIES = 4

    /** Median of the tries that answered (null = failed), or null if none did. */
    fun typical(triesMs: List<Long?>): Long? {
        val good = triesMs.filterNotNull().sorted()
        if (good.isEmpty()) return null
        return good[(good.size - 1) / 2]
    }

    /** The quickest encrypted server. Plain and Network DNS are never suggested: speed isn't worth losing privacy. */
    fun fastest(servers: List<ServerProfile>, typicalMs: Map<String, Long?>): String? =
        servers.filter { it.transport is Transport.Doh || it.transport is Transport.Dot }
            .mapNotNull { s -> typicalMs[s.id]?.let { s.id to it } }
            .minByOrNull { it.second }?.first
}
