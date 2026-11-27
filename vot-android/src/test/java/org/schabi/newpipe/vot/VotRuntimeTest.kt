package org.schabi.newpipe.vot

import com.dokar.quickjs.QuickJs
import com.dokar.quickjs.binding.define
import java.util.Base64
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VotRuntimeTest {
    @Test
    fun bundledClientRunsInQuickJsWithNativeBinaryBindings() = runBundledClient(false)

    @Test
    fun proxyClientRetainsBinaryBindingsAndDoesNotExpandAnEnvelopeInQuickJs() = runBundledClient(true)

    @Test
    fun peerTubeRunsInsideQuickJsWithoutBrowserUrlApi() = runBundledClient(false, true)

    @Test
    fun peerTubeProxyUsesTheExistingBinaryAdapter() = runBundledClient(true, true)

    @Test
    fun cccPageRunsInsideQuickJsWithoutBrowserUrlApi() = runBundledClient(false, ccc = true)

    private fun runBundledClient(useProxy: Boolean, peerTube: Boolean = false, ccc: Boolean = false) = runBlocking {
        val runtime = QuickJs.create(Dispatchers.Default)
        var requests = 0
        var result: String? = null
        try {
            runtime.memoryLimit = 128L * 1024 * 1024
            runtime.define("VotNative") {
                function("complete") { args -> result = args[0] as String }
                function("encodeUtf8") { args -> (args[0] as String).toByteArray(Charsets.UTF_8) }
                function("decodeUtf8") { args -> (args[0] as ByteArray).toString(Charsets.UTF_8) }
                function("decodeBase64") { args -> Base64.getDecoder().decode(args[0] as String) }
                function("hmac") { args ->
                    val algorithm = "HmacSHA256"
                    Mac.getInstance(algorithm).run {
                        init(SecretKeySpec(args[1] as ByteArray, algorithm))
                        doFinal(args[2] as ByteArray)
                    }
                }
                function("log") { }
                function("progress") { }
                asyncFunction("sleep") { }
                asyncFunction("request") { args ->
                    requests += 1
                    assertTrue((args[2] as ByteArray).isNotEmpty())
                    assertTrue((args[2] as ByteArray)[0] != '{'.code.toByte())
                    val host = if (useProxy) VotProxyRouting.WORKER_HOST else VotProxyRouting.DIRECT_HOST
                    assertTrue((args[0] as String).startsWith("https://$host/"))
                    val body = if ((args[0] as String).endsWith("/session/create")) {
                        "Cgh0ZXN0LWtleRCQHA=="
                    } else {
                        "CiNodHRwczovL2V4YW1wbGUuY29tL3RyYW5zbGF0aW9uLm1wMyABOhJuYXRpdmUtdHJhbnNsYXRpb24="
                    }
                    """{"status":200,"headers":{},"body":"$body"}"""
                }
            }
            val script = checkNotNull(javaClass.classLoader?.getResourceAsStream("vot/engine.js"))
                .bufferedReader().use { it.readText() }
            runtime.evaluate<Any?>(script)
            assertEquals(
                "AB",
                runtime.evaluate<String>(
                    "new TextDecoder().decode(new Uint8Array([88, 65, 66, 88]).subarray(1, 3))"
                )
            )
            val identity = if (ccc) {
                """"service":"ccc","pageUrl":"https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf#t=10","videoId":"https://media.ccc.de/v/all-systems-go-2026-440-binfmtbpf""""
            } else if (peerTube) {
                """"service":"peertube","pageUrl":"https://framatube.org/w/235ee983-50f8-4550-9721-febad9b64203","videoId":"235ee983-50f8-4550-9721-febad9b64203""""
            } else {
                """"videoId":"dQw4w9WgXcQ""""
            }
            runtime.evaluate<Any?>(
                """VotNative.complete(await VotAndroid.translate('{$identity,"duration":213,"title":"Native test","requestLang":"en","responseLang":"ru","apiBaseUrl":"${VotApiEndpoint.from(useProxy).baseUrl}"}'))""",
                asModule = true
            )
            assertEquals("""{"success":true,"url":"https://example.com/translation.mp3"}""", result)
            assertEquals(2, requests)
        } finally {
            runtime.close()
        }
    }

    @Test
    fun closingCancelledRuntimeCancelsNativeAsyncWork() = runBlocking {
        val runtime = QuickJs.create(Dispatchers.Default)
        val interrupted = CompletableDeferred<Unit>()
        var timedOut = false
        try {
            runtime.define("VotNative") {
                asyncFunction("sleep") {
                    try {
                        delay(10000)
                    } finally {
                        interrupted.complete(Unit)
                    }
                }
            }
            try {
                withTimeout(200) {
                    runtime.evaluate<Any?>("await VotNative.sleep()", asModule = true)
                }
            } catch (expected: TimeoutCancellationException) {
                timedOut = true
            }
        } finally {
            runtime.close()
        }
        assertTrue(timedOut)
        withTimeout(1000) { interrupted.await() }
    }
}
