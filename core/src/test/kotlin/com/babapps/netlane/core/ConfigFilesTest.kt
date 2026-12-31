package com.babapps.netlane.core

import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.store.ConfigFiles
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

class ConfigFilesTest {
    @TempDir
    lateinit var dir: File
    private val main by lazy { File(dir, "config.json") }
    private val copy by lazy { File(dir, "config.json.copy") }
    private val unreadable by lazy { File(dir, "config.json.unreadable") }
    private val files by lazy { ConfigFiles(main) }
    private val mine = AppConfig(enabled = true, defaultProfileId = "quad9", deviceKey = "phone")

    @Test
    fun `a new install has nothing to load and no problem`() {
        val loaded = files.load()
        assertNull(loaded.config)
        assertNull(loaded.problem)
        assertFalse(loaded.isFromCopy)
    }

    @Test
    fun `saved settings load again`() {
        files.save(mine)
        val loaded = files.load()
        assertEquals(mine, loaded.config)
        assertNull(loaded.problem)
        assertFalse(loaded.isFromCopy)
    }

    @Test
    fun `damaged settings come back from the copy, with the latest change`() {
        files.save(mine)
        files.save(mine.copy(defaultProfileId = "cloudflare"))
        for (damage in listOf("", "{half", "\u0000\u0000\u0000", "[]")) {
            main.writeText(damage)
            val loaded = files.load()
            assertEquals("cloudflare", loaded.config?.defaultProfileId, "damage: '$damage'")
            assertTrue(loaded.isFromCopy)
            assertNotNull(loaded.problem)
            assertEquals(damage, unreadable.readText())
        }
    }

    @Test
    fun `settings that went missing come back from the copy`() {
        files.save(mine)
        assertTrue(main.delete())
        val loaded = files.load()
        assertEquals(mine, loaded.config)
        assertTrue(loaded.isFromCopy)
        assertNull(loaded.problem)
    }

    @Test
    fun `with both damaged there is nothing to load, and the damaged file is kept`() {
        files.save(mine)
        main.writeText("{half")
        copy.writeText("{half too")
        val loaded = files.load()
        assertNull(loaded.config)
        assertNotNull(loaded.problem)
        assertEquals("{half", unreadable.readText())
    }

    @Test
    fun `a damaged copy does not matter while the settings are fine`() {
        files.save(mine)
        copy.writeText("{half")
        assertEquals(mine, files.load().config)
        assertNull(files.load().problem)
    }

    @Test
    fun `both files must be readable, the same and from this phone, or they are written again`() {
        assertFalse(files.areUpToDate("phone"))
        files.save(mine)
        assertTrue(files.areUpToDate("phone"))
        assertFalse(files.areUpToDate("another phone"))
        assertTrue(copy.delete()) // settings from before there was a copy
        assertFalse(files.areUpToDate("phone"))
        copy.writeText("{half")
        assertFalse(files.areUpToDate("phone"))
        files.save(mine.copy(defaultProfileId = "cloudflare"))
        val older = copy.readText()
        files.save(mine)
        copy.writeText(older)
        assertFalse(files.areUpToDate("phone"))
    }
}
