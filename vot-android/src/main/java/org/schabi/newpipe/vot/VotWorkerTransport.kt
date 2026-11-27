package org.schabi.newpipe.vot

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody
import okio.BufferedSink

internal object VotWorkerTransport {
    fun request(url: String, headersJson: String, body: ByteArray, method: String): Request {
        require(VotProxyRouting.permitsRequest(url, true)) { "Unsupported VOT Worker target" }
        require(method == "POST" || method == "PUT") { "Unsupported VOT Worker method" }
        return Request.Builder().url(url).method(method, Envelope(headersJson, body)).build()
    }

    // Avoid number[] and JSON-string copies of a 5 MiB audio chunk in the 128 MiB JS heap.
    private class Envelope(headersJson: String, private val bytes: ByteArray) : RequestBody() {
        private val prefix = "{\"headers\":$headersJson,\"body\":[".toByteArray(Charsets.UTF_8)
        private val length = prefix.size.toLong() + 2 + (bytes.size - 1).coerceAtLeast(0) + bytes.sumOf {
            when (it.toInt() and 0xff) {
                in 0..9 -> 1L
                in 10..99 -> 2L
                else -> 3L
            }
        }

        override fun contentType() = "application/json; charset=utf-8".toMediaType()
        override fun contentLength() = length

        override fun writeTo(sink: BufferedSink) {
            sink.write(prefix)
            bytes.forEachIndexed { index, value ->
                if (index > 0) sink.writeByte(','.code)
                sink.writeDecimalLong((value.toInt() and 0xff).toLong())
            }
            sink.writeUtf8("]}")
        }
    }
}
