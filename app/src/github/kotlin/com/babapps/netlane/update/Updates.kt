package com.babapps.netlane.update

import android.content.Context
import android.content.Intent
import androidx.core.content.edit
import com.babapps.netlane.BuildConfig
import com.babapps.netlane.core.update.Release
import com.babapps.netlane.core.update.Releases
import com.babapps.netlane.data.AppGraph
import com.babapps.netlane.diag.AppLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data object CheckFailed : UpdateState
    data class Available(val release: Release, val failed: Boolean = false) : UpdateState
    data class Downloading(val release: Release, val percent: Int) : UpdateState
    data class Installing(val release: Release) : UpdateState
}

/** Finds a newer Netlane on GitHub and, when the user taps Update, downloads, checks and hands it to Android's installer. */
object Updates {
    private const val TAG = "update"
    private const val PREFS = "updates"
    private const val KEY_LAST_CHECK = "last_check"
    private const val KEY_FOUND = "found"
    private const val KEY_NOTIFIED = "notified"
    private const val KEY_OFFERED = "offered"
    private const val OPEN_INTERVAL_MS = 6 * 60 * 60_000L
    private const val MAX_ANSWER_BYTES = 1_000_000L
    private const val BUFFER = 64 * 1024
    private const val PERCENT = 100

    private lateinit var app: Context
    private val prefs by lazy { app.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    private val busy = Mutex()
    private val installing = AtomicBoolean(false)
    private val current = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = current.asStateFlow()

    /** Downloads take longer than a lookup is ever allowed to. */
    private val client by lazy {
        AppGraph.httpClient.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).connectTimeout(15, TimeUnit.SECONDS).build()
    }

    fun start(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        AppGraph.scope.launch(Dispatchers.IO) {
            val saved = savedRelease()
            if (saved == null) UpdateNotice.cancel(app) else current.compareAndSet(UpdateState.Idle, UpdateState.Available(saved))
            AppGraph.config.config.map { it.checkUpdates }.distinctUntilChanged().collect { on ->
                UpdateJob.schedule(app, on)
                if (!on) UpdateNotice.cancel(app)
            }
        }
    }

    fun onAppOpened() {
        val due = Releases.isDue(prefs.getLong(KEY_LAST_CHECK, 0), System.currentTimeMillis(), OPEN_INTERVAL_MS)
        if (AppGraph.config.config.value.checkUpdates && due) AppGraph.scope.launch { check(byUser = false) }
    }

    fun checkNow() {
        AppGraph.scope.launch { check(byUser = true) }
    }

    /** The pop-up offers each version once; after that the card on Home stays. */
    internal fun wasOffered(version: String) = prefs.getString(KEY_OFFERED, null) == version

    internal fun markOffered(version: String) = prefs.edit { putString(KEY_OFFERED, version) }

    /** The daily check: tells about each new version once. */
    suspend fun checkInBackground() {
        check(byUser = false)
        val release = (current.value as? UpdateState.Available)?.release ?: return
        if (prefs.getString(KEY_NOTIFIED, null) == release.version) return
        if (UpdateNotice.post(app, release.version)) prefs.edit { putString(KEY_NOTIFIED, release.version) }
    }

    /** [byUser]: also say "checking", "up to date" and "failed"; a check nobody asked for stays quiet. */
    private suspend fun check(byUser: Boolean) {
        if (byUser) busy.lock() else if (!busy.tryLock()) return
        val before = current.value
        try {
            if (byUser) current.value = UpdateState.Checking
            val release = withContext(Dispatchers.IO) { fetchLatest() }
            val newer = newerOf(release)
            current.value = when {
                newer != null -> UpdateState.Available(newer)
                byUser -> if (release == null) UpdateState.CheckFailed else UpdateState.UpToDate
                else -> UpdateState.Idle
            }
        } catch (e: IOException) {
            AppLog.w(TAG, "the check failed", e)
            current.value = if (byUser) UpdateState.CheckFailed else before
        } catch (e: CancellationException) {
            current.value = before
            throw e
        } finally {
            busy.unlock()
        }
    }

    /** [release] when it is newer than this app; remembered for the next start. */
    private fun newerOf(release: Release?): Release? {
        AppLog.i(TAG, "latest is ${release?.version}, installed is ${BuildConfig.VERSION_NAME}")
        val newer = release?.takeIf { Releases.isNewer(it.version, BuildConfig.VERSION_NAME) }
        prefs.edit {
            putLong(KEY_LAST_CHECK, System.currentTimeMillis())
            if (newer == null) remove(KEY_FOUND) else putString(KEY_FOUND, Json.encodeToString(Release.serializer(), newer))
        }
        return newer
    }

