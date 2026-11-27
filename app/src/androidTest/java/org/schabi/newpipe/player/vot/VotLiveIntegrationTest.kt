package org.schabi.newpipe.player.vot

import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.PlaybackException
import com.google.android.exoplayer2.PlaybackParameters
import com.google.android.exoplayer2.Player
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.vot.VotAccountStore
import org.schabi.newpipe.vot.VotAudioSource
import org.schabi.newpipe.vot.VotEngine
import org.schabi.newpipe.vot.VotOAuthSession
import org.schabi.newpipe.vot.VotVideo

@RunWith(AndroidJUnit4::class)
class VotLiveIntegrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun video(): VotVideo {
        val arguments = InstrumentationRegistry.getArguments()
        assumeTrue("Live network checks are opt-in", arguments.getString("votLive") == "true")
        val id = arguments.getString("videoId") ?: "jNQXAC9IVRw"
        val info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=$id")
        val sources = info.audioStreams.filter { it.isUrl && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP }
            .sortedBy { it.averageBitrate }.map { VotAudioSource(it.content, it.itagItem?.id ?: 0) }
        return VotVideo(id, info.duration, info.name, "en", "ru", sources)
    }

    @Test
    fun browserShareIsResolvedByAndroidWithoutAnOAuthCode() {
        val intent = Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(context.packageName)
        val receivers = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertTrue(receivers.any { it.activityInfo.name == VotOAuthShareActivity::class.java.name && it.activityInfo.exported })
        intent.type = "image/png"
        assertFalse(
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                .any { it.activityInfo.name == VotOAuthShareActivity::class.java.name }
        )
        report("Android resolves the Yandex sign-in share target; no account credentials used")
    }

    @Test
    fun encryptedLoginSessionSurvivesStoreRecreation() {
        val directory = File(context.cacheDir, "vot-login-test-${System.nanoTime()}").apply { mkdirs() }
        val isolatedContext = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir(): File = directory
        }
        try {
            val session = VotOAuthSession("test-client", "https://oauth.yandex.ru/verification_code")
            val store = VotAccountStore(isolatedContext)
            store.savePendingSession(session)
            val bytes = File(directory, "vot-yandex-pkce").readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(bytes.contains(session.verifier))
            val recreated = VotAccountStore(isolatedContext)
            val restored = recreated.pendingSession(session.clientId, session.redirectUri)
            assertEquals(session.challenge, restored?.challenge)
            assertEquals(session.state, restored?.state)
            assertTrue(recreated.pendingLogin(session.clientId, session.redirectUri)?.externalBrowser == true)
            store.savePendingSession(session, externalBrowser = false)
            val directLogin = VotAccountStore(isolatedContext).pendingLogin(session.clientId, session.redirectUri)
            assertFalse(directLogin?.externalBrowser ?: true)
            val callback = "${session.redirectUri}?code=fake-test-code&state=${session.state}"
            assertEquals("fake-test-code", directLogin?.session?.callbackCode(callback))
            assertEquals(session.exchangeBody("fake-test-code"), directLogin?.session?.exchangeBody("fake-test-code"))
            assertEquals(null, recreated.pendingLogin("different-client", session.redirectUri))
            store.savePendingSession(session, externalBrowser = false)
            store.save("fake-test-token", 3600)
            assertEquals("fake-test-token", recreated.token())
            store.clear()
            assertEquals(null, recreated.token())
            assertEquals(null, recreated.pendingSession(session.clientId, session.redirectUri))
            report("Isolated encrypted OAuth/PKCE store restored both login modes and rejected another client; no real credentials used")
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun yandexLoginFormLoadsWithoutReadingCredentials() = runBlocking<Unit> {
        assumeTrue("Login-page check is opt-in", InstrumentationRegistry.getArguments().getString("votAuth") == "true")
        withContext(Dispatchers.Main) {
            context.startActivity(Intent(context, VotAuthActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        withTimeout(60000) {
            while (true) {
                val loaded = withContext(Dispatchers.Main) {
                    val activity = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                        .filterIsInstance<VotAuthActivity>().firstOrNull() ?: return@withContext false
                    val status = activity.window.decorView.findViewWithTag<TextView>("vot_auth_status")
                    val web = findWebView(activity.window.decorView) ?: return@withContext false
                    if (!VotOAuthSession.isLoginUrl(web.url.orEmpty()) || web.progress < 100) return@withContext false
                    val formPresent = CompletableDeferred<Boolean>()
                    // Inspect form presence only, never input values, cookies, or OAuth codes.
                    web.evaluateJavascript("document.querySelector('input:not([type=hidden])') !== null") {
                        formPresent.complete(it == "true")
                    }
                    if (!formPresent.await()) {
                        report("Login form not yet present; native status: ${status.text}")
                        return@withContext false
                    }
                    assertFalse(status.text.toString().contains("Blocked", ignoreCase = true))
                    assertFalse(status.text.toString().contains("Заблокирован", ignoreCase = true))
                    report("Yandex login form loaded in embedded WebView on ${Uri.parse(web.url).host}; no credentials inspected")
                    true
                }
                if (loaded) break
                delay(1000)
            }
        }
    }

    private fun findWebView(view: View): WebView? {
        if (view is WebView) return view
        if (view is ViewGroup) {
            for (index in 0 until view.childCount) findWebView(view.getChildAt(index))?.let { return it }
        }
        return null
    }

    @Test
    fun newPipeSourceAudioIsDownloadedWithRealByteProgress() = runBlocking<Unit> {
        withTimeout(120000) {
            val input = video()
            var observedBytes = 0L
            val source = NewPipeVotDownloader(context).download(input.audioSources) {
                if (it.state == "downloading") observedBytes = maxOf(observedBytes, it.completed)
                Log.i("VotDeviceTest", "Source stage=${it.state}, bytes=${it.completed}, total=${it.total}")
            }
            try {
                assertTrue("No audio bytes received", source.file.length() > 0)
                assertTrue("Byte progress was not emitted", observedBytes > 0)
                report("Downloaded source audio: ${source.file.length()} bytes; progress: $observedBytes bytes")
            } finally {
                source.file.delete()
            }
        }
    }

    @Test
    fun embeddedAndroidEngineReceivesALiveStandardTranslation() = runBlocking<Unit> {
        withTimeout(240000) {
            val input = video()
            val url = VotEngine(context, NewPipeVotDownloader(context)).translate(input) {
                Log.i("VotDeviceTest", "Translation stage=${it.state}, seconds=${it.remainingSeconds}, completed=${it.completed}")
            }
            assertTrue("No HTTPS translation URL", url.startsWith("https://"))
            Log.i("VotDeviceTest", "Live translation URL received")
            report("Live standard translation URL received")
            val started = CompletableDeferred<Unit>()
            val audio = withContext(Dispatchers.Main) {
                ExoPlayer.Builder(context).build().apply {
                    volume = 0f
                    addListener(object : Player.Listener {
                        override fun onIsPlayingChanged(isPlaying: Boolean) {
                            if (isPlaying) started.complete(Unit)
                        }
                        override fun onPlayerError(error: PlaybackException) {
                            started.completeExceptionally(error)
                        }
                    })
                    setMediaItem(MediaItem.fromUri(url))
                    prepare()
                    playWhenReady = true
                }
            }
            try {
                withTimeout(90000) { started.await() }
                withContext(Dispatchers.Main) {
                    assertTrue(audio.isPlaying)
                    audio.pause()
                    assertFalse(audio.playWhenReady)
                    audio.seekTo(1000)
                    audio.playbackParameters = PlaybackParameters(1.5f)
                    assertEquals(1.5f, audio.playbackParameters.speed, 0.001f)
                }
                report("Translated audio loaded and played in Android ExoPlayer (muted); pause, seek and speed accepted")
            } finally {
                withContext(Dispatchers.Main) { audio.release() }
            }
        }
    }

    private fun report(message: String) {
        InstrumentationRegistry.getInstrumentation().sendStatus(0, Bundle().apply { putString("stream", "$message\n") })
    }
}
