package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppChoice
import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.ServerProfile
import com.babapps.netlane.core.model.Transport
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConfigCodecTest {
    @Test
    fun `config survives a round trip`() {
        val config = AppConfig(
            enabled = true,
            defaultProfileId = "quad9",
            customProfiles = listOf(ServerProfile("c1", "Mine", Transport.Dot("dns.example"))),
            appRules = mapOf("a" to AppChoice.Bypass, "b" to AppChoice.UseProfile("c1"), "c" to AppChoice.Default),
        )
        assertEquals(config, ConfigCodec.decode(ConfigCodec.encode(config)))
    }

    @Test
    fun `broken or empty file gives the defaults`() {
        assertEquals(AppConfig(), ConfigCodec.decode("{not json"))
        assertEquals(AppConfig(), ConfigCodec.decode(""))
    }

    @Test
    fun `unknown fields from a newer version are ignored`() {
        assertEquals(AppConfig(enabled = true), ConfigCodec.decode("""{"enabled":true,"futureThing":5}"""))
    }
}
