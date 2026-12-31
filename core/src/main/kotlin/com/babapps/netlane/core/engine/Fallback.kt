package com.babapps.netlane.core.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Remembers servers that keep failing on the current network. After [FAILURES_TO_MARK_DOWN] failures in a row a
 * server is skipped for [COOLDOWN_MS], then tried again; one answer clears it. [down] feeds the "using a backup" note.
 */
class ServerHealth(private val clock: () -> Long = System::currentTimeMillis) {
    private val failures = HashMap<String, Int>()
    private val downUntil = HashMap<String, Long>()
    private val downState = MutableStateFlow<Set<String>>(emptySet())
    val down: StateFlow<Set<String>> = downState.asStateFlow()

    @Synchronized
    fun isDown(id: String): Boolean {
        val until = downUntil[id] ?: return false
        return clock() < until
    }

    @Synchronized
    fun failed(id: String) {
        val count = (failures[id] ?: 0) + 1
        failures[id] = count
        if (count >= FAILURES_TO_MARK_DOWN) {
            downUntil[id] = clock() + COOLDOWN_MS
            downState.update { it + id }
        }
    }

    @Synchronized
    fun succeeded(id: String) {
        failures.remove(id)
        if (downUntil.remove(id) != null) downState.update { it - id }
    }

    /** New network: everything gets a fresh chance. */
    @Synchronized
    fun reset() {
        failures.clear()
        downUntil.clear()
        downState.value = emptySet()
    }

    companion object {
        const val FAILURES_TO_MARK_DOWN = 3
        const val COOLDOWN_MS = 60_000L
    }
}
