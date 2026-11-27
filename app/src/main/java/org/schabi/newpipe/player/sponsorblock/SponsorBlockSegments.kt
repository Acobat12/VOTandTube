package org.schabi.newpipe.player.sponsorblock

import kotlin.math.abs
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

data class SponsorBlockSegment(val startMs: Long, val endMs: Long)

object SponsorBlockSegments {
    val categories = setOf("sponsor", "selfpromo", "interaction", "intro", "outro", "preview", "music_offtopic", "filler")

    fun parse(body: String, selected: Set<String>, durationSeconds: Long = -1): List<SponsorBlockSegment> {
        val entries = Json.parseToJsonElement(body) as? JsonArray ?: error("Expected a segment array")
        val segments = entries.mapNotNull { entry ->
            val item = entry as? JsonObject ?: return@mapNotNull null
            val category = (item["category"] as? JsonPrimitive)?.contentOrNull
            if (category !in selected || category !in categories) return@mapNotNull null
            val action = (item["actionType"] as? JsonPrimitive)?.contentOrNull
            if (action != null && action != "skip") return@mapNotNull null
            val recordedDuration = (item["videoDuration"] as? JsonPrimitive)?.doubleOrNull
            if (durationSeconds > 0 && recordedDuration != null && recordedDuration > 0 &&
                (!recordedDuration.isFinite() || abs(recordedDuration - durationSeconds) > 3)
            ) {
                return@mapNotNull null
            }
            val range = item["segment"] as? JsonArray ?: return@mapNotNull null
            if (range.size != 2) return@mapNotNull null
            val start = (range[0] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            val end = (range[1] as? JsonPrimitive)?.doubleOrNull ?: return@mapNotNull null
            if (!start.isFinite() || !end.isFinite() || start < 0 || end <= start || end > MAX_SECONDS) {
                return@mapNotNull null
            }
            SponsorBlockSegment((start * 1000).toLong(), (end * 1000).toLong()).takeIf { it.endMs > it.startMs }
        }.sortedBy { it.startMs }
        val merged = mutableListOf<SponsorBlockSegment>()
        for (segment in segments) {
            val previous = merged.lastOrNull()
            if (previous != null && segment.startMs <= previous.endMs) {
                merged[merged.lastIndex] = previous.copy(endMs = maxOf(previous.endMs, segment.endMs))
            } else {
                merged += segment
            }
        }
        return merged
    }

    fun skipTarget(segments: List<SponsorBlockSegment>, positionMs: Long, durationMs: Long): Long? {
        if (positionMs < 0 || durationMs <= 0) return null
        return segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs }
            ?.endMs?.coerceAtMost(durationMs)?.takeIf { it > positionMs }
    }

    private const val MAX_SECONDS = 7 * 24 * 60 * 60
}
