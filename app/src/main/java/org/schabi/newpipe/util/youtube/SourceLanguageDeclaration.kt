package org.schabi.newpipe.util.youtube

import java.util.Locale
import org.jsoup.Jsoup

/** Reads an author's explicit language field, not the language in which a title is written. */
object SourceLanguageDeclaration {
    private val field = Regex("(?imu)^\\s*(?:[-*•]\\s*)?(?:original\\s+(?:audio\\s+)?language|audio\\s+language|language|язык(?:\\s+(?:оригинала|аудиодорожки|озвучки))?|langue|idioma|sprache)\\s*[:：-]\\s*(.+?)\\s*$")
    private val names = listOf(
        "en" to "english|anglais|inglés|ingles|английский",
        "ru" to "russian|русский",
        "de" to "german|deutsch|allemand|немецкий",
        "es" to "spanish|español|espanol|castellano|испанский",
        "fr" to "french|français|francais|французский",
        "it" to "italian|italiano|итальянский",
        "ja" to "japanese|日本語|японский",
        "ko" to "korean|한국어|корейский",
        "zh" to "chinese|mandarin|中文|普通话|китайский",
        "ar" to "arabic|العربية|арабский",
        "lt" to "lithuanian|lietuvių|литовский",
        "lv" to "latvian|latviešu|латышский",
        "pt" to "portuguese|português|португальский",
        "hi" to "hindi|हिन्दी|хинди"
    ).flatMap { (code, aliases) -> aliases.split('|').map { it to code } }.toMap()

    fun resolve(description: String, html: Boolean = false): String? {
        val limited = description.take(32768)
        val text = if (html) Jsoup.parse(limited.replace(Regex("(?i)<br\\s*/?>|</(?:p|div|li|h[1-6])\\s*>"), "\n")).wholeText() else limited
        val values = field.findAll(text.replace("**", "")).map { it.groupValues[1].trim().lowercase(Locale.ROOT) }.toList()
        if (values.isEmpty()) return null
        val codes = values.map { value ->
            val language = value.replace(Regex("\\s*\\((?:original|оригинал)\\)\\s*$"), "").trim().removeSuffix(".")
            names[language] ?: YoutubeLanguageMetadata.languageCode(language)
        }
        if (codes.any { it == null }) return null
        return codes.distinct().singleOrNull()
    }
}
