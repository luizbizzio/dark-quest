package com.luizbizzio.darkquest

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import java.util.Locale

/**
 * In-app language. Empty tag = follow the headset language (default).
 * The list matches the 25 languages Meta Quest supports.
 */
internal object Language {
    /** BCP 47 tag to native name. */
    val supported: List<Pair<String, String>> = listOf(
        "cs" to "Čeština",
        "da" to "Dansk",
        "de" to "Deutsch",
        "el" to "Ελληνικά",
        "en-US" to "English (US)",
        "en-GB" to "English (UK)",
        "es-ES" to "Español (España)",
        "es-419" to "Español (Latinoamérica)",
        "fi" to "Suomi",
        "fr" to "Français",
        "it" to "Italiano",
        "ja" to "日本語",
        "ko" to "한국어",
        "nb" to "Norsk",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "pt-BR" to "Português (Brasil)",
        "pt-PT" to "Português (Portugal)",
        "ro" to "Română",
        "ru" to "Русский",
        "sv" to "Svenska",
        "tr" to "Türkçe",
        "zh-CN" to "简体中文",
        "zh-HK" to "繁體中文（香港）",
        "zh-TW" to "繁體中文（台灣）",
    )

    private fun prefs(c: Context) = c.getSharedPreferences("ui", Context.MODE_PRIVATE)
    fun current(c: Context): String = prefs(c).getString("language", "") ?: ""
    fun set(c: Context, tag: String) { prefs(c).edit().putString("language", tag).commit() }

    /** Context whose resources use the chosen language; unchanged when following the headset. */
    fun wrap(c: Context): Context {
        val tag = current(c)
        if (tag.isEmpty()) return c
        val config = Configuration(c.resources.configuration)
        config.setLocales(LocaleList(Locale.forLanguageTag(tag)))
        return c.createConfigurationContext(config)
    }

    /** Native name of the language in use, for the language pill (the headset language when automatic). */
    fun label(c: Context): String {
        val tag = current(c)
        supported.firstOrNull { it.first == tag }?.let { return it.second }
        val system = c.resources.configuration.locales[0]
        if (system.language == "es" && system.country != "ES") return "Español (Latinoamérica)"
        return supported.firstOrNull { Locale.forLanguageTag(it.first).let { l ->
            l.language == system.language && (l.country.isEmpty() || l.country == system.country)
        } }?.second ?: supported.firstOrNull { Locale.forLanguageTag(it.first).language == system.language }?.second
            ?: system.getDisplayName(system)
    }
}
