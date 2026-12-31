package com.babapps.netlane.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.babapps.netlane.core.store.QueryLog
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.update.Updates
import com.babapps.netlane.core.engine.ServerHealth
import com.babapps.netlane.core.upstream.UpstreamRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** The app's few long-lived objects, shared by the UI and the VPN service (same process). */
object AppGraph {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .callTimeout(5, TimeUnit.SECONDS)
        .build()
    val upstreams = UpstreamRegistry(
        httpClient,
        networkServers = { if (::networks.isInitialized) networks.dnsServers.value else emptyList() },
        networkSocket = { if (::networks.isInitialized) networks.newSocket() else java.net.DatagramSocket() },
    )
    /** Servers failing on the current network; shared by the tunnel's engine and the Home screen. */
    val health = ServerHealth()
    lateinit var config: ConfigStore
        private set
    lateinit var catalog: AppCatalog
        private set
    lateinit var log: QueryLog
        private set
    lateinit var networks: NetworkWatcher
        private set

    fun init(context: Context) {
        if (::config.isInitialized) return
        val app = context.applicationContext
        AppLog.init(app)
        config = ConfigStore(File(app.filesDir, "config.json"), scope, phoneKey(app))
        AppLog.isOn = config.config.value.debugLog
        scope.launch { config.config.collect { AppLog.isOn = it.debugLog } }
        catalog = AppCatalog(app.packageManager, File(app.cacheDir, "apps.json"), scope)
        catalog.preload()
        networks = NetworkWatcher(app.getSystemService(android.net.ConnectivityManager::class.java))
        log = QueryLog(File(app.filesDir, "query-log.jsonl"), scope, onProblem = { what, e -> com.babapps.netlane.diag.AppLog.w("Netlane", what, e) })
        scope.launch { config.config.collect { upstreams.update(it.allProfiles) } }
        watchPackages(app)
        Updates.start(app)
    }

    /** uid → package answers go stale when apps are installed or removed. */
    private fun watchPackages(app: Context) {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                catalog.invalidate()
                if (catalog.apps.value != null) catalog.refreshApps()
            }
        }, filter)
    }
}

/**
 * A random id for this install on this phone, kept where Android's backup never copies it. Settings restored onto a new
 * phone carry the old phone's id, which is how ConfigStore spots them. Not a device identifier.
 */
private fun phoneKey(app: android.content.Context): String {
    val file = File(app.noBackupFilesDir, "phone-key")
    return try {
        file.takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.isNotEmpty() }
            ?: java.util.UUID.randomUUID().toString().also { file.writeText(it) }
    } catch (e: java.io.IOException) {
        com.babapps.netlane.diag.AppLog.w("Netlane", "phone key unavailable", e)
        "unknown"
    }
}
