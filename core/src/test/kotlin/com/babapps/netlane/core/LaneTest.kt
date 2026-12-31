package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.Lane
import com.babapps.netlane.core.model.laneOf
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class LaneTest {
    @Test
    fun `each built-in server gets the colour of what it does`() {
        val expected = mapOf(
            "adguard" to Lane.Ads,
            "quad9" to Lane.Safe, "cloudflare-family" to Lane.Safe, "adguard-family" to Lane.Safe, "cleanbrowsing-family" to Lane.Safe,
            "cloudflare" to Lane.Open, "google" to Lane.Open, "controld" to Lane.Open,
            BuiltInServers.NETWORK_ID to Lane.None,
        )
        assertEquals(expected, BuiltInServers.all.associate { it.id to laneOf(it.id) })
    }

    @Test
    fun `a server the user added has no colour, as nobody knows what it filters`() {
        assertEquals(Lane.None, laneOf("my-own"))
    }

    @Test
    fun `only an app with its own server gets that server's colour`() {
        assertEquals(Lane.Ads, laneOf(AppChoice.UseProfile("adguard")))
        for (choice in listOf(AppChoice.Default, AppChoice.Bypass, AppChoice.Block)) assertEquals(Lane.None, laneOf(choice))
    }
}
