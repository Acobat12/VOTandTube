package org.schabi.newpipe.util.youtube

import com.grack.nanojson.JsonObject
import com.grack.nanojson.JsonParser
import java.net.URI
import java.nio.charset.StandardCharsets.UTF_8
import java.util.Locale
import org.schabi.newpipe.extractor.downloader.Request

/** Observes existing player responses only; never issues or changes a request. */
object YoutubeLanguageMetadata {
    data class Snapshot(val originalLanguage: String?, val tracks: Map<String, String> = emptyMap(), internal val rank: Int = 0)

    private val cache = YoutubeLanguageCache()
    private val iso3 = Locale.getISOLanguages().mapNotNull { code -> runCatching { Locale.forLanguageTag(code).isO3Language to code }.getOrNull() }.toMap() + mapOf("fre" to "fr", "ger" to "de", "chi" to "zh")

    @JvmStatic
    fun observe(request: Request, status: Int, body: String) = cache.observe(request, status, body)

    fun forVideo(videoId: String): Snapshot? = cache.get(videoId)

    internal fun languageCode(value: String?): String? {
        val tag = value?.trim()?.replace(Regex("\\.\\d+$"), "")?.replace('_', '-') ?: return null
        if (!tag.matches(Regex("[a-zA-Z]{2,3}(?:-[a-zA-Z0-9]{2,8})*"))) return null
        val code = Locale.forLanguageTag(tag).language.takeUnless { it in setOf("", "und", "mul", "zxx") } ?: return null
        return iso3[code] ?: code
    }
}

internal class YoutubeLanguageCache(
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000 },
    private val capacity: Int = 128,
    private val ttlMs: Long = 6 * 60 * 60 * 1000L
) {
    private data class Entry(val snapshot: YoutubeLanguageMetadata.Snapshot, val timeMs: Long)
    private val entries = LinkedHashMap<String, Entry>(16, 0.75f, true)

    @Synchronized
    fun get(videoId: String): YoutubeLanguageMetadata.Snapshot? {
        val entry = entries[videoId] ?: return null
        if (nowMs() - entry.timeMs >= ttlMs) {
            entries.remove(videoId)
            return null
        }
        return entry.snapshot
    }

    @Synchronized
    fun observe(request: Request, status: Int, body: String) {
        // Optional metadata must never prevent the extractor from receiving its response.
        try {
            if (status != 200 || request.httpMethod() != "POST" || body.length > 2 * 1024 * 1024) return
            val uri = URI(request.url())
            if (uri.scheme != "https" || uri.host !in setOf("www.youtube.com", "youtubei.googleapis.com") || uri.rawUserInfo != null || uri.port !in setOf(-1, 443) || uri.path != "/youtubei/v1/player") return
            val input = request.dataToSend()?.takeIf { it.size <= 65536 } ?: return
            val id = JsonParser.`object`().from(String(input, UTF_8)).getString("videoId") ?: return
            if (!id.matches(Regex("[A-Za-z0-9_-]{11}"))) return
            val json = JsonParser.`object`().from(body)
            if (json.getObject("videoDetails").getString("videoId") != id) return
            val snapshot = parse(json)
            if (snapshot.originalLanguage == null && snapshot.tracks.isEmpty()) return
            val previous = get(id)
            entries[id] = Entry(if (previous == null) snapshot else merge(previous, snapshot), nowMs())
            while (entries.size > capacity) entries.remove(entries.keys.first())
        } catch (_: Exception) {
            // Do not log raw request/response bodies, headers, visitor data or signed URLs.
        }
    }

    private fun parse(json: JsonObject): YoutubeLanguageMetadata.Snapshot {
        val captions = json.getObject("captions").getObject("playerCaptionsTracklistRenderer")
        val audioTracks = captions.getArray("audioTracks").filterIsInstance<JsonObject>()
        val formats = json.getObject("streamingData").getArray("adaptiveFormats").take(512).filterIsInstance<JsonObject>()
        val pairs = (audioTracks + formats.map { it.getObject("audioTrack") }).mapNotNull { track ->
            val id = (track.getString("audioTrackId") ?: track.getString("id"))?.takeIf { it.matches(Regex("[A-Za-z0-9_.-]{1,64}")) } ?: return@mapNotNull null
            val language = YoutubeLanguageMetadata.languageCode(id) ?: YoutubeLanguageMetadata.languageCode(track.getString("languageCode")) ?: return@mapNotNull null
            id to language
        }
        val tracks = pairs.groupBy({ it.first }, { it.second }).mapNotNull { (id, codes) -> codes.distinct().singleOrNull()?.let { id to it } }.take(64).toMap()
        val declared = YoutubeLanguageMetadata.languageCode(json.getObject("microformat").getObject("playerMicroformatRenderer").getString("defaultAudioLanguage"))
        val original = tracks.filterKeys { it.endsWith(".4") }.values.distinct().singleOrNull()
        val asr = captions.getArray("captionTracks").filterIsInstance<JsonObject>().filter { it.getString("kind") == "asr" }
            .mapNotNull { YoutubeLanguageMetadata.languageCode(it.getString("languageCode")) }.distinct().singleOrNull()
        val defaultIndex = captions.getInt("defaultAudioTrackIndex", -1)
        val default = audioTracks.getOrNull(defaultIndex)?.getString("audioTrackId")?.let(tracks::get)
            ?.takeIf { tracks.values.distinct().size == 1 }
        val evidence = listOf(declared to 4, original to 3, asr to 2, default to 1).firstOrNull { it.first != null }
        return YoutubeLanguageMetadata.Snapshot(evidence?.first, tracks, evidence?.second ?: 0)
    }

    private fun merge(old: YoutubeLanguageMetadata.Snapshot, next: YoutubeLanguageMetadata.Snapshot): YoutubeLanguageMetadata.Snapshot {
        val source = when {
            next.rank > old.rank -> next
            next.rank < old.rank -> old
            next.originalLanguage == old.originalLanguage -> next
            else -> YoutubeLanguageMetadata.Snapshot(null, rank = old.rank)
        }
        val tracks = (old.tracks.toList() + next.tracks.toList()).groupBy({ it.first }, { it.second })
            .mapNotNull { (id, codes) -> codes.distinct().singleOrNull()?.let { id to it } }.take(64).toMap()
        return source.copy(tracks = tracks)
    }
}
