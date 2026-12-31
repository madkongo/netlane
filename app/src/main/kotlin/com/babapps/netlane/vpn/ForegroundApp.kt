package com.babapps.netlane.vpn

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process

/**
 * Which app is on screen, from Android's "Usage access" (never Accessibility: Google Play restricts that to real
 * accessibility tools). Only the latest package name is kept, in memory.
 */
class ForegroundApp(private val context: Context) {
    private val usage = context.getSystemService(UsageStatsManager::class.java)
    private var latest: String? = null
    private var askedUntilMs = 0L

    /** The package on screen, or null when that isn't a real change of app: Netlane itself, a permission prompt... */
    fun current(): String? {
        val now = System.currentTimeMillis()
        val from = if (askedUntilMs == 0L) now - FIRST_LOOK_BACK_MS else askedUntilMs - OVERLAP_MS
        val events = usage.queryEvents(from, now) ?: return latest?.takeUnless(::isPassing)
        askedUntilMs = now
        val event = UsageEvents.Event()
        while (events.getNextEvent(event)) {
            if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) latest = event.packageName
        }
        return latest?.takeUnless(::isPassing)
    }

    private fun isPassing(pkg: String) = pkg == context.packageName || pkg in SYSTEM_PROMPTS

    companion object {
        private const val FIRST_LOOK_BACK_MS = 24 * 60 * 60_000L // the app may have been open for hours

        /** Events can be filed a moment late; looking at a few twice does no harm. */
        private const val OVERLAP_MS = 5_000L
        private val SYSTEM_PROMPTS = setOf(
            "android", "com.android.systemui", "com.android.intentresolver",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
        )

        fun isAllowed(context: Context): Boolean {
            val ops = context.getSystemService(AppOpsManager::class.java)
            val mode = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            return mode == AppOpsManager.MODE_ALLOWED
        }

        fun homeApp(context: Context): String? = context.packageManager
            .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
    }
}
