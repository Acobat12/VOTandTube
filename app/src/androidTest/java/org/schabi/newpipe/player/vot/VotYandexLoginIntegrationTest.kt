package org.schabi.newpipe.player.vot

import android.app.Activity
import android.app.Instrumentation
import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.SystemClock
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yandex.authsdk.YandexAuthOptions
import com.yandex.authsdk.YandexAuthResult
import com.yandex.authsdk.YandexAuthToken
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.vot.VotAccountStore
import org.schabi.newpipe.vot.VotOAuthSession

@RunWith(AndroidJUnit4::class)
class VotYandexLoginIntegrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun externalAccountHandoffTargetsTheBrowserFlowWithoutForwardingProviderUrls() {
        val request = VotYandexLoginActivity.browserSignInIntent(context)
        assertEquals(VotYandexLoginActivity::class.java.name, request.component?.className)
        assertEquals(context.packageName, request.component?.packageName)
        assertTrue(request.getBooleanExtra(VotYandexLoginActivity.OPEN_BROWSER_EXTRA, false))
        assertEquals(null, request.data)
        assertEquals(setOf(VotYandexLoginActivity.OPEN_BROWSER_EXTRA), request.extras?.keySet())
    }

    @Test
    fun browserRequestUsesTheAndroidBrowserAndCallbackTargetsPrivateRedemption() {
        val id = BuildConfig.VOT_YANDEX_CLIENT_ID.ifEmpty { "0000000000000000000000000000000a" }
        val session = VotOAuthSession(id, VotOAuthSession.androidBrowserRedirectUri(id), state = "fake-test-state")
        val browser = VotAuthActivity.browserIntent(context, session.authorizationUrl)
        assertEquals(Intent.ACTION_VIEW, browser.action)
        assertEquals(null, browser.component)
        assertEquals(null, browser.`package`)
        assertEquals("code", browser.data?.getQueryParameter("response_type"))
        assertEquals("S256", browser.data?.getQueryParameter("code_challenge_method"))
        assertTrue(context.packageManager.queryIntentActivities(browser, PackageManager.MATCH_DEFAULT_ONLY).any { it.activityInfo.packageName != context.packageName })
        assertEquals("android-app://${context.packageName}", browser.getParcelableExtra<Uri>(Intent.EXTRA_REFERRER)?.toString())
        val callback = "${session.redirectUri}&code=fake-code&state=fake-test-state"
        val target = VotOAuthCallbackActivity.callbackIntent(context, callback, id)!!
        assertEquals(VotAuthActivity::class.java.name, target.component?.className)
        assertEquals(callback, target.getStringExtra(VotAuthActivity.CALLBACK_EXTRA))
        assertTrue(target.getBooleanExtra(VotAuthActivity.ANDROID_CLIENT_EXTRA, false))
        assertTrue(target.getBooleanExtra(VotAuthActivity.SCHEME_REDIRECT_EXTRA, false))
        assertFalse(target.getBooleanExtra(VotAuthActivity.START_BROWSER_EXTRA, false))
        assertEquals(null, target.data)
        assertEquals(null, VotOAuthCallbackActivity.callbackIntent(context, "https://attacker.invalid/auth/finish?code=fake", id))
        val sdk = VotOAuthCallbackActivity.callbackIntent(context, "${session.redirectUri}#access_token=fake-token&state=fake-state", id)!!
        assertEquals("com.yandex.authsdk.internal.ChromeTabDataActivity", sdk.component?.className)
        assertEquals(null, sdk.extras)
    }

    @Test
    fun exportedCallbackActuallyForwardsWithoutOpeningTheOwnersAccountStore() {
        assumeTrue(BuildConfig.VOT_YANDEX_CLIENT_ID.isNotEmpty())
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val monitor = instrumentation.addMonitor(
            VotAuthActivity::class.java.name,
            Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null),
            true
        )
        try {
            val callbacks = listOf(
                VotOAuthSession.androidRedirectUri(BuildConfig.VOT_YANDEX_CLIENT_ID),
                VotOAuthSession.androidBrowserRedirectUri(BuildConfig.VOT_YANDEX_CLIENT_ID)
            )
            callbacks.forEachIndexed { index, redirectUri ->
                val callback = redirectUri + "&code=fake-code&state=fake-state&cid=fake-id"
                context.startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(callback)).setPackage(context.packageName)
                        .addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                val deadline = SystemClock.elapsedRealtime() + 5000
                while (monitor.hits < index + 1 && SystemClock.elapsedRealtime() < deadline) {
                    SystemClock.sleep(50)
                    instrumentation.waitForIdleSync()
                }
                assertEquals(index + 1, monitor.hits)
            }
        } finally {
            instrumentation.removeMonitor(monitor)
        }
    }

    @Test
    fun encryptedBrowserSessionRestoresTheOriginalPkceAfterProcessRecreation() {
        val directory = File(context.cacheDir, "vot-browser-session-test-${System.nanoTime()}").apply { mkdirs() }
        val isolatedContext = object : ContextWrapper(context) {
            override fun getNoBackupFilesDir(): File = directory
        }
        val id = BuildConfig.VOT_YANDEX_CLIENT_ID.ifEmpty { "0000000000000000000000000000000a" }
        val session = VotOAuthSession(id, VotOAuthSession.androidBrowserRedirectUri(id))
        try {
            VotAccountStore(isolatedContext).savePendingSession(session, externalBrowser = true)
            assertEquals(null, VotAccountStore(isolatedContext).pendingLogin(id, VotOAuthSession.androidRedirectUri(id)))
            val restored = VotAccountStore(isolatedContext).pendingLogin(id, session.redirectUri)!!
            assertTrue(restored.externalBrowser)
            val callback = "${session.redirectUri}&code=fake-code&state=${session.state}"
            assertEquals(session.exchangeBody("fake-code"), restored.session.exchangeBody(restored.session.callbackCode(callback)))
            assertEquals(session.authorizationUrl, restored.session.authorizationUrl)
            VotAccountStore(isolatedContext).clearPendingSession()
            assertEquals(null, VotAccountStore(isolatedContext).pendingLogin(id, session.redirectUri))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun signInEntryDoesNotLaunchABrowserAndSurvivesRecreation() {
        val configured = BuildConfig.VOT_YANDEX_CLIENT_ID.isNotEmpty()
        val hint = if (configured) R.string.vot_sdk_hint else R.string.vot_sdk_not_configured
        ActivityScenario.launch<VotYandexLoginActivity>(Intent(context, VotYandexLoginActivity::class.java)).use { scenario ->
            repeat(2) { attempt ->
                scenario.onActivity { activity ->
                    val root = activity.window.decorView
                    assertEquals(context.getString(hint), root.findViewWithTag<TextView>("vot_yandex_login_status").text.toString())
                    assertEquals(configured, root.findViewWithTag<Button>("vot_yandex_native").isEnabled)
                    assertEquals(configured, root.findViewWithTag<Button>("vot_yandex_browser").isEnabled)
                    assertTrue(root.findViewWithTag<Button>("vot_yandex_embedded").isEnabled)
                    assertTrue(root.findViewWithTag<Button>("vot_yandex_close").isEnabled)
                    assertTrue(activity.window.attributes.flags and WindowManager.LayoutParams.FLAG_SECURE != 0)
                }
                if (attempt == 0) scenario.recreate()
            }
        }
    }

    @Test
    fun sdkCallbackIsEnabledOnlyWhenTheDeveloperConfiguredAClient() {
        val configured = BuildConfig.VOT_YANDEX_CLIENT_ID.isNotEmpty()
        val id = BuildConfig.VOT_YANDEX_CLIENT_ID.ifEmpty { "0000000000000000000000000000000a" }
        val sdkOptions = YandexAuthOptions(context, loggingEnabled = false)
        assertEquals(id, sdkOptions.clientId)
        assertFalse(sdkOptions.isLoggingEnabled)
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("yx$id:///auth/finish"))
            .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName)
        val callback = VotOAuthCallbackActivity::class.java.name
        val sdkCallback = "com.yandex.authsdk.internal.ChromeTabDataActivity"
        val flags = PackageManager.MATCH_DEFAULT_ONLY or PackageManager.MATCH_DISABLED_COMPONENTS
        val declared = context.packageManager.queryIntentActivities(intent, flags).filter { it.activityInfo.name == callback }
        assertEquals(1, declared.size)
        assertTrue(declared.single().activityInfo.exported)
        assertEquals(configured, declared.single().activityInfo.enabled)
        val active = context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        assertEquals(configured, active.any { it.activityInfo.name == callback })
        assertTrue(active.none { it.activityInfo.name == sdkCallback })
        val sdkActivity = context.packageManager.getActivityInfo(ComponentName(context, sdkCallback), flags)
        assertFalse(sdkActivity.exported)
        assertEquals(configured, sdkActivity.enabled)
        // Android ignores path matching for a scheme without an authority; SDK checks state.
        val wrongCallback = Intent(Intent.ACTION_VIEW, Uri.parse("yx${id}wrong:///auth/finish"))
            .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName)
        assertTrue(context.packageManager.queryIntentActivities(wrongCallback, flags).none { it.activityInfo.name == callback })
        val webCallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://yx$id.oauth.yandex.ru/auth/finish"))
            .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName)
        val webDeclared = context.packageManager.queryIntentActivities(webCallback, flags).filter { it.activityInfo.name == VotOAuthCallbackActivity::class.java.name }
        assertEquals(1, webDeclared.size)
        assertTrue(context.packageManager.queryIntentActivities(webCallback, flags).none { it.activityInfo.name == sdkCallback })
        assertTrue(webDeclared.single().activityInfo.exported)
        assertEquals(configured, webDeclared.single().activityInfo.enabled)
        val wrongWebCallback = Intent(Intent.ACTION_VIEW, Uri.parse("https://yx$id.oauth.yandex.ru/wrong"))
            .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(context.packageName)
        assertTrue(context.packageManager.queryIntentActivities(wrongWebCallback, flags).none { it.activityInfo.name == VotOAuthCallbackActivity::class.java.name })
    }

    @Test
    fun twoInstallationsDoNotShareTokensAndSdkExpiryCannotOverflow() {
        val root = File(context.cacheDir, "vot-sdk-store-test-${System.nanoTime()}").apply { mkdirs() }
        fun isolated(name: String): VotAccountStore {
            val directory = File(root, name).apply { mkdirs() }
            return VotAccountStore(object : ContextWrapper(context) {
                override fun getNoBackupFilesDir(): File = directory
            })
        }
        try {
            val first = isolated("first")
            val second = isolated("second")
            assertEquals(
                VotYandexLoginState.SIGNED_IN,
                VotYandexLoginResult.consume(YandexAuthResult.Success(YandexAuthToken("fake-first-account", 3600)), first::save, first::clearPendingSession)
            )
            assertEquals(null, second.token())
            second.save("fake-second-account", Long.MAX_VALUE)
            assertEquals("fake-first-account", first.token())
            assertEquals("fake-second-account", second.token())
            val ciphertext = File(root, "second/vot-yandex-account").readBytes().toString(Charsets.ISO_8859_1)
            assertFalse(ciphertext.contains("fake-second-account"))
            first.clear()
            assertEquals(null, first.token())
            assertEquals("fake-second-account", second.token())
        } finally {
            root.deleteRecursively()
        }
    }
}
