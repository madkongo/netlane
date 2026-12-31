package com.babapps.netlane.vpn

import com.babapps.netlane.core.model.locksTurnOff
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.VpnService
import android.os.ParcelFileDescriptor
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.R
import com.babapps.netlane.core.dns.DnsCache
import com.babapps.netlane.core.engine.DnsEngine
import com.babapps.netlane.core.engine.RuleBook
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.CurrentNetwork
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.InetAddress

/**
 * The DNS-only tunnel. The tunnel owns two fake DNS addresses and routes only them, so apps' DNS queries
 * come to us and every other packet goes straight to the network. Apps set to "bypass" are left out of the tunnel.
 */
class DnsVpnService : VpnService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val engine = DnsEngine(upstreamFor = AppGraph.upstreams::get, cache = DnsCache(), health = AppGraph.health)
    private var configJob: Job? = null
    private var tunnel: ParcelFileDescriptor? = null
    private var loop: TunnelLoop? = null
    private var bypassInTunnel: Set<String>? = null
    private var blockedInTunnel: Set<String>? = null
    private var networkJob: kotlinx.coroutines.Job? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            AppGraph.config.update { it.copy(enabled = false) }
            shutDown()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_PAUSE) {
            // The keeper stays, holding the "paused" notification and the resume alarm.
            tearDown()
            TunnelControl.report(this, TunnelStatus.Stopped)
            stopSelf()
            return START_NOT_STICKY
        }
        // Started by Android itself (always-on VPN): treat as switched on, and make sure the keeper holds the notification.
        if (intent?.action == SERVICE_INTERFACE) {
            AppLog.i(TAG, "started by Android: alwaysOn=$isAlwaysOn blockWithoutVpn=$isLockdownEnabled")
            TunnelKeeperService.ensureRunning(this)
        }
        // Auto-start leaves the user's own switch off: that is how Netlane knows to turn off again after the app.
        val isAuto = intent?.action == ACTION_AUTO_START
        if (!isAuto && !AppGraph.config.config.value.enabled) AppGraph.config.update { it.copy(enabled = true) }
        if (configJob == null) {
            AppGraph.log.resetStats()
            configJob = scope.launch { AppGraph.config.config.combine(AppGraph.networks.network, ::Pair).collect { (c, n) -> apply(c, n) } }
            watchNetwork()
        }
        return if (isAuto) START_NOT_STICKY else START_STICKY
    }

    private fun apply(config: AppConfig, network: CurrentNetwork) {
        AppGraph.upstreams.update(config.allProfiles)
        engine.ruleBook = RuleBook.from(config, config.allProfiles.map { it.id }.toSet(), network)
        val bypass = RuleBook.bypassPackages(config)
        // A new block needs a new VPN network: Android keeps one DNS cache per network, shared by all apps, and
        // re-establishing in place keeps the same network (OP9: netId 181 before and after). So close the tunnel first;
        // every app loses DNS for about a second, only when a block is added.
        val blocked = config.appRules.filterValues { it == AppChoice.Block }.keys
        val newBlock = blockedInTunnel != null && !blockedInTunnel!!.containsAll(blocked)
        if (tunnel == null || bypass != bypassInTunnel || newBlock) establish(bypass, fresh = newBlock)
        blockedInTunnel = blocked
    }

    private fun establish(bypass: Set<String>, fresh: Boolean = false) {
        // Whoever asked for this start wants Netlane on: take over from another VPN. Not for a mere change of settings.
        if (tunnel == null && prepare(this) != null) AppLog.w(TAG, "Android wants the user's approval first")
        if (fresh) {
            loop?.stop()
            loop = null
            runCatching { tunnel?.close() }
            tunnel = null
            engine.clearCache()
        }
        val builder = Builder()
            .setSession(getString(R.string.app_name))
            .setMtu(MTU)
            .addAddress(TUN_V4, 24)
            .addDnsServer(DNS_V4)
            .addRoute(DNS_V4, 32)
            .addAddress(TUN_V6, 64)
            .addDnsServer(DNS_V6)
            .addRoute(DNS_V6, 128)
            .setBlocking(true)
            .setMetered(false)
            .setConfigureIntent(openAppIntent())
        // Our own queries to the real servers must not loop back into the tunnel.
        builder.addDisallowedApplication(packageName)
        bypass.forEach { pkg ->
            try {
                builder.addDisallowedApplication(pkg)
            } catch (e: PackageManager.NameNotFoundException) {
                AppLog.i(TAG, "bypass app $pkg is not installed")
            }
        }
        val pfd = try {
            builder.establish()
        } catch (e: IllegalStateException) {
            AppLog.e(TAG, "establish failed", e)
            null
        } catch (e: SecurityException) {
            AppLog.e(TAG, "establish failed", e)
            null
        }
        if (pfd == null) {
            AppLog.w(TAG, "Android gave no tunnel: approved=${VpnAccess.isApproved(this)}")
            fail(com.babapps.netlane.R.string.home_failed_vpn)
            return
        }
        AppLog.i(TAG, "tunnel made: leftOut=${bypass.size} again=${loop != null || fresh} alwaysOn=$isAlwaysOn blockWithoutVpn=$isLockdownEnabled")
        val old = loop
        val oldTunnel = tunnel
        loop = TunnelLoop(pfd, engine, UidLookup(getSystemService(ConnectivityManager::class.java)), AppGraph.catalog, DNS_ADDRESSES) { event ->
            AppGraph.log.record(event, keepInList = AppGraph.config.config.value.logQueries)
            AppLog.lookup(event)
        }.also { it.start() }
        tunnel = pfd
        bypassInTunnel = bypass
        old?.stop()
        oldTunnel?.close()
        TunnelControl.report(this, TunnelStatus.Running(System.currentTimeMillis()))
    }

    /**
     * Drop server connections, "down" marks and cached answers when Netlane moves to another real network. Follows
     * NetworkWatcher, not the default-network callback: with the tunnel up, that reports Netlane's own VPN (OP9).
     */
    private fun watchNetwork() {
        networkJob?.cancel()
        networkJob = scope.launch {
            AppGraph.networks.currentNetwork.drop(1).collect {
                AppGraph.httpClient.connectionPool.evictAll()
                AppGraph.health.reset() // a server blocked on the last network may work on this one
                engine.clearCache() // "Network DNS" answers belong to the network that gave them
            }
        }
    }

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun fail(@androidx.annotation.StringRes message: Int) {
        TunnelControl.report(this, TunnelStatus.Failed(message))
        tearDown()
        stopKeeper()
        stopSelf()
    }

    private fun shutDown() {
        tearDown()
        TunnelControl.report(this, TunnelStatus.Stopped)
        stopKeeper()
        stopSelf()
    }

    /** Auto-start's keeper stays: it watches for the next chosen app, and decides itself whether to start again. */
    private fun stopKeeper() {
        if (!TunnelKeeperService.isWatching) stopService(Intent(this, TunnelKeeperService::class.java))
    }

    private fun tearDown() {
        AppGraph.health.reset()
        configJob?.cancel()
        configJob = null
        networkJob?.cancel()
        networkJob = null
        loop?.stop()
        loop = null
        runCatching { tunnel?.close() }
        tunnel = null
        bypassInTunnel = null
        blockedInTunnel = null
        engine.clearCache()
    }

    /** The user switched VPN off in Settings, or another VPN app took over. */
    override fun onRevoke() {
        AppLog.w(TAG, "Android took the VPN away")
        val app = applicationContext
        AppGraph.scope.launch {
            delay(SETTLE_MS) // the other VPN, if that is the reason, needs a moment to come up
            AppLog.i(TAG, "after that: approved=${VpnAccess.isApproved(app)} anotherVpn=${VpnAccess.isAnotherOn(app)}")
            TunnelControl.syncAutoStart(app) // auto-start waits again; any earlier, and it could take the VPN straight back
        }
        shutDown()
        if (TunnelKeeperService.isWatching) return
        // Parent lock: switched off from Android's VPN settings, or by turning on another VPN app. While Netlane is still
        // approved it comes straight back, or the lock would be easy to get around.
        if (AppGraph.config.config.value.locksTurnOff && VpnAccess.isApproved(this)) {
            AppLog.i(TAG, "revoked while parent-locked; starting again")
            TunnelControl.start(this)
            return
        }
        AppGraph.config.update { it.copy(enabled = false) }
    }

    override fun onDestroy() {
        if (tunnel != null) {
            tearDown()
            TunnelControl.report(this, TunnelStatus.Stopped)
        }
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.babapps.netlane.STOP"
        const val ACTION_AUTO_START = "com.babapps.netlane.AUTO_START"
        const val ACTION_PAUSE = "com.babapps.netlane.PAUSE"
        private const val TAG = "Netlane"
        private const val SETTLE_MS = 3_000L
        private const val MTU = 1500
        internal const val TUN_V4 = "10.215.53.1"
        private const val DNS_V4 = "10.215.53.53"
        private const val TUN_V6 = "fd53:babe::1"
        private const val DNS_V6 = "fd53:babe::53"
        private val DNS_ADDRESSES: Set<InetAddress> = setOf(InetAddress.getByName(DNS_V4), InetAddress.getByName(DNS_V6))
    }
}
