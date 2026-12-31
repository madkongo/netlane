package com.babapps.netlane.core

import com.babapps.netlane.core.engine.RuleBook
import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class RuleBookTest {
    private val config = AppConfig(
        defaultProfileId = "cloudflare",
        appRules = mapOf(
            "com.game" to AppChoice.UseProfile("quad9"),
            "com.browser" to AppChoice.UseProfile("adguard"),
            "com.bank" to AppChoice.Bypass,
            "com.plain" to AppChoice.Default,
        ),
    )
    private val book = RuleBook.from(config, knownProfileIds = setOf("cloudflare", "quad9", "adguard"))

    @Test
    fun `app with a rule gets its profile, others the default`() {
        assertEquals("quad9", book.profileFor(listOf("com.game")))
        assertEquals("cloudflare", book.profileFor(listOf("com.other")))
        assertEquals("cloudflare", book.profileFor(listOf("com.plain")))
        assertEquals("cloudflare", book.profileFor(emptyList()))
    }

    @Test
    fun `shared uid takes the first package that has a rule`() {
        assertEquals("adguard", book.profileFor(listOf("com.other", "com.browser")))
    }

    @Test
    fun `rule pointing at a deleted profile falls back to the default`() {
        val stale = RuleBook.from(config, knownProfileIds = setOf("cloudflare"))
        assertEquals("cloudflare", stale.profileFor(listOf("com.game")))
    }

    @Test
    fun `ttl is capped only when more than one profile is in use`() {
        assertTrue(book.capTtl)
        val single = RuleBook.from(AppConfig(defaultProfileId = "cloudflare"), setOf("cloudflare"))
        assertFalse(single.capTtl)
        val sameAsDefault = RuleBook.from(
            AppConfig(defaultProfileId = "cloudflare", appRules = mapOf("x" to AppChoice.UseProfile("cloudflare"))),
            setOf("cloudflare"),
        )
        assertFalse(sameAsDefault.capTtl)
    }

    @Test
    fun `bypass packages are listed for the tunnel`() {
        assertEquals(setOf("com.bank", com.babapps.netlane.core.model.AutoRules.ANDROID_AUTO), RuleBook.bypassPackages(config))
    }
}
