package com.babapps.netlane.core

import com.babapps.netlane.core.store.AppGroup
import com.babapps.netlane.core.store.AppListCodec
import com.babapps.netlane.core.store.CachedApp
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

class AppGroupTest {
    @Test
    fun `android categories map to groups`() {
        assertEquals(AppGroup.Games, AppGroup.from(category = 0, isBrowser = false))
        assertEquals(AppGroup.Music, AppGroup.from(category = 1, isBrowser = false))
        assertEquals(AppGroup.Video, AppGroup.from(category = 2, isBrowser = false))
        assertEquals(AppGroup.Social, AppGroup.from(category = 4, isBrowser = false))
        assertNull(AppGroup.from(category = -1, isBrowser = false))
        assertNull(AppGroup.from(category = 99, isBrowser = false))
    }

    @Test
    fun `a browser is a browser whatever its category`() {
        assertEquals(AppGroup.Browsers, AppGroup.from(category = 7, isBrowser = true))
    }

    @Test
    fun `saved lists without groups still load`() {
        val old = """[{"packageName":"a","label":"A","uid":1,"isSystem":false}]"""
        assertEquals(listOf(CachedApp("a", "A", 1, false)), AppListCodec.decode(old))
        val withGroup = listOf(CachedApp("g", "G", 2, false, AppGroup.Games))
        assertEquals(withGroup, AppListCodec.decode(AppListCodec.encode(withGroup)))
    }
}
