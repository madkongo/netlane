package com.babapps.netlane.data

import android.content.Intent
import android.content.res.Resources
import com.babapps.netlane.R
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.core.store.AppListCodec
import com.babapps.netlane.core.store.AppGroup
import com.babapps.netlane.core.store.CachedApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap

typealias InstalledApp = CachedApp

/**
 * Package names, labels and icons, with uid → packages cached because every DNS query asks.
 * The installed-apps list is also saved to [listFile], so the Apps tab shows it at once on the next
 * launch while a fresh scan runs in the background (a scan of ~600 apps takes a second or two).
 */
class AppCatalog(private val pm: PackageManager, private val listFile: File, private val scope: CoroutineScope) {
    private val byUid = ConcurrentHashMap<Int, List<String>>()
    private val appsState = MutableStateFlow<List<InstalledApp>?>(null)
    private val refreshLock = Mutex()

    /** null until the first list is ready (from the saved copy or a scan). */
    val apps: StateFlow<List<InstalledApp>?> = appsState.asStateFlow()

    /** Read the saved list at app start, so the Apps tab has it before it is opened. */
    fun preload() {
        scope.launch(Dispatchers.IO) {
            refreshLock.withLock { if (appsState.value == null) appsState.value = readSaved() }
        }
    }

    /** Show the saved list right away, then rescan. Call when the Apps tab opens and when packages change. */
    fun refreshApps() {
        scope.launch(Dispatchers.IO) {
            refreshLock.withLock {
                if (appsState.value == null) appsState.value = readSaved()
                val fresh = installedApps()
                if (fresh != appsState.value) {
                    appsState.value = fresh
                    save(fresh)
                }
            }
        }
    }

    private fun readSaved(): List<InstalledApp>? =
        try {
            if (listFile.exists()) AppListCodec.decode(listFile.readText()) else null
        } catch (e: IOException) {
            AppLog.w(TAG, "could not read the saved app list", e)
            null
        }

    private fun save(apps: List<InstalledApp>) {
        try {
            val tmp = File(listFile.parentFile, listFile.name + ".tmp")
            tmp.writeText(AppListCodec.encode(apps))
            if (!tmp.renameTo(listFile)) throw IOException("rename failed")
        } catch (e: IOException) {
            AppLog.w(TAG, "could not save the app list", e)
        }
    }

    fun packagesForUid(uid: Int): List<String> =
        byUid.getOrPut(uid) { pm.getPackagesForUid(uid)?.toList().orEmpty() }

    fun invalidate() = byUid.clear()

    /**
     * "Your apps" = installed by the user, or pre-installed with a launcher icon (Chrome, YouTube…). The rest are
     * system apps, even when updated from Play (AICore, Play services…).
     */
    fun installedApps(): List<InstalledApp> {
        val launchable = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }
            .toSet()
        // Apps that open any web link are browsers; apps that only open their own sites aren't listed for example.com.
        val browsers = pm.queryIntentActivities(
            Intent(Intent.ACTION_VIEW, android.net.Uri.parse("http://example.com")).addCategory(Intent.CATEGORY_BROWSABLE),
            PackageManager.MATCH_ALL,
        ).map { it.activityInfo.packageName }.toSet()
        return pm.getInstalledApplications(0).map { info ->
            val system = info.flags and ApplicationInfo.FLAG_SYSTEM != 0 && info.packageName !in launchable
            val group = AppGroup.from(info.category, isBrowser = info.packageName in browsers)
            InstalledApp(info.packageName, pm.getApplicationLabel(info).toString(), info.uid, system, group)
        }.sortedBy { it.label.lowercase() }
    }

    fun label(packageName: String): String =
        try {
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        }

    /** [res]: the screen's resources, so the special names follow the language picked in Netlane. */
    fun labelForUid(res: Resources, uid: Int?): String = when {
        uid == null -> res.getString(R.string.log_unknown_app)
        uid == SYSTEM_UID -> res.getString(R.string.log_android_system)
        uid == DNS_UID -> res.getString(R.string.log_system_resolver)
        else -> packagesForUid(uid).firstOrNull()?.let(::label) ?: "uid $uid"
    }

    fun icon(packageName: String): Drawable? =
        try {
            pm.getApplicationIcon(packageName)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }

    private companion object {
        const val TAG = "Netlane"
        const val SYSTEM_UID = 1000
        const val DNS_UID = 1051 // AID_DNS: netd's resolver; seeing it means attribution failed
    }
}
