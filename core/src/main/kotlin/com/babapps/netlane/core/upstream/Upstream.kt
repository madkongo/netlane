package com.babapps.netlane.core.upstream

import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.Transport
import okhttp3.OkHttpClient

/** One DNS server. [exchange] sends a query and returns the server's answer (its id may differ; callers restore it). */
interface Upstream {
    suspend fun exchange(query: ByteArray): ByteArray
    fun close()
}

fun createUpstream(
    profile: ServerProfile,
    client: OkHttpClient,
    networkServers: () -> List<String>,
    networkSocket: () -> java.net.DatagramSocket = { java.net.DatagramSocket() },
): Upstream =
    when (val t = profile.transport) {
        is Transport.Doh -> DohUpstream(t, client)
        is Transport.Dot -> DotUpstream(t)
        is Transport.Plain -> UdpUpstream(t)
        Transport.Network -> NetworkDnsUpstream(networkServers, newSocket = networkSocket)
    }

/** Live upstreams by profile id, created on first use and closed when their profile changes or goes away. */
/** [networkServers] gives the current network's own DNS servers, for the "Network DNS" option. */
class UpstreamRegistry(
    private val client: OkHttpClient,
    private val networkServers: () -> List<String> = { emptyList() },
    private val networkSocket: () -> java.net.DatagramSocket = { java.net.DatagramSocket() },
) {
    private val lock = Any()
    private var profiles: Map<String, ServerProfile> = emptyMap()
    private val live = HashMap<String, Pair<ServerProfile, Upstream>>()

    val knownIds: Set<String> get() = synchronized(lock) { profiles.keys }

    fun update(list: List<ServerProfile>) {
        val stale = synchronized(lock) {
            profiles = list.associateBy { it.id }
            val gone = live.filter { (id, pair) -> profiles[id] != pair.first }
            gone.keys.forEach(live::remove)
            gone.values.map { it.second }
        }
        stale.forEach { it.close() }
    }

    /** Null for an unknown id, or a server whose saved address can't be used (it is then treated as unknown). */
    fun get(id: String): Upstream? = synchronized(lock) {
        val profile = profiles[id] ?: return null
        live[id]?.takeIf { it.first == profile }?.second?.let { return it }
        val created = try {
            createUpstream(profile, client, networkServers, networkSocket)
        } catch (e: IllegalArgumentException) {
            return null
        } catch (e: java.net.UnknownHostException) {
            return null
        }
        created.also { live[id] = profile to it }
    }

    fun closeAll() {
        val all = synchronized(lock) { live.values.map { it.second }.also { live.clear() } }
        all.forEach { it.close() }
    }
}
