package com.babapps.netlane.vpn

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.provider.Settings

/**
 * Android's "Private DNS" set to a host name sends every query straight to that host over TLS, so nothing reaches our
 * tunnel. Returns that host name, or null when Private DNS is off or automatic (automatic still works with us).
 */
object PrivateDnsCheck {
    /** Private DNS is set to a host name Android did not tell us; the UI says "a custom server". */
    const val UNKNOWN_HOST = ""

    @Suppress("DEPRECATION") // allNetworks: the simplest way to see the real (non-VPN) networks' settings
    fun strictHost(context: Context): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        for (network in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(network) ?: continue
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            cm.getLinkProperties(network)?.privateDnsServerName?.let { return it }
        }
        val resolver = context.contentResolver
        return if (Settings.Global.getString(resolver, "private_dns_mode") == "hostname") {
            Settings.Global.getString(resolver, "private_dns_specifier") ?: UNKNOWN_HOST
        } else {
            null
        }
    }
}
