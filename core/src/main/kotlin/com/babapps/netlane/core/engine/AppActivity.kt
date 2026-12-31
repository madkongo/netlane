package com.babapps.netlane.core.engine

/** What the log shows for one app: proof that its lookups reach Netlane, and where they went. */
data class AppActivity(val count: Int, val failed: Int, val lastMs: Long, val lastServer: String)

/** Per-package summary of a newest-first log. Apps that share a uid each count the lookup. */
fun appActivity(newestFirst: List<QueryEvent>): Map<String, AppActivity> {
    val out = HashMap<String, AppActivity>()
    for (event in newestFirst) {
        val failed = if (event.error != null) 1 else 0
        for (pkg in event.packages) {
            val seen = out[pkg]
            out[pkg] = seen?.copy(count = seen.count + 1, failed = seen.failed + failed)
                ?: AppActivity(1, failed, event.timeMs, event.profileId)
        }
    }
    return out
}
