package org.schabi.newpipe.vot

import java.net.URI

data class VotVideoReference(val service: String, val videoId: String, val pageUrl: String) {
    val cacheKey: String get() = "$service:$pageUrl"

    companion object {
        private val youtubeId = Regex("[A-Za-z0-9_-]{11}")
        private val peerId = "(?:[0-9a-fA-F]{8}(?:-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}|[1-9A-HJ-NP-Za-km-z]{22})"
        private val peerPath = Regex("/(?:w/|videos/(?:watch/|embed/)?)($peerId)/?")

        fun youtube(id: String): VotVideoReference? = if (youtubeId.matches(id)) VotVideoReference("youtube", id, "https://youtu.be/$id") else null

        fun ccc(url: String): VotVideoReference? = runCatching {
            val uri = URI(url)
            if (!uri.scheme.equals("https", true) || !uri.host.equals("media.ccc.de", true) ||
                uri.rawUserInfo != null || uri.port !in setOf(-1, 443)
            ) return@runCatching null
            val slug = Regex("/v/([A-Za-z0-9][A-Za-z0-9_-]*)/?").matchEntire(uri.rawPath)?.groupValues?.get(1)
                ?: return@runCatching null
            val page = "https://media.ccc.de/v/$slug"
            VotVideoReference("ccc", page, page)
        }.getOrNull()

        fun peerTube(url: String): VotVideoReference? = runCatching {
            val uri = URI(url)
            val host = uri.host?.lowercase() ?: return@runCatching null
            if (!uri.scheme.equals("https", true) || uri.rawUserInfo != null || uri.port !in setOf(-1, 443) ||
                !Regex("[a-z0-9](?:[a-z0-9.-]*[a-z0-9])?").matches(host) || !host.contains('.') ||
                host.endsWith(".local") || Regex("[0-9.]+").matches(host)
            ) return@runCatching null
            val id = peerPath.matchEntire(uri.rawPath)?.groupValues?.get(1) ?: return@runCatching null
            val normalizedId = if (id.contains('-')) id.lowercase() else id
            VotVideoReference("peertube", normalizedId, "https://$host/videos/watch/$normalizedId")
        }.getOrNull()
    }
}
