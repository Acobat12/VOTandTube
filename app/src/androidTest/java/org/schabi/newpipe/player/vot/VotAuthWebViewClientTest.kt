package org.schabi.newpipe.player.vot

import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.schabi.newpipe.vot.VotOAuthSession

@RunWith(AndroidJUnit4::class)
class VotAuthWebViewClientTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun callbackIsObservedAtPageStartFinishAndHistoryUpdates() = runBlocking<Unit> {
        withContext(Dispatchers.Main) {
            val session = VotOAuthSession("test-client", VotOAuthSession.androidRedirectUri("ea157b0f1926441f98577deaffac0a35"), state = "fake-state")
            val codes = mutableListOf<String>()
            val client = VotAuthWebViewClient(session::isCallback, { url, mainFrame ->
                if (mainFrame) codes += session.callbackCode(url)
                true
            })
            val web = WebView(context)
            try {
                val callback = session.redirectUri.substringBefore('?') + "?state=fake-state&code=fake-code&platform=android"
                client.onPageStarted(web, callback, null)
                client.onPageFinished(web, callback)
                client.doUpdateVisitedHistory(web, callback, false)
                client.onPageFinished(web, "https://passport.yandex.ru/auth")
                client.doUpdateVisitedHistory(web, "https://passport.yandex.ru/auth", false)
                assertEquals(listOf("fake-code", "fake-code", "fake-code"), codes)
            } finally {
                web.destroy()
            }
        }
    }

    @Test
    fun navigationPreservesMainFrameFlagWithoutReadingThePage() = runBlocking<Unit> {
        withContext(Dispatchers.Main) {
            val flags = mutableListOf<Boolean>()
            val client = VotAuthWebViewClient({ false }, { _, mainFrame ->
                flags += mainFrame
                true
            })
            val web = WebView(context)
            fun request(mainFrame: Boolean): WebResourceRequest = object : WebResourceRequest {
                override fun getUrl(): Uri = Uri.parse("https://passport.yandex.ru/auth")
                override fun isForMainFrame(): Boolean = mainFrame
                override fun isRedirect(): Boolean = false
                override fun hasGesture(): Boolean = false
                override fun getMethod(): String = "GET"
                override fun getRequestHeaders(): Map<String, String> = emptyMap()
            }
            try {
                client.shouldOverrideUrlLoading(web, request(true))
                client.shouldOverrideUrlLoading(web, request(false))
                assertEquals(listOf(true, false), flags)
            } finally {
                web.destroy()
            }
        }
    }
}
