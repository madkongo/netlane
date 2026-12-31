package com.babapps.netlane.core

import com.babapps.netlane.core.update.Release
import com.babapps.netlane.core.update.Releases
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ReleasesTest {
    private val downloads = "https://github.com/madkongo/netlane/releases/download/"
    private val sha = "a".repeat(64)

    private fun answer(
        tag: String = "v0.9.7",
        url: String = downloads + "v0.9.7/Netlane.apk",
        extra: String = "",
        size: Long = 4_000_000,
        digest: String = "\"sha256:$sha\"",
        name: String = "Netlane.apk",
    ) = """{"tag_name":"$tag",$extra"body":"x","assets":[{"name":"notes.txt","size":3,"browser_download_url":"${downloads}n.txt"},
        {"name":"$name","size":$size,"digest":$digest,"browser_download_url":"$url"}]}"""

    @Test
    fun `a normal release is read`() =
        assertEquals(Release("0.9.7", downloads + "v0.9.7/Netlane.apk", 4_000_000, sha), Releases.parse(answer(), downloads))

    @Test
    fun `a missing or odd checksum is left out, not trusted`() {
        assertNull(Releases.parse(answer(digest = "null"), downloads)!!.sha256)
        assertNull(Releases.parse(answer(digest = "\"md5:abc\""), downloads)!!.sha256)
    }

    @Test
    fun `GitHub's own spelling of the repo is accepted, whatever its capitals`() {
        val url = "https://github.com/madkongo/NetLane/releases/download/v0.9.7/Netlane.apk"
        assertEquals(url, Releases.parse(answer(url = url), downloads)?.apkUrl)
    }

    @Test
    fun `an APK from anywhere else is refused`() {
        assertNull(Releases.parse(answer(url = "https://example.com/Netlane.apk"), downloads))
        assertNull(Releases.parse(answer(url = "http://github.com/madkongo/netlane/releases/download/a.apk"), downloads))
        assertNull(Releases.parse(answer(url = "https://github.com/madkongo/NetLane-copy/releases/download/a.apk"), downloads))
    }

    @Test
    fun `test releases, drafts, odd tags, missing or huge APKs are refused`() {
        assertNull(Releases.parse(answer(extra = "\"prerelease\":true,"), downloads))
        assertNull(Releases.parse(answer(extra = "\"draft\":true,"), downloads))
        assertNull(Releases.parse(answer(tag = "v0.9.7-rc1"), downloads))
        assertNull(Releases.parse(answer(name = "Netlane.zip"), downloads))
        assertNull(Releases.parse(answer(size = Releases.MAX_APK_BYTES + 1), downloads))
    }

    @Test
    fun `an answer that is not a release gives nothing`() {
        assertNull(Releases.parse("", downloads))
        assertNull(Releases.parse("<html>", downloads))
        assertNull(Releases.parse("""{"message":"Not Found"}""", downloads))
    }

    @Test
    fun `versions compare by number, not by letters`() {
        assertTrue(Releases.isNewer("0.10.0", "0.9.9"))
        assertTrue(Releases.isNewer("1.0", "0.9.9"))
        assertTrue(Releases.isNewer("0.9.6.1", "0.9.6"))
        assertFalse(Releases.isNewer("0.9.6", "0.9.6"))
        assertFalse(Releases.isNewer("0.9.6.0", "0.9.6"))
        assertFalse(Releases.isNewer("0.9.5", "0.9.6"))
        assertFalse(Releases.isNewer("latest", "0.9.6"))
        assertFalse(Releases.isNewer("99999999999", "0.9.6"))
    }

    @Test
    fun `a check is due after the interval, and when the clock went back`() {
        assertFalse(Releases.isDue(lastMs = 1_000, nowMs = 1_500, everyMs = 1_000))
        assertTrue(Releases.isDue(lastMs = 1_000, nowMs = 2_000, everyMs = 1_000))
        assertTrue(Releases.isDue(lastMs = 5_000, nowMs = 1_000, everyMs = 1_000))
    }
}
