package com.babapps.netlane.core.store

import com.babapps.netlane.core.engine.QueryEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet

/** Counts since the tunnel started (not saved). "identified" = the query was traced to a normal app (spike S1's figure). */
data class LogStats(val total: Int = 0, val identified: Int = 0, val failed: Int = 0, val cached: Int = 0) {
    val identifiedPercent: Int get() = if (total == 0) 0 else identified * 100 / total
}

/**
 * Queries of the last 24 hours (at most [LogRetention.MAX_ENTRIES]), newest first. Saved to [file] on
 * this phone only, a few seconds after the last change, so the log survives Netlane restarting.
 * [stats] count since the tunnel last started and are not saved.
 */
class QueryLog(
    private val file: File,
    private val scope: CoroutineScope,
    private val now: () -> Long = System::currentTimeMillis,
    private val saveDelayMs: Long = SAVE_DELAY_MS,
    private val expiryCheckMs: Long = EXPIRY_CHECK_MS,
    private val onProblem: (String, IOException) -> Unit = { _, _ -> },
) {
    private val eventsState = MutableStateFlow<List<QueryEvent>>(emptyList())
    private val statsState = MutableStateFlow(LogStats())
    private val writeLock = Mutex()
    private var pendingSave: Job? = null
    val events: StateFlow<List<QueryEvent>> = eventsState.asStateFlow()
    val stats: StateFlow<LogStats> = statsState.asStateFlow()

    init {
        scope.launch(Dispatchers.IO) {
            val saved = writeLock.withLock { read() }
            eventsState.update { current -> LogRetention.prune(current + saved, now()) }
            if (LogRetention.hasExpired(saved, now())) save()
            // While nothing is looked up nothing is saved either, so old entries need their own check.
            while (isActive) {
                delay(expiryCheckMs)
                saveIfExpired()
            }
        }
    }

    fun record(event: QueryEvent, keepInList: Boolean) {
        statsState.update {
            it.copy(
                total = it.total + 1,
                identified = it.identified + if (isAppUid(event.uid)) 1 else 0,
                failed = it.failed + if (event.error != null) 1 else 0,
                cached = it.cached + if (event.fromCache) 1 else 0,
            )
        }
        if (!keepInList) return
        eventsState.update { listOf(event) + it.take(LogRetention.MAX_ENTRIES - 1) }
        scheduleSave()
    }

    /** New tunnel session: counters restart, the saved list stays. */
    fun resetStats() {
        statsState.value = LogStats()
    }

    fun clear() {
        pendingSave?.cancel()
        eventsState.value = emptyList()
        statsState.value = LogStats()
        scope.launch(Dispatchers.IO) { writeLock.withLock { file.delete() } }
    }

    /** Remove what is older than 24 hours now, e.g. when Netlane is opened after days without a lookup. */
    fun dropOld() {
        scope.launch(Dispatchers.IO) { saveIfExpired() }
    }

    private suspend fun saveIfExpired() {
        if (LogRetention.hasExpired(eventsState.value, now())) save()
    }

    /** Writes the list as it is once the lock is ours, so an older copy can't come back after [clear]. */
    private suspend fun save(): List<QueryEvent> = writeLock.withLock {
        eventsState.updateAndGet { LogRetention.prune(it, now()) }.also(::write)
    }

    @Synchronized
    private fun scheduleSave() {
        if (pendingSave?.isActive == true) return
        pendingSave = scope.launch(Dispatchers.IO) {
            delay(saveDelayMs)
            val kept = save()
            // Queries that arrived while this save ran are written by the next one. Compared by content: the state keeps
            // its old list when pruning removed nothing, so comparing by identity saved again every few seconds, forever.
            if (eventsState.value != kept) scheduleSaveAfterThis()
        }
    }

    private fun scheduleSaveAfterThis() = scope.launch { pendingSave?.join(); scheduleSave() }

    private fun read(): List<QueryEvent> =
        try {
            if (file.exists()) LogCodec.decode(file.readText()) else emptyList()
        } catch (e: IOException) {
            onProblem("could not read the saved log", e)
            emptyList()
        }

    private fun write(events: List<QueryEvent>) {
        try {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(LogCodec.encode(events))
            if (!tmp.renameTo(file)) throw IOException("rename failed")
        } catch (e: IOException) {
            onProblem("could not save the log", e)
        }
    }

    companion object {
        private const val SAVE_DELAY_MS = 5_000L
        private const val EXPIRY_CHECK_MS = 60 * 60_000L
        private const val PER_USER_RANGE = 100_000
        private const val FIRST_APP_UID = 10_000

        fun isAppUid(uid: Int?): Boolean = uid != null && uid % PER_USER_RANGE >= FIRST_APP_UID
    }
}
