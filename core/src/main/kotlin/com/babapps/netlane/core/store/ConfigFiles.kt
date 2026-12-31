package com.babapps.netlane.core.store

import com.babapps.netlane.core.model.AppConfig
import com.babapps.netlane.core.model.ConfigCodec
import java.io.File
import java.io.FileOutputStream
import java.io.IOException

/**
 * The settings file and a second copy of it. Each is written to a temporary file, forced to storage and then renamed, so
 * a phone that loses power halfway keeps the old one; if the settings are damaged anyway, the copy takes over.
 */
class ConfigFiles(private val file: File) {
    /** [config] is null when nothing readable was found. [problem]: why the settings file itself could not be read. */
    data class Loaded(val config: AppConfig?, val problem: Exception? = null, val isFromCopy: Boolean = false)

    private class Read(val config: AppConfig? = null, val problem: Exception? = null)

    private val copy = File(file.parentFile, file.name + ".copy")
    private val unreadable = File(file.parentFile, file.name + ".unreadable")

    fun load(): Loaded {
        val main = read(file)
        if (main.config != null) return Loaded(main.config)
        if (main.problem != null) keepUnreadable()
        val saved = read(copy).config
        return Loaded(saved, main.problem, isFromCopy = saved != null)
    }

    @Throws(IOException::class)
    fun save(config: AppConfig) {
        val text = ConfigCodec.encode(config)
        write(file, text)
        write(copy, text)
    }

    /** False when either file is missing or damaged, they differ (the app ended between the two), or are from another phone. */
    fun areUpToDate(deviceKey: String): Boolean {
        val config = read(file).config
        return config != null && config.deviceKey == deviceKey && config == read(copy).config
    }

    private fun read(from: File): Read {
        if (!from.exists()) return Read()
        return try {
            var problem: Exception? = null
            val config = ConfigCodec.decodeOrNull(from.readText()) { problem = it }
            Read(config, problem)
        } catch (e: IOException) {
            Read(problem = e)
        }
    }

    /** The next save replaces the damaged file; keep it, so nothing is lost for good. */
    private fun keepUnreadable() {
        try {
            file.copyTo(unreadable, overwrite = true)
        } catch (e: IOException) {
            // Best effort: the problem with the settings themselves is what gets reported.
        }
    }

    private fun write(to: File, text: String) {
        val tmp = File(to.parentFile, to.name + ".tmp")
        FileOutputStream(tmp).use {
            it.write(text.toByteArray())
            it.fd.sync()
        }
        if (!tmp.renameTo(to)) throw IOException("rename failed")
    }
}
