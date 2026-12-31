package com.babapps.netlane.i18n

import android.annotation.SuppressLint
import android.content.Context
import com.babapps.netlane.diag.AppLog
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * The languages Netlane can be shown in, and the user's choice. The phone's language applies when nothing is chosen.
 *
 * [CANDIDATES] is the one list to edit. A language shows in the picker only once its translation folder exists
 * (values-de, values-pt-rBR, values-zh-rCN, values-zh-rTW, ...): AGP lists those folders in the generated locale
 * config, which [available] reads, so a tag with no translation yet stays hidden.
 */
object AppLanguages {
    /** BCP-47 tags, English (the default resources) first. */
    val CANDIDATES: List<String> = listOf(
        "en", "ar", "bn", "de", "el", "es", "fa", "fr", "he", "hu", "it", "pl", "pt-BR", "ru", "tr", "uk", "vi",
        "zh-CN", "zh-TW",
    )

    private const val DEFAULT_TAG = "en"
    private const val TAG = "Netlane"
    private const val ANDROID_NS = "http://schemas.android.com/apk/res/android"

    /** [CANDIDATES] that ship a translation. English is always there: it is the default resources. */
    fun available(context: Context): List<String> {
        val shipped = shippedTags(context)
        return CANDIDATES.filter { it == DEFAULT_TAG || shipped.any { s -> sameLanguage(s, it) } }
    }

    /** The chosen tag, or "" for the phone's language. */
    fun current(): String {
        val locales = AppCompatDelegate.getApplicationLocales()
        return if (locales.isEmpty) "" else locales[0]?.toLanguageTag().orEmpty()
    }

    /** The candidate that [tag] means ("en-US" is English), or "" for the phone's language. */
    fun matching(tag: String): String = if (tag.isEmpty()) "" else CANDIDATES.firstOrNull { sameLanguage(tag, it) } ?: tag

    /** "Deutsch", "Français", "עברית": each language in its own words. */
    fun nativeName(tag: String): String {
        val locale = Locale.forLanguageTag(tag)
        return locale.getDisplayName(locale).replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    }

    /** Applies at once; "" goes back to the phone's language. Android recreates the open screen. */
    fun choose(context: Context, tag: String) {
        LocalizedContext.remember(context, tag)
        val list = if (tag.isEmpty()) LocaleListCompat.getEmptyLocaleList() else LocaleListCompat.forLanguageTags(tag)
        AppCompatDelegate.setApplicationLocales(list)
    }

    private fun sameLanguage(a: String, b: String): Boolean {
        val x = Locale.forLanguageTag(a)
        val y = Locale.forLanguageTag(b)
        if (x.language != y.language) return false
        // "en-US" (the default resources) is English; regions only tell apart languages listed with one (pt-BR, zh-TW).
        return y.country.isEmpty() || x.country.isEmpty() && y.language != "zh" || x.country == y.country
    }

    /** Locale names in the build's generated locale config (one per values-<locale> folder). */
    private fun shippedTags(context: Context): List<String> {
        @SuppressLint("DiscouragedApi") // AGP generates this resource at build time; there is no R field to use
        val id = context.resources.getIdentifier("_generated_res_locale_config", "xml", context.packageName)
        if (id == 0) return emptyList()
        return try {
            val parser = context.resources.getXml(id)
            buildList {
                while (parser.next() != XmlPullParser.END_DOCUMENT) {
                    if (parser.eventType == XmlPullParser.START_TAG && parser.name == "locale") {
                        parser.getAttributeValue(ANDROID_NS, "name")?.let(::add)
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.w(TAG, "could not read the locale config", e)
            emptyList()
        }
    }
}
