package com.babapps.netlane.core.update

import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** A published version of Netlane. [sha256] is GitHub's own checksum of the APK, when it gave one. */
@Serializable
data class Release(val version: String, val apkUrl: String, val sizeBytes: Long, val sha256: String? = null)

/** Reads GitHub's answer about the latest release and compares versions. */
object Releases {
    /** Far above any real Netlane APK (about 4 MB); a bigger file is refused instead of filling the phone. */
    const val MAX_APK_BYTES = 50_000_000L
    private const val SHA_PREFIX = "sha256:"
    private val SHA_256 = Regex("[0-9a-f]{64}")
    private val VERSION = Regex("""\d{1,6}(\.\d{1,6}){0,3}""")
    private val json = Json { ignoreUnknownKeys = true }

    @Serializable
    private class Answer(
        @SerialName("tag_name") val tag: String,
        val draft: Boolean = false,
        val prerelease: Boolean = false,
        val assets: List<Asset> = emptyList(),
    )

    @Serializable
    private class Asset(
        val name: String,
        val size: Long,
        val digest: String? = null,
        @SerialName("browser_download_url") val url: String,
    )

    /** The release in [text], or null when it isn't one to install. The APK must come from under [downloads]. */
    fun parse(text: String, downloads: String): Release? {
        val answer = try {
            json.decodeFromString(Answer.serializer(), text)
        } catch (e: SerializationException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        val version = answer.tag.removePrefix("v")
        if (answer.draft || answer.prerelease || !VERSION.matches(version)) return null
        val apk = answer.assets.singleOrNull { it.name.endsWith(".apk") } ?: return null
        // GitHub ignores capitals in a repo's name and answers with its current spelling, which a rename can change.
        if (!apk.url.startsWith(downloads, ignoreCase = true) || apk.size !in 1..MAX_APK_BYTES) return null
        val sha = apk.digest?.takeIf { it.startsWith(SHA_PREFIX) }?.removePrefix(SHA_PREFIX)?.lowercase()?.takeIf(SHA_256::matches)
        return Release(version, apk.url, apk.size, sha)
    }

    /** True when [remote] is a higher version than [installed]. Anything unreadable is never "newer". */
    fun isNewer(remote: String, installed: String): Boolean {
        val a = parts(remote) ?: return false
        val b = parts(installed) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val diff = a.getOrElse(i) { 0 } - b.getOrElse(i) { 0 }
            if (diff != 0) return diff > 0
        }
        return false
    }

    private fun parts(version: String): List<Int>? =
        version.takeIf(VERSION::matches)?.split('.')?.map { it.toInt() }

    /** Whether [everyMs] has passed since the last check. A clock set back counts as due. */
    fun isDue(lastMs: Long, nowMs: Long, everyMs: Long): Boolean = nowMs < lastMs || nowMs - lastMs >= everyMs
}
