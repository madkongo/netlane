package com.babapps.netlane.data

import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import com.babapps.netlane.core.model.CurrentNetwork
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The phone's real network (Wi-Fi, mobile data, other) and its DNS servers, for per-network servers and "Network DNS".
 *
 * Not the default-network callback: once Netlane's VPN is up, Android reports the VPN (tun0, our own fake DNS) as
 * Netlane's default network (seen on the OP9, 2026-12-20). So this follows every non-VPN network with internet and picks
 * the one Android itself prefers: validated Wi-Fi, then mobile data, then anything else.
 */
class NetworkWatcher(cm: ConnectivityManager) {
    private data class Seen(val caps: NetworkCapabilities? = null, val dns: List<String> = emptyList())

    private val seen = HashMap<Network, Seen>()
    private val state = MutableStateFlow(CurrentNetwork.OTHER)
    private val dns = MutableStateFlow<List<String>>(emptyList())
    val network: StateFlow<CurrentNetwork> = state.asStateFlow()

    /** The network's own DNS servers (usually the router), for "Network DNS". */
    val dnsServers: StateFlow<List<String>> = dns.asStateFlow()

    /** The chosen real network, so Network DNS asks its servers over that network and no other. */
    private val best = MutableStateFlow<Network?>(null)
    val current: Network? get() = best.value

    /** Changes whenever Netlane moves to a different real network (Wi-Fi ↔ mobile, another Wi-Fi). */
    val currentNetwork: StateFlow<Network?> = best.asStateFlow()

    /** A UDP socket bound to [current] (unbound if there is none). */
    fun newSocket(): java.net.DatagramSocket = java.net.DatagramSocket().also { socket ->
        try {
            current?.bindSocket(socket)
        } catch (e: java.io.IOException) {
            com.babapps.netlane.diag.AppLog.w("Netlane", "could not bind to network", e)
        }
    }

    init {
        val request = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .addCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) =
                change(network) { it.copy(caps = caps) }

            override fun onLinkPropertiesChanged(network: Network, props: LinkProperties) =
                change(network) { it.copy(dns = props.dnsServers.mapNotNull { a -> a.hostAddress }) }

            override fun onLost(network: Network) = change(network) { null }
        })
    }

    @Synchronized
    private fun change(network: Network, update: (Seen) -> Seen?) {
        val next = update(seen[network] ?: Seen())
        if (next == null) seen.remove(network) else seen[network] = next
        val top = seen.entries.filter { it.value.caps != null }.maxByOrNull { rank(it.value) }
        best.value = top?.key
        val bestSeen = top?.value
        val caps = bestSeen?.caps
        state.value = when {
            caps == null -> CurrentNetwork.OTHER
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> CurrentNetwork.wifi(null)
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> CurrentNetwork.MOBILE
            else -> CurrentNetwork.OTHER
        }
        dns.value = bestSeen?.dns.orEmpty()
    }

    private fun rank(s: Seen): Int {
        val caps = s.caps ?: return 0
        val validated = if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) 10 else 0
        val transport = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> 3
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> 2
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> 1
            else -> 0
        }
        return validated + transport
    }
}
