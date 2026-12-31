package com.babapps.netlane.core.store

import com.babapps.netlane.core.engine.QueryEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** One installed app as the Apps tab shows it; saved so the tab opens instantly next time. */
@Serializable
data class CachedApp(
    val packageName: String,
    val label: String,
    val uid: Int,
    val isSystem: Boolean,
    val group: AppGroup? = null,
)

/** Groups for the Apps tab, from Android's app category (set by each app) and whether it opens web links. */
@Serializable
enum class AppGroup(val label: String) {
    Browsers("Browsers"), Games("Games"), Social("Social"), Video("Video"), Music("Music"), News("News"),
    Maps("Maps"), Photos("Photos"), Work("Work");

    companion object {
        /** [category] is ApplicationInfo.category: 0 game, 1 audio, 2 video, 3 image, 4 social, 5 news, 6 maps, 7 productivity. */
        fun from(category: Int, isBrowser: Boolean): AppGroup? = if (isBrowser) Browsers else when (category) {
            0 -> Games
            1 -> Music
            2 -> Video
            3 -> Photos
            4 -> Social
            5 -> News
            6 -> Maps
            7 -> Work
            else -> null
        }
    }
}

private val json = Json { ignoreUnknownKeys = true }

object AppListCodec {
    private val serializer = ListSerializer(CachedApp.serializer())

    fun encode(apps: List<CachedApp>): String = json.encodeToString(serializer, apps)

    /** null when the file is missing, broken or from an incompatible version: the caller just rebuilds the list. */
    fun decode(text: String): List<CachedApp>? =
        try {
            json.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
}

@Serializable
private data class StoredEvent(
    val t: Long,
    val uid: Int? = null,
    val pkgs: List<String> = emptyList(),
    val name: String,
    val type: Int,
    val server: String,
    val ms: Long,
    val rcode: Int,
    val cache: Boolean = false,
    val error: String? = null,
    val backupFor: String? = null,
)

/** The query log as one JSON object per line, newest first. A damaged line is skipped, not fatal. */
object LogCodec {
    fun encode(events: List<QueryEvent>): String = events.joinToString("\n") { e ->
        json.encodeToString(
            StoredEvent.serializer(),
            StoredEvent(e.timeMs, e.uid, e.packages, e.name, e.type, e.profileId, e.latencyMs, e.rcode, e.fromCache, e.error, e.backupFor),
        )
    }

    fun decode(text: String): List<QueryEvent> = text.lineSequence()
        .filter { it.isNotBlank() }
        .mapNotNull { line ->
            try {
                val s = json.decodeFromString(StoredEvent.serializer(), line)
                QueryEvent(s.t, s.uid, s.pkgs, s.name, s.type, s.server, s.ms, s.rcode, s.cache, s.error, s.backupFor)
            } catch (e: SerializationException) {
                null
            } catch (e: IllegalArgumentException) {
                null
            }
        }
        .toList()
}

/** What the log keeps: the last 24 hours, at most [MAX_ENTRIES], newest first. */
object LogRetention {
    const val MAX_AGE_MS = 24 * 60 * 60 * 1000L
    const val MAX_ENTRIES = 5_000

    fun prune(newestFirst: List<QueryEvent>, nowMs: Long): List<QueryEvent> =
        newestFirst.asSequence().filterNot { isExpired(it, nowMs) }.take(MAX_ENTRIES).toList()

    fun hasExpired(events: List<QueryEvent>, nowMs: Long): Boolean = events.any { isExpired(it, nowMs) }

    private fun isExpired(event: QueryEvent, nowMs: Long): Boolean = nowMs - event.timeMs > MAX_AGE_MS
}
