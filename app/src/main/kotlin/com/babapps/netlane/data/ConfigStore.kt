package com.babapps.netlane.data

import com.babapps.netlane.diag.AppLog
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.forThisPhone
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException

/** The user's settings as one immutable value, saved to a JSON file after every change (write-then-rename). */
class ConfigStore(private val file: File, private val scope: CoroutineScope, private val deviceKey: String) {
    private val state = MutableStateFlow(load())

    private fun savedKey(): String? = try {
        if (file.exists()) ConfigCodec.decode(file.readText()).deviceKey else null
    } catch (e: IOException) {
        null
    }
    private val writeLock = Mutex()

    // Must come after writeLock: init blocks run in declaration order, and this coroutine can start at once
    // (an earlier order crashed about one start in three on the OP9, 2026-12-20).
    init {
        // Stamp this phone's key on disk at once (settings from older versions have none), so a later Android backup
        // can't carry "on" and the Play consents to a new phone as if they were made there.
        scope.launch(Dispatchers.IO) { writeLock.withLock { if (savedKey() != deviceKey) save(state.value) } }
    }

    val config: StateFlow<AppConfig> = state.asStateFlow()

    fun update(transform: (AppConfig) -> AppConfig) {
        state.update(transform)
        scope.launch(Dispatchers.IO) { writeLock.withLock { save(state.value) } }
    }

    /** Settings restored by Android's backup onto a new phone keep their choices but not this-phone state. */
    private fun load(): AppConfig =
        try {
            (if (file.exists()) ConfigCodec.decode(file.readText(), onProblem = ::keepUnreadable) else AppConfig()).forThisPhone(deviceKey)
        } catch (e: IOException) {
            AppLog.problem(UNREADABLE, e)
            AppConfig(deviceKey = deviceKey)
        }

    /** The defaults are about to replace the file: keep the old one, so nothing is lost for good. */
    private fun keepUnreadable(problem: Exception) {
        AppLog.problem(UNREADABLE, problem)
        try {
            file.copyTo(File(file.parentFile, file.name + ".unreadable"), overwrite = true)
        } catch (e: IOException) {
            AppLog.w(TAG, "could not keep the unreadable settings", e)
        }
    }

    private fun save(config: AppConfig) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(ConfigCodec.encode(config))
            if (!tmp.renameTo(file)) throw IOException("rename failed")
        } catch (e: IOException) {
            AppLog.e(TAG, "could not save settings", e)
        }
    }

    private companion object {
        const val TAG = "Netlane"
        const val UNREADABLE = "could not read the settings, using defaults"
    }
}
