package com.babapps.netlane.i18n

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import androidx.appcompat.app.AppCompatDelegate
import java.util.Locale

/**
 * A context whose strings follow the language chosen in Netlane, else the phone's.
 *
 * Android applies the per-app language to activities only. A service, the tile or the application context can still
 * read strings in the phone's language, so a notification would come out in English next to a Hebrew app.
 * Every notification's text and channel name is read from [of].
 */
object LocalizedContext {
    private const val PREFS = "language"
    private const val KEY_TAG = "tag"

    /** The chosen locale, or null for the phone's language. */
    fun chosenLocale(context: Context): Locale? {
        // Android 13+ keeps the per-app language itself, also when it was changed in Android's own settings.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val locales = context.getSystemService(LocaleManager::class.java)?.applicationLocales
            if (locales != null) return if (locales.isEmpty) null else locales[0]
        }
        val compat = AppCompatDelegate.getApplicationLocales()
        if (!compat.isEmpty) return compat[0]
        // Below 13, AppCompat knows the choice only after an activity opened in this process (not after a boot).
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_TAG, "").orEmpty()
        return if (stored.isEmpty()) null else Locale.forLanguageTag(stored)
    }

    fun of(base: Context): Context {
        val locale = chosenLocale(base) ?: return base
        val config = Configuration(base.resources.configuration)
        config.setLocale(locale)
        return base.createConfigurationContext(config)
    }

    /** Kept for Android 11 and 12, where nothing else remembers the choice for a process with no activity. */
    internal fun remember(context: Context, tag: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_TAG, tag).apply()
    }
}
