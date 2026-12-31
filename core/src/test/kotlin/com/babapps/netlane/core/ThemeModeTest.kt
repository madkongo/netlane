package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.ConfigCodec
import com.babapps.netlane.core.model.ThemeMode
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ThemeModeTest {
    @Test
    fun `settings saved before the theme choice existed follow the phone`() {
        assertEquals(ThemeMode.System, ConfigCodec.decode("{}").theme)
    }

    @Test
    fun `a chosen theme survives saving and loading`() {
        for (mode in ThemeMode.entries) {
            assertEquals(mode, ConfigCodec.decode(ConfigCodec.encode(AppConfig(theme = mode))).theme)
        }
    }
}
