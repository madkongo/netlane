package com.babapps.netlane.core

import com.babapps.netlane.core.update.WhatsNew
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WhatsNewTest {
    private val noted = listOf(22, 21, 20, 19, 18)

    @Test
    fun `after an update only the newer notes show, newest first`() =
        assertEquals(listOf(20, 19), WhatsNew.due(noted, seen = 18, installed = 20))

    @Test
    fun `nothing shows twice, or after an update without notes`() {
        assertEquals(emptyList<Int>(), WhatsNew.due(noted, seen = 20, installed = 20))
        assertEquals(emptyList<Int>(), WhatsNew.due(noted, seen = 22, installed = 23))
    }

    @Test
    fun `an app from before the notes existed shows the newest few`() =
        assertEquals(listOf(22, 21, 20), WhatsNew.due(noted, seen = 0, installed = 22))
}
