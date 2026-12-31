package com.babapps.netlane.core.update

/** Which release notes to show after an update. */
object WhatsNew {
    /** Someone who skipped several versions sees the newest few, not a wall of text. */
    const val MAX_SHOWN = 3

    /** Of the releases that have notes ([noted], as version codes), the ones newer than [seen], newest first. */
    fun due(noted: List<Int>, seen: Int, installed: Int): List<Int> =
        noted.filter { it in (seen + 1)..installed }.sortedDescending().take(MAX_SHOWN)
}
