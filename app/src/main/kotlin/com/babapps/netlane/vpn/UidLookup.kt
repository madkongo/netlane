package com.babapps.netlane.vpn

import android.net.ConnectivityManager
import android.os.Process
import android.system.OsConstants
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.core.packet.UdpDatagram
import java.net.InetSocketAddress

/**
 * Which app sent a DNS packet. Android 11+ reliably lets the active VPN app ask the kernel who owns a socket; the system resolver
 * hands its query sockets to the asking app's uid, so this should name the real app. 📐 Spike S1 measures how often.
 */
class UidLookup(private val cm: ConnectivityManager) {
    @Volatile
    private var hasWarned = false

    fun ownerUid(d: UdpDatagram): Int? =
        try {
            val uid = cm.getConnectionOwnerUid(
                OsConstants.IPPROTO_UDP,
                InetSocketAddress(d.srcAddr, d.srcPort),
                InetSocketAddress(d.dstAddr, d.dstPort),
            )
            if (uid == Process.INVALID_UID) null else uid
        } catch (e: SecurityException) {
            if (!hasWarned) AppLog.w(TAG, "not the active VPN, can't look up owner", e) // once, not for every lookup
            hasWarned = true
            null
        } catch (e: IllegalArgumentException) {
            null
        }

    private companion object {
        const val TAG = "Netlane"
    }
}
