package org.schabi.newpipe.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VotVideoReferenceTest {
    private val id = "235ee983-50f8-4550-9721-febad9b64203"
    private val canonical = "https://framatube.org/videos/watch/$id"

    @Test
    fun cccPageIdentityDiscardsFragmentQueryAndTrailingSlash() {
        val page = "https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf"
        for (suffix in listOf("", "#t=10", "?tracking=discard#t=10", "/")) {
            assertEquals(VotVideoReference("ccc", page, page), VotVideoReference.ccc(page + suffix))
        }
        assertNotEquals(VotVideoReference.ccc(page)?.cacheKey, VotVideoReference.ccc("https://media.ccc.de/v/another-talk")?.cacheKey)
    }

    @Test
    fun cccNeverTreatsMirrorsOrDirectMediaAsTalkPages() {
        for (url in listOf("https://cdn.media.ccc.de/talk.mp4", "https://ffmuc.media.ccc.de/v/talk", "https://media.ccc.de.evil.test/v/talk", "http://media.ccc.de/v/talk", "https://user@media.ccc.de/v/talk", "https://media.ccc.de/v/talk.mp4", "https://media.ccc.de/v/one/two")) {
            assertNull(url, VotVideoReference.ccc(url))
        }
    }

    @Test
    fun watchShortEmbedAndUppercaseUuidIdentifyTheSameVideo() {
        val expected = VotVideoReference("peertube", id, canonical)
        for (url in listOf(canonical, "https://framatube.org/w/$id", "https://framatube.org/videos/embed/$id", "https://FRAMATUBE.ORG:443/w/${id.uppercase()}/?tracking=discard#time")) {
            assertEquals(expected, VotVideoReference.peerTube(url))
        }
    }

    @Test
    fun instanceHostIsPartOfTheCacheIdentity() {
        val a = VotVideoReference.peerTube(canonical)!!
        val b = VotVideoReference.peerTube("https://video.example.org/w/$id")!!
        assertNotEquals(a.cacheKey, b.cacheKey)
        assertEquals(a.cacheKey, VotVideoReference.peerTube("https://framatube.org/w/$id")?.cacheKey)
    }

    @Test
    fun shortBase58IdentifiersKeepTheirCase() {
        val short = "9dkhYJPVwxbjERsRDfxdVV"
        assertEquals(short, VotVideoReference.peerTube("https://framatube.org/w/$short")?.videoId)
    }

    @Test
    fun unsupportedAndCredentialBearingPagesAreRejected() {
        for (url in listOf("http://framatube.org/w/$id", "https://user:secret@framatube.org/w/$id", "https://127.0.0.1/w/$id", "https://localhost/w/$id", "https://video.local/w/$id", "https://framatube.org:8443/w/$id", "https://framatube.org/w/p/$id", "https://framatube.org/w/invalid", "https://framatube.org/w/$id/extra", "https://framatube.org/w/%32$id")) {
            assertNull(url, VotVideoReference.peerTube(url))
        }
    }

    @Test
    fun youtubeWireIdentityIsUnchangedAndCannotAcceptPeerTubeIds() {
        assertEquals(VotVideoReference("youtube", "dQw4w9WgXcQ", "https://youtu.be/dQw4w9WgXcQ"), VotVideoReference.youtube("dQw4w9WgXcQ"))
        assertNull(VotVideoReference.youtube(id))
        assertNotEquals(VotVideoReference.youtube("dQw4w9WgXcQ")?.cacheKey, VotVideoReference.peerTube(canonical)?.cacheKey)
    }
}
