package com.kuzma.metr.data

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

enum class AppLanguage(val tag: String, val nativeLabel: String) {
    ENGLISH("en", "🇬🇧 English"),
    RUSSIAN("ru", "🇷🇺 Русский"),
    CZECH("cs", "🇨🇿 Čeština"),
    GERMAN("de", "🇩🇪 Deutsch"),
    FRENCH("fr", "🇫🇷 Français"),
    POLISH("pl", "🇵🇱 Polski"),
    SPANISH("es", "🇪🇸 Español"),
    JAPANESE("ja", "🇯🇵 日本語"),
    CHINESE("zh-CN", "🇨🇳 中文"),
    UKRAINIAN("uk", "🇺🇦 Українська"),
    BELARUSIAN("be", "🇧🇾 Беларуская"),
    GEORGIAN("ka", "🇬🇪 ქართული"),
    KAZAKH("kk", "🇰🇿 Қазақша"),
    ;

    companion object {
        val supportedTags = entries.map { it.tag }

        fun fromTag(tag: String?): AppLanguage? = entries.firstOrNull {
            it.tag.equals(tag, ignoreCase = true)
        }

        fun resolveSystemOrDefault(systemLocale: Locale = Locale.getDefault()): AppLanguage {
            val language = systemLocale.language.lowercase(Locale.ROOT)
            val country = systemLocale.country.uppercase(Locale.ROOT)
            return when {
                language == "zh" && country == "CN" -> CHINESE
                language == "zh" -> CHINESE
                else -> entries.firstOrNull { it.tag.substringBefore('-') == language } ?: ENGLISH
            }
        }

        fun resolveTag(languageTag: String?): String = (fromTag(languageTag) ?: resolveSystemOrDefault()).tag

        fun currentTag(): String? =
            AppCompatDelegate.getApplicationLocales()
                .toLanguageTags()
                .takeIf { it.isNotBlank() }

        fun apply(languageTag: String?) {
            val resolved = resolveTag(languageTag)
            AppCompatDelegate.setApplicationLocales(
                LocaleListCompat.forLanguageTags(resolved)
            )
        }
    }
}
