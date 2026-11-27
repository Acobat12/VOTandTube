package org.schabi.newpipe.player.vot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.schabi.newpipe.extractor.ServiceList

class VotVideoReferencesTest {
    @Test
    fun cccUsesThePageRatherThanAPlaybackSource() {
        val page = "https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf"
        assertEquals(page, VotVideoReferences.from(ServiceList.MediaCCC.serviceId, "$page?tracking=discard#t=10")?.videoId)
        assertNull(VotVideoReferences.from(ServiceList.MediaCCC.serviceId, "https://cdn.media.ccc.de/talk.mp4"))
        assertNull(VotVideoReferences.from(ServiceList.SoundCloud.serviceId, page))
        assertNull(VotVideoReferences.from(ServiceList.Bandcamp.serviceId, page))
    }

    @Test
    fun framaTubeUsesPeerTubeRatherThanTheYoutubeIdFactory() {
        val page = "https://framatube.org/w/235ee983-50f8-4550-9721-febad9b64203"
        assertEquals("peertube", VotVideoReferences.from(ServiceList.PeerTube.serviceId, page)?.service)
        assertNull(VotVideoReferences.from(ServiceList.YouTube.serviceId, page))
    }

    @Test
    fun youtubeKeepsItsExistingExtractorAndOtherServicesStayUnsupported() {
        assertEquals("o21cImxg2Sk", VotVideoReferences.from(ServiceList.YouTube.serviceId, "https://www.youtube.com/watch?v=o21cImxg2Sk")?.videoId)
        assertNull(VotVideoReferences.from(ServiceList.SoundCloud.serviceId, "https://soundcloud.com/example"))
    }
}
