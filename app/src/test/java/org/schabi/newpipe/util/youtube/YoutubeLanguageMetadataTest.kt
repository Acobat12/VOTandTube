package org.schabi.newpipe.util.youtube

import com.grack.nanojson.JsonParser
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.localization.Localization

class YoutubeLanguageMetadataTest {
    private val video = "dV8899zlYp4"
    private fun request(id: String = video, url: String = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false", method: String = "POST") = Request(method, url, mapOf("Cookie" to listOf("fake-private-cookie")), """{"videoId":"$id","context":{"client":{"visitorData":"fake-private-visitor"}}}""".toByteArray(), Localization("ru", "RU"), false)
    private fun response(fields: String, id: String = video) = """{"videoDetails":{"videoId":"$id"},$fields}""".also { JsonParser.`object`().from(it) }
    private fun declared(language: String) = response(""""microformat":{"playerMicroformatRenderer":{"defaultAudioLanguage":"$language"}}""")

    @Test
    fun readsOriginalLanguageMissingFromStreamInfo() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, declared("fr-FR"))
        assertEquals("fr", cache.get(video)?.originalLanguage)
    }

    @Test
    fun originalTrackWinsOverDefaultDub() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, response(""""captions":{"playerCaptionsTracklistRenderer":{"defaultAudioTrackIndex":0,"audioTracks":[{"audioTrackId":"ru.3"},{"audioTrackId":"en.4"}]}}"""))
        assertEquals("en", cache.get(video)?.originalLanguage)
        assertEquals("ru", cache.get(video)?.tracks?.get("ru.3"))
    }

    @Test
    fun readsAsrFromAnotherMetadataResponseWithoutUsingManualTranslations() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, response(""""captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[{"languageCode":"ru"},{"languageCode":"en-US","kind":"asr"},{"languageCode":"en-GB","kind":"asr"}]}}"""))
        assertEquals("en", cache.get(video)?.originalLanguage)
    }

    @Test
    fun ambiguousCaptionsCannotCreateASourceLanguage() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, response(""""captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[{"languageCode":"en","kind":"asr"},{"languageCode":"fr","kind":"asr"}]}}"""))
        assertNull(cache.get(video))
    }

    @Test
    fun unambiguousDefaultTrackCanProvideTheLanguage() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, response(""""captions":{"playerCaptionsTracklistRenderer":{"defaultAudioTrackIndex":0,"audioTracks":[{"audioTrackId":"en.0"}]}}"""))
        assertEquals("en", cache.get(video)?.originalLanguage)
    }

    @Test
    fun multilingualDefaultIsNotAssumedToBeTheOriginal() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, response(""""captions":{"playerCaptionsTracklistRenderer":{"defaultAudioTrackIndex":0,"audioTracks":[{"audioTrackId":"ru.3"},{"audioTrackId":"fr.3"}]}}"""))
        assertNull(cache.get(video)?.originalLanguage)
        assertEquals(2, cache.get(video)?.tracks?.size)
    }

    @Test
    fun adaptiveFormatsCanSupplyOriginalAndSelectedTrackMetadata() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, response(""""streamingData":{"adaptiveFormats":[{"audioTrack":{"id":"eng.4"}},{"audioTrack":{"id":"selected","languageCode":"de"}}]}"""))
        assertEquals("en", cache.get(video)?.originalLanguage)
        assertEquals("de", cache.get(video)?.tracks?.get("selected"))
    }

    @Test
    fun wrongVideoResponseCannotPoisonAnotherVideo() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, declared("en").replace(video, "o21cImxg2Sk"))
        assertNull(cache.get(video))
        assertNull(cache.get("o21cImxg2Sk"))
    }

    @Test
    fun ignoresNonPlayerTrafficAndUntrustedOrigins() {
        val cache = YoutubeLanguageCache()
        listOf("https://www.youtube.com.evil.invalid/youtubei/v1/player", "http://www.youtube.com/youtubei/v1/player", "https://user@www.youtube.com/youtubei/v1/player", "https://www.youtube.com:444/youtubei/v1/player", "https://www.youtube.com/youtubei/v1/next").forEach {
            cache.observe(request(url = it), 200, declared("en"))
            assertNull(cache.get(video))
        }
        cache.observe(request(method = "GET"), 200, declared("en"))
        cache.observe(request(), 429, declared("en"))
        assertNull(cache.get(video))
    }

    @Test
    fun malformedOrOverlyLargeBodiesAreOptionalAndDoNotChangeRequestBytes() {
        val cache = YoutubeLanguageCache()
        val request = request()
        val data = request.dataToSend()
        listOf("not JSON", "{}", "x".repeat(2 * 1024 * 1024 + 1), response(""""captions":"wrong type"""")).forEach { cache.observe(request, 200, it) }
        assertNull(cache.get(video))
        assertArrayEquals(data, request.dataToSend())
    }

    @Test
    fun weakerLaterMetadataCannotReplaceAnUnsupportedOriginal() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, declared("pt-BR"))
        cache.observe(request(), 200, response(""""captions":{"playerCaptionsTracklistRenderer":{"captionTracks":[{"languageCode":"en","kind":"asr"}]}}"""))
        assertEquals("pt", cache.get(video)?.originalLanguage)
    }

    @Test
    fun metadataOnlyResponseDoesNotErasePreviousEvidence() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, declared("en"))
        cache.observe(request(), 200, response(""""playabilityStatus":{"status":"OK"}"""))
        assertEquals("en", cache.get(video)?.originalLanguage)
    }

    @Test
    fun conflictingEqualPriorityEvidenceRemainsUnknown() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, declared("en"))
        cache.observe(request(), 200, declared("fr"))
        assertNull(cache.get(video)?.originalLanguage)
    }

    @Test
    fun entriesExpireAndDoNotLeakAcrossVideos() {
        var now = 0L
        val cache = YoutubeLanguageCache(nowMs = { now }, ttlMs = 1000)
        cache.observe(request(), 200, declared("en"))
        assertNull(cache.get("o21cImxg2Sk"))
        now = 1000
        assertNull(cache.get(video))
    }

    @Test
    fun cacheHasABoundedLeastRecentlyUsedSize() {
        val cache = YoutubeLanguageCache(capacity = 2)
        listOf(video, "o21cImxg2Sk").forEach { cache.observe(request(it), 200, declared("en").replace(video, it)) }
        cache.get(video)
        cache.observe(request("wtbZUJtjN0Q"), 200, declared("fr").replace(video, "wtbZUJtjN0Q"))
        assertEquals("en", cache.get(video)?.originalLanguage)
        assertNull(cache.get("o21cImxg2Sk"))
    }

    @Test
    fun snapshotsContainNoResponseSecretsOrUrls() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, declared("en").dropLast(1) + ""","visitorData":"private-response","url":"https://private.invalid?token=secret"}""")
        val snapshot = cache.get(video)!!
        listOf("private", "secret", "Cookie", "visitorData", "https", video).forEach { assertFalse(snapshot.toString().contains(it)) }
    }

    @Test
    fun trackIdentifiersCannotBeUrlsOrUnboundedValues() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(), 200, response(""""captions":{"playerCaptionsTracklistRenderer":{"audioTracks":[{"audioTrackId":"https://private.invalid/?token=secret","languageCode":"en"},{"audioTrackId":"${"x".repeat(65)}","languageCode":"en"}]}}"""))
        assertNull(cache.get(video))
    }

    @Test
    fun webMetadataCanBeUsedWithoutChangingItsPlaybackRefusal() {
        val cache = YoutubeLanguageCache()
        cache.observe(request(url = "https://youtubei.googleapis.com/youtubei/v1/player"), 200, declared("en").dropLast(1) + ""","playabilityStatus":{"status":"LOGIN_REQUIRED"}}""")
        assertEquals("en", cache.get(video)?.originalLanguage)
    }
}
