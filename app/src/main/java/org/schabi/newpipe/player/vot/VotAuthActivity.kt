package org.schabi.newpipe.player.vot

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.browser.customtabs.CustomTabsIntent
import androidx.lifecycle.lifecycleScope
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.util.external_communication.ShareUtils
import org.schabi.newpipe.vot.VotAccountStore
import org.schabi.newpipe.vot.VotCatalog
import org.schabi.newpipe.vot.VotOAuthCallbackGate
import org.schabi.newpipe.vot.VotOAuthSession

private class VotOAuthExchangeException(val statusCode: Int, val reason: String) :
    IOException("Yandex OAuth: HTTP $statusCode $reason")

class VotAuthActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var status: TextView
    private lateinit var direct: Button
    private lateinit var session: VotOAuthSession
    private lateinit var callbackGate: VotOAuthCallbackGate
    private val accountStore by lazy { VotAccountStore(this) }
    private var browserMode = false
    private var browserPromptVisible = false
    private var exchanging = false
    private var directOnly = false
    private var androidClient = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        directOnly = intent.getBooleanExtra(DIRECT_ONLY_EXTRA, false)
        val startBrowser = intent.getBooleanExtra(START_BROWSER_EXTRA, false)
        val schemeRedirect = startBrowser || intent.getBooleanExtra(SCHEME_REDIRECT_EXTRA, false)
        intent.putExtra(SCHEME_REDIRECT_EXTRA, schemeRedirect)
        intent.removeExtra(START_BROWSER_EXTRA)
        if ((directOnly || startBrowser) && savedInstanceState == null) accountStore.clearPendingSession()
        val catalog = VotCatalog(this)
        androidClient = intent.getBooleanExtra(ANDROID_CLIENT_EXTRA, false) && BuildConfig.VOT_YANDEX_CLIENT_ID.isNotEmpty()
        val clientId = if (androidClient) BuildConfig.VOT_YANDEX_CLIENT_ID else catalog.clientId
        val redirectUri = when {
            !androidClient -> catalog.redirectUri
            schemeRedirect -> VotOAuthSession.androidBrowserRedirectUri(clientId)
            else -> VotOAuthSession.androidRedirectUri(clientId)
        }
        val pending = accountStore.pendingLogin(clientId, redirectUri)
        callbackGate = VotOAuthCallbackGate(pending != null && savedInstanceState?.getBoolean("callbackHandled") == true)
        session = pending?.session ?: VotOAuthSession(clientId, redirectUri)
        browserMode = pending?.externalBrowser == true
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        status = TextView(this).apply {
            tag = "vot_auth_status"
            setPadding(20, 16, 20, 16)
            setText(if (browserMode) browserInstructions else R.string.vot_login_secure)
        }
        val close = Button(this).apply {
            setText(R.string.close)
            setOnClickListener {
                accountStore.clearPendingSession()
                finish()
            }
        }
        val browser = Button(this).apply {
            tag = "vot_auth_browser"
            setText(if (androidClient) R.string.vot_sdk_browser else R.string.vot_login_browser)
            setOnClickListener { openBrowserLogin() }
            visibility = if (directOnly) View.GONE else View.VISIBLE
        }
        direct = Button(this).apply {
            tag = "vot_auth_direct"
            setText(R.string.vot_login_direct)
            visibility = if (browserMode) View.VISIBLE else View.GONE
            setOnClickListener { openDirectLogin() }
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            settings.setSupportMultipleWindows(false)
            webViewClient = VotAuthWebViewClient(
                isCallback = { session.isCallback(it) },
                navigate = { url, mainFrame -> navigate(url, mainFrame) },
                onNetworkError = { host, code ->
                    if (!exchanging) status.text = getString(R.string.vot_login_network_detail, host, code)
                },
                onHttpError = { host, code ->
                    if (!exchanging) status.text = getString(R.string.vot_login_http_error, host, code)
                }
            )
        }
        layout.addView(status)
        layout.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        layout.addView(direct)
        layout.addView(browser)
        layout.addView(close)
        setContentView(layout)
        if (!handleBrowserCallback(intent)) {
            if (startBrowser && savedInstanceState == null) {
                openBrowserLogin()
            } else if (callbackGate.handled) {
                web.visibility = View.GONE
                direct.visibility = View.VISIBLE
                status.setText(R.string.vot_login_interrupted)
            } else if (browserMode) {
                web.visibility = View.GONE
            } else {
                try {
                    if (pending == null) accountStore.savePendingSession(session, externalBrowser = false)
                    web.loadUrl(session.authorizationUrl)
                } catch (error: Exception) {
                    web.visibility = View.GONE
                    direct.visibility = View.VISIBLE
                    status.text = getString(R.string.vot_login_error, error.javaClass.simpleName)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleBrowserCallback(intent)
    }

    private fun handleBrowserCallback(incoming: Intent): Boolean {
        val callback = incoming.getStringExtra(CALLBACK_EXTRA) ?: return false
        incoming.removeExtra(CALLBACK_EXTRA)
        if (exchanging) return true
        val incomingAndroid = incoming.getBooleanExtra(ANDROID_CLIENT_EXTRA, false) && BuildConfig.VOT_YANDEX_CLIENT_ID.isNotEmpty()
        val clientId = if (incomingAndroid) BuildConfig.VOT_YANDEX_CLIENT_ID else session.clientId
        val redirectUri = when {
            !incomingAndroid -> session.redirectUri
            incoming.getBooleanExtra(SCHEME_REDIRECT_EXTRA, false) -> VotOAuthSession.androidBrowserRedirectUri(clientId)
            else -> VotOAuthSession.androidRedirectUri(clientId)
        }
        val pending = accountStore.pendingLogin(clientId, redirectUri)
            ?.takeIf { it.externalBrowser }?.session
        if (pending == null) {
            status.setText(R.string.vot_login_session_expired)
            return true
        }
        if (callbackGate.handled && pending.state == session.state) return true
        val code = runCatching { pending.callbackCode(callback) }.getOrElse {
            status.setText(R.string.vot_login_callback_rejected)
            return true
        }
        if (pending.state != session.state) callbackGate.reset()
        session = pending
        androidClient = incomingAndroid
        callbackGate.accept()
        browserMode = true
        direct.visibility = View.VISIBLE
        web.stopLoading()
        web.visibility = View.GONE
        Log.i("VotAuth", "Browser OAuth response validated")
        exchangeCode(code)
        return true
    }

    private fun navigate(url: String, mainFrame: Boolean = true): Boolean {
        if (url == "about:blank") return false
        if (session.isCallback(url)) {
            if (!mainFrame) return true
            if (!exchanging && !callbackGate.handled) {
                val code = runCatching { session.callbackCode(url) }.getOrElse {
                    status.text = getString(R.string.vot_login_error, it.message)
                    return true
                }
                callbackGate.accept()
                Log.i("VotAuth", "Embedded OAuth response validated")
                exchangeCode(code)
            }
            return true
        }
        val uri = Uri.parse(url)
        if (uri.scheme == "intent") {
            // Stay in the embedded login screen, never launch an arbitrary intent.
            val intent = runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }.getOrNull()
            val destination = listOfNotNull(intent?.getStringExtra("browser_fallback_url"), intent?.dataString)
                .firstOrNull { VotOAuthSession.isLoginUrl(it) }
            if (destination != null && mainFrame) {
                if (!navigate(destination)) web.loadUrl(destination)
                return true
            }
        }
        val allowed = VotOAuthSession.isLoginUrl(url)
        if (!allowed && mainFrame && uri.scheme == "https") {
            offerExternalSignIn()
            return true
        }
        if (!allowed && mainFrame) {
            // Never put the query, authorization code, or state into diagnostics.
            val origin = "${uri.scheme.orEmpty()}://${uri.host.orEmpty()}"
            Log.w("VotAuth", "Blocked login navigation: $origin")
            status.text = getString(R.string.vot_login_blocked_detail, origin)
        }
        return !allowed
    }

    private fun offerExternalSignIn() {
        if (browserPromptVisible) return
        val configuredFlow = directOnly || androidClient
        val message = if (configuredFlow) R.string.vot_sdk_external_required else R.string.vot_login_google_browser_required
        status.setText(message)
        browserPromptVisible = true
        AlertDialog.Builder(this).setMessage(message)
            .setPositiveButton(if (configuredFlow) R.string.vot_sdk_browser else R.string.vot_login_browser) { _, _ ->
                if (directOnly) {
                    startActivity(VotYandexLoginActivity.browserSignInIntent(this))
                    finish()
                } else {
                    openBrowserLogin()
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { browserPromptVisible = false }.show()
    }

    private fun openDirectLogin() {
        if (exchanging) return
        try {
            val redirectUri = if (androidClient) VotOAuthSession.androidRedirectUri(session.clientId) else session.redirectUri
            val next = VotOAuthSession(session.clientId, redirectUri)
            accountStore.savePendingSession(next, externalBrowser = false)
            intent.putExtra(SCHEME_REDIRECT_EXTRA, false)
            session = next
            callbackGate.reset()
            browserMode = false
            web.stopLoading()
            web.visibility = View.VISIBLE
            direct.visibility = View.GONE
            status.setText(R.string.vot_login_secure)
            web.loadUrl(session.authorizationUrl)
        } catch (error: Exception) {
            status.text = getString(R.string.vot_login_error, error.javaClass.simpleName)
        }
    }

    private fun openBrowserLogin() {
        if (exchanging || directOnly) return
        try {
            val redirectUri = if (androidClient) VotOAuthSession.androidBrowserRedirectUri(session.clientId) else session.redirectUri
            val next = VotOAuthSession(session.clientId, redirectUri)
            accountStore.savePendingSession(next)
            intent.putExtra(SCHEME_REDIRECT_EXTRA, androidClient)
            session = next
            callbackGate.reset()
            browserMode = true
            web.stopLoading()
            web.visibility = View.GONE
            direct.visibility = View.VISIBLE
            status.setText(browserInstructions)
            // Only the app-generated Yandex PKCE URL leaves the app, never an intercepted link.
            if (androidClient) {
                startActivity(browserIntent(this, session.authorizationUrl))
                Log.i("VotAuth", "Browser PKCE sign-in launched")
            } else {
                ShareUtils.openUrlInBrowser(this, session.authorizationUrl)
            }
        } catch (error: Exception) {
            status.text = getString(R.string.vot_login_error, error.javaClass.simpleName)
        }
    }

    private val browserInstructions
        get() = if (androidClient) R.string.vot_login_browser_waiting else R.string.vot_login_browser_instructions

    private fun exchangeCode(code: String) {
        if (exchanging) return
        exchanging = true
        val authSession = session
        web.stopLoading()
        web.visibility = View.GONE
        direct.visibility = View.GONE
        status.setText(R.string.vot_login_finishing)
        lifecycleScope.launch {
            try {
                runInterruptible(Dispatchers.IO) {
                    val client = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS)
                        .readTimeout(20, TimeUnit.SECONDS).callTimeout(40, TimeUnit.SECONDS)
                        .followRedirects(false).build()
                    val request = Request.Builder().url("https://oauth.yandex.ru/token")
                        .post(authSession.exchangeBody(code).toRequestBody("application/x-www-form-urlencoded".toMediaType())).build()
                    client.newCall(request).execute().use { response ->
                        val data = runCatching { JSONObject(response.body.string()) }.getOrNull()
                        if (!response.isSuccessful || data == null || data.has("error")) {
                            val reason = data?.optString("error")?.takeIf {
                                it in setOf("authorization_pending", "bad_verification_code", "invalid_client", "invalid_grant", "invalid_request", "invalid_scope", "unauthorized_client", "unsupported_grant_type", "access_denied")
                            } ?: "unknown_error"
                            throw VotOAuthExchangeException(response.code, reason)
                        }
                        val token = data.getString("access_token")
                        val expiresIn = if (data.isNull("expires_in")) Long.MAX_VALUE else data.getLong("expires_in")
                        require(token.isNotBlank() && token.length <= 8192 && expiresIn > 60) { "Invalid OAuth token response" }
                        accountStore.save(token, expiresIn)
                        runCatching { accountStore.clearPendingSession() }
                    }
                }
                Log.i("VotAuth", "OAuth token saved")
                android.widget.Toast.makeText(this@VotAuthActivity, R.string.vot_logged_in, android.widget.Toast.LENGTH_LONG).show()
                finish()
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                val detail = if (error is VotOAuthExchangeException) "HTTP ${error.statusCode}, ${error.reason}" else error.javaClass.simpleName
                if (error is VotOAuthExchangeException) {
                    Log.w("VotAuth", "OAuth exchange failed: HTTP ${error.statusCode}, reason=${error.reason}")
                }
                if (error is VotOAuthExchangeException && error.reason == "invalid_grant") {
                    accountStore.clearPendingSession()
                    status.setText(R.string.vot_login_invalid_grant)
                } else {
                    status.text = getString(R.string.vot_login_error, detail)
                }
                exchanging = false
                direct.visibility = View.VISIBLE
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("callbackHandled", callbackGate.handled)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        web.stopLoading()
        web.destroy()
        super.onDestroy()
    }

    companion object {
        internal fun browserIntent(context: Context, authorizationUrl: String): Intent = CustomTabsIntent.Builder().setShareState(CustomTabsIntent.SHARE_STATE_OFF).build().intent.apply {
            data = Uri.parse(authorizationUrl)
            putExtra(Intent.EXTRA_REFERRER, Uri.parse("android-app://${context.packageName}"))
        }

        const val CALLBACK_EXTRA = "org.schabi.newpipe.vot.OAUTH_CALLBACK"
        const val DIRECT_ONLY_EXTRA = "org.schabi.newpipe.vot.DIRECT_ONLY"
        const val ANDROID_CLIENT_EXTRA = "org.schabi.newpipe.vot.ANDROID_CLIENT"
        const val START_BROWSER_EXTRA = "org.schabi.newpipe.vot.START_BROWSER"
        const val SCHEME_REDIRECT_EXTRA = "org.schabi.newpipe.vot.SCHEME_REDIRECT"
    }
}
