package org.schabi.newpipe.player.sponsorblock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SponsorBlockSegmentsTest {
    @Test
    fun filtersCategoriesAndNonSkipActions() {
        val body = """[
            {"segment":[1,2],"category":"sponsor","actionType":"skip"},
            {"segment":[3,4],"category":"intro"},
            {"segment":[5,6],"category":"sponsor","actionType":"mute"},
            {"segment":[7,8],"category":"unknown"}
        ]"""
        assertEquals(listOf(SponsorBlockSegment(1000, 2000)), SponsorBlockSegments.parse(body, setOf("sponsor", "unknown")))
        assertEquals(emptyList<SponsorBlockSegment>(), SponsorBlockSegments.parse(body, emptySet()))
    }

    @Test
    fun rejectsInvalidRangesAndMalformedEntries() {
        val body = """[
            {"segment":[-1,2],"category":"sponsor"},
            {"segment":[3,2],"category":"sponsor"},
            {"segment":[3,3],"category":"sponsor"},
            {"segment":[1,1e99],"category":"sponsor"},
            {"segment":["NaN",2],"category":"sponsor"},
            {"segment":[1,2,3],"category":"sponsor"},
            {"segment":[1,null],"category":"sponsor"},
            {"category":"sponsor"},null,1
        ]"""
        assertEquals(emptyList<SponsorBlockSegment>(), SponsorBlockSegments.parse(body, setOf("sponsor")))
    }

    @Test
    fun mergesOverlapsAdjacentDuplicatesAndNestedSegments() {
        val body = """[
            {"segment":[15,20],"category":"intro"},
            {"segment":[1,10],"category":"sponsor"},
            {"segment":[2,3],"category":"sponsor"},
            {"segment":[9,15],"category":"sponsor"},
            {"segment":[1,10],"category":"sponsor"},
            {"segment":[30.125,40.5],"category":"sponsor"}
        ]"""
        assertEquals(
            listOf(SponsorBlockSegment(1000, 20000), SponsorBlockSegment(30125, 40500)),
            SponsorBlockSegments.parse(body, setOf("sponsor", "intro"))
        )
    }

    @Test
    fun seekingIntoSegmentSkipsButEndBoundaryDoesNotLoop() {
        val segments = listOf(SponsorBlockSegment(1000, 5000))
        assertNull(SponsorBlockSegments.skipTarget(segments, 999, 10000))
        assertEquals(5000L, SponsorBlockSegments.skipTarget(segments, 1000, 10000))
        assertEquals(5000L, SponsorBlockSegments.skipTarget(segments, 4999, 10000))
        assertNull(SponsorBlockSegments.skipTarget(segments, 5000, 10000))
    }

    @Test
    fun clampsAtVideoEndAndDoesNotSeekUnknownDuration() {
        val segments = listOf(SponsorBlockSegment(1000, 5000))
        assertEquals(4000L, SponsorBlockSegments.skipTarget(segments, 2000, 4000))
        assertNull(SponsorBlockSegments.skipTarget(segments, 4000, 4000))
        assertNull(SponsorBlockSegments.skipTarget(segments, 2000, -1))
        assertNull(SponsorBlockSegments.skipTarget(segments, -1, 4000))
        assertNull(SponsorBlockSegments.skipTarget(emptyList(), 2000, 4000))
        assertEquals(emptyList<SponsorBlockSegment>(), SponsorBlockSegments.parse("[]", setOf("sponsor")))
    }

    @Test(expected = IllegalStateException::class)
    fun rejectsNonArrayResponse() {
        SponsorBlockSegments.parse("{}", setOf("sponsor"))
    }

    @Test
    fun ignoresSegmentsFromAnotherVideoEditButAcceptsUnknownDuration() {
        val body = """[
            {"segment":[1,2],"category":"sponsor","videoDuration":100},
            {"segment":[3,4],"category":"sponsor","videoDuration":200},
            {"segment":[5,6],"category":"sponsor","videoDuration":0},
            {"segment":[7,8],"category":"sponsor"}
        ]"""
        assertEquals(
            listOf(SponsorBlockSegment(1000, 2000), SponsorBlockSegment(5000, 6000), SponsorBlockSegment(7000, 8000)),
            SponsorBlockSegments.parse(body, setOf("sponsor"), 102)
        )
        assertEquals(4, SponsorBlockSegments.parse(body, setOf("sponsor")).size)
    }
}
