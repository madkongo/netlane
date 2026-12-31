package com.babapps.netlane.vpn

import android.app.AppOpsManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Process
import android.os.UserManager

/**
 * Looks at Android's VPN state without changing it. VpnService.prepare() is not a mere question: for an app the user
 * approved before, it disconnects whatever VPN is on (OP9, 2026-12-31: another VPN app was cut off within a second).
 * So prepare() is only for moments when the user wants Netlane on.
 */
object VpnAccess {
    /** AppOpsManager.OPSTR_ACTIVATE_VPN, which is hidden. An app may ask about itself. */
    private const val OP_ACTIVATE_VPN = "android:activate_vpn"

    /** The user allowed Netlane as a VPN and didn't take it back. */
    fun isApproved(context: Context): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(OP_ACTIVATE_VPN, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    /**
     * A VPN that isn't Netlane's own is on. All networks are looked at, as a VPN may leave Netlane out. But a work
     * profile's VPN is listed too and is no concern of ours, so with several profiles only the VPN Netlane is in counts.
     */
    @Suppress("DEPRECATION") // allNetworks: a callback would only know after a while
    fun isAnotherOn(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val hasOneProfile = context.getSystemService(UserManager::class.java).userProfiles.size == 1
        val networks = if (hasOneProfile) cm.allNetworks.toList() else listOfNotNull(cm.activeNetwork)
        return networks.any { isVpn(cm, it) && !isOurs(cm, it) }
    }

    private fun isVpn(cm: ConnectivityManager, network: Network) =
        cm.getNetworkCapabilities(network)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

    /** Also when its details are already gone: a VPN on its way out. */
    private fun isOurs(cm: ConnectivityManager, network: Network): Boolean =
        cm.getLinkProperties(network)?.linkAddresses?.any { it.address.hostAddress == DnsVpnService.TUN_V4 } ?: true
}
