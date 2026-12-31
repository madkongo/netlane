package com.babapps.netlane.core

import com.babapps.netlane.core.engine.Speed
import com.babapps.netlane.core.model.BuiltInServers
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.Transport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class SpeedTest {
    private fun doh(id: String) = ServerProfile(id, id, Transport.Doh("https://$id/dns-query"))

    @Test
    fun `a server's speed is the median of its good tries`() {
        assertEquals(20L, Speed.typical(listOf(300L, 20L, 18L, 25L)))
        assertEquals(30L, Speed.typical(listOf(null, 30L, null)))
        assertNull(Speed.typical(listOf(null, null)))
    }

    @Test
    fun `fastest picks the lowest encrypted server`() {
        val servers = listOf(doh("a"), doh("b"), doh("c"))
        assertEquals("b", Speed.fastest(servers, mapOf("a" to 40L, "b" to 12L, "c" to null)))
    }

    @Test
    fun `unencrypted servers are never suggested, even when quicker`() {
        val network = BuiltInServers.all.first { it.id == BuiltInServers.NETWORK_ID }
        val plain = ServerProfile("p", "P", Transport.Plain(listOf("9.9.9.9")))
        assertEquals("a", Speed.fastest(listOf(network, plain, doh("a")), mapOf(network.id to 5L, "p" to 6L, "a" to 30L)))
    }

    @Test
    fun `nothing answered means no suggestion`() {
        assertNull(Speed.fastest(listOf(doh("a")), mapOf("a" to null)))
    }
}