    private fun fetchLatest(): Release? {
        val request = Request.Builder().url(BuildConfig.UPDATE_API).header("Accept", "application/vnd.github+json").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw IOException("answer ${response.code}")
            val body = response.body
            if (body.source().request(MAX_ANSWER_BYTES + 1)) throw IOException("answer too big")
            return Releases.parse(body.string(), BuildConfig.UPDATE_DOWNLOADS)
        }
    }

    /** The user tapped Update. [found] may be days old, so GitHub is asked again: it could be replaced or taken back. */
    fun install(found: Release) {
        if (!installing.compareAndSet(false, true)) return // a second tap
        AppGraph.scope.launch(Dispatchers.IO) {
            busy.lock()
            var release = found
            AppLog.i(TAG, "Update tapped for ${found.version}")
            val apk = File(File(app.cacheDir, "update").apply { mkdirs() }, "netlane.apk")
            try {
                current.value = UpdateState.Downloading(release, 0)
                val latest = fetchLatest() ?: throw IOException("GitHub gave no usable release")
                val newest = newerOf(latest)
                if (newest == null) {
                    current.value = UpdateState.UpToDate
                    return@launch
                }
                release = newest
                download(release, apk)
                val refusal = ApkCheck.refusal(app, apk)
                if (refusal != null) throw IOException("the APK was refused: $refusal")
                AppLog.i(TAG, "downloaded and checked, handing it to Android's installer")
                current.value = UpdateState.Installing(release)
                ApkInstaller.install(app, apk)
            } catch (e: IOException) {
                AppLog.w(TAG, "the update failed", e)
                current.value = UpdateState.Available(release, failed = true)
            } catch (e: SecurityException) {
                AppLog.w(TAG, "Android refused the update", e)
                current.value = UpdateState.Available(release, failed = true)
            } catch (e: IllegalStateException) {
                AppLog.w(TAG, "Android's installer is not ready", e)
                current.value = UpdateState.Available(release, failed = true)
            } finally {
                apk.delete()
                busy.unlock()
                installing.set(false)
            }
        }
    }

    private fun download(release: Release, to: File) {
        val sha = MessageDigest.getInstance("SHA-256")
        client.newCall(Request.Builder().url(release.apkUrl).build()).execute().use { response ->
            if (!response.isSuccessful) throw IOException("download answered ${response.code}")
            var total = 0L
            response.body.byteStream().use { input ->
                to.outputStream().use { output ->
                    val buffer = ByteArray(BUFFER)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > release.sizeBytes) throw IOException("the download is bigger than announced")
                        output.write(buffer, 0, read)
                        sha.update(buffer, 0, read)
                        current.value = UpdateState.Downloading(release, (total * PERCENT / release.sizeBytes).toInt())
                    }
                }
            }
            if (total != release.sizeBytes) throw IOException("the download is incomplete")
        }
        val actual = sha.digest().joinToString("") { "%02x".format(it) }
        if (release.sha256 != null && release.sha256 != actual) throw IOException("the checksum is wrong")
    }

    /** Android's installer ended without installing, or its question is on screen: the user can tap Update again. */
    internal fun installerAnswered(failed: Boolean) {
        UpdateNotice.cancel(app)
        val release = (current.value as? UpdateState.Installing)?.release ?: (current.value as? UpdateState.Available)?.release ?: return
        current.value = UpdateState.Available(release, failed)
    }

    /** Android's question is on its way to the screen. If Netlane isn't open, Android blocks it: the notification opens it then. */
    internal fun installerAsks(question: Intent) {
        val release = (current.value as? UpdateState.Installing)?.release ?: return
        current.value = UpdateState.Available(release)
        UpdateNotice.post(app, release.version, question)
    }

    private fun savedRelease(): Release? {
        val saved = prefs.getString(KEY_FOUND, null) ?: return null
        val release = try {
            Json.decodeFromString(Release.serializer(), saved)
        } catch (e: IllegalArgumentException) {
            AppLog.w(TAG, "the saved release can't be read", e)
            return null
        }
        return release.takeIf { Releases.isNewer(it.version, BuildConfig.VERSION_NAME) }
    }
}
