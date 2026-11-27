package org.schabi.newpipe.vot

import okhttp3.Request
import okio.Buffer
import okio.Sink
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VotWorkerTransportTest {
    private val url = "https://${VotProxyRouting.WORKER_HOST}/video-translation/audio"

    @Test
    fun unsignedBytesAndSignedHeadersMatchOriginalWorkerEnvelope() {
        val headers = """{"Vtrans-Signature":"synthetic","Authorization":"OAuth fake-test-token"}"""
        val request = VotWorkerTransport.request(url, headers, byteArrayOf(0, 9, 10, 99, 100, -128, -1), "PUT")
        val expected = """{"headers":$headers,"body":[0,9,10,99,100,128,255]}"""
        assertEquals("PUT", request.method)
        assertNull(request.header("Authorization"))
        assertNull(request.header("Vtrans-Signature"))
        assertEquals("application/json", request.body!!.contentType()!!.let { "${it.type}/${it.subtype}" })
        assertEquals(expected, contents(request))
        assertEquals(expected.toByteArray().size.toLong(), request.body!!.contentLength())
        assertEquals(expected, contents(request))
    }

    @Test
    fun emptyBodyAndUnicodeHeaderHaveExactUtf8Length() {
        val headers = """{"X-Test":"Тест"}"""
        val request = VotWorkerTransport.request(url, headers, byteArrayOf(), "POST")
        val expected = """{"headers":$headers,"body":[]}"""
        assertEquals(expected, contents(request))
        assertEquals(expected.toByteArray(Charsets.UTF_8).size.toLong(), request.body!!.contentLength())
    }

    @Test
    fun fullNativeChunkStreamsWithoutMaterializingTheJsonBody() {
        val bytes = ByteArray(5_295_308) { -1 }
        val body = VotWorkerTransport.request(url, "{}", bytes, "PUT").body!!
        var written = 0L
        val counting = object : Sink {
            override fun write(source: Buffer, byteCount: Long) {
                written += byteCount
                source.skip(byteCount)
            }
            override fun flush() { }
            override fun close() { }
            override fun timeout() = Timeout.NONE
        }
        counting.buffer().use { body.writeTo(it) }
        assertEquals("{\"headers\":{},\"body\":[]}".length + bytes.size * 4L - 1, written)
        assertEquals(written, body.contentLength())
    }

    @Test
    fun refusesOtherHostsPathsAndMethodsBeforeCreatingARequest() {
        for (target in listOf("https://oauth.yandex.ru/token", "https://${VotProxyRouting.WORKER_HOST}/other")) {
            assertTrue(runCatching { VotWorkerTransport.request(target, "{}", byteArrayOf(), "POST") }.isFailure)
        }
        assertTrue(runCatching { VotWorkerTransport.request(url, "{}", byteArrayOf(), "DELETE") }.isFailure)
    }

    private fun contents(request: Request): String = Buffer().run {
        request.body!!.writeTo(this)
        readUtf8()
    }
}
