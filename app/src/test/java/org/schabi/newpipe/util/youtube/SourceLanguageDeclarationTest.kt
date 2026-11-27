package org.schabi.newpipe.util.youtube

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SourceLanguageDeclarationTest {
    @Test
    fun problematicVideoHasAnExplicitEnglishDeclaration() {
        assertEquals("en", SourceLanguageDeclaration.resolve("Movie Name: The Dead Harvest  \nLanguage: English  \nGenre: Horror | Thriller | Supernatural"))
    }

    @Test
    fun htmlLineBreaksAndFormattingAreHandledWithoutExecutingAnything() {
        assertEquals("en", SourceLanguageDeclaration.resolve("<p>Movie Name: Example</p><p><b>Language:</b> English</p><p>Genre: Horror</p>", html = true))
        assertEquals("fr", SourceLanguageDeclaration.resolve("Name<br>Audio language: French<br>Genre", html = true))
    }

    @Test
    fun explicitRussianAndOtherLabelsAreSupported() {
        assertEquals("de", SourceLanguageDeclaration.resolve("Язык оригинала: немецкий"))
        assertEquals("es", SourceLanguageDeclaration.resolve("Idioma: Español"))
        assertEquals("ja", SourceLanguageDeclaration.resolve("Language: 日本語"))
    }

    @Test
    fun isoCodesAndOriginalSuffixAreNormalized() {
        assertEquals("en", SourceLanguageDeclaration.resolve("Language: eng"))
        assertEquals("en", SourceLanguageDeclaration.resolve("Language: en-US"))
        assertEquals("en", SourceLanguageDeclaration.resolve("Language: English (Original)"))
    }

    @Test
    fun markdownWhitespaceAndBulletsAreAccepted() {
        assertEquals("en", SourceLanguageDeclaration.resolve("  - **Language:** English\r\nGenre: Action"))
    }

    @Test
    fun proseAndTitleLanguageDoNotBecomeSpeechEvidence() {
        assertNull(SourceLanguageDeclaration.resolve("Hollywood Full English Movie | Watch English movies here"))
        assertNull(SourceLanguageDeclaration.resolve("A movie about language: English is mentioned in the plot."))
        assertNull(SourceLanguageDeclaration.resolve("English description of a Spanish documentary"))
    }

    @Test
    fun subtitleLanguagesAreNotSourceLanguages() {
        assertNull(SourceLanguageDeclaration.resolve("Subtitles: English\nSubtitle language: English"))
        assertNull(SourceLanguageDeclaration.resolve("Language: English subtitles"))
        assertNull(SourceLanguageDeclaration.resolve("Language: English (subtitles)"))
    }

    @Test
    fun multipleLanguagesAndConflictingDeclarationsRemainUnknown() {
        assertNull(SourceLanguageDeclaration.resolve("Language: English / Spanish"))
        assertNull(SourceLanguageDeclaration.resolve("Language: English\nOriginal language: Spanish"))
        assertNull(SourceLanguageDeclaration.resolve("Language: Unknown\nLanguage: English"))
    }

    @Test
    fun duplicateDeclarationsAgreeAndUnsupportedLanguageIsNotChanged() {
        assertEquals("en", SourceLanguageDeclaration.resolve("Language: English\nAudio language: en"))
        assertEquals("pt", SourceLanguageDeclaration.resolve("Language: Portuguese"))
    }

    @Test
    fun absentOrOverlyLongMetadataDoesNotInventALanguage() {
        assertNull(SourceLanguageDeclaration.resolve(""))
        assertNull(SourceLanguageDeclaration.resolve("x".repeat(32768) + "\nLanguage: English"))
    }
}
