package org.schabi.newpipe.player.vot

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.yandex.authsdk.YandexAuthLoginOptions
import com.yandex.authsdk.YandexAuthOptions
import com.yandex.authsdk.YandexAuthSdk
import com.yandex.authsdk.internal.strategy.LoginType
import kotlinx.coroutines.launch
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper

class VotYandexLoginActivity : AppCompatActivity() {
    private lateinit var model: VotYandexLoginViewModel
    private lateinit var status: TextView
    private lateinit var nativeLogin: Button
    private lateinit var embeddedLogin: Button
    private lateinit var browserLogin: Button
    private lateinit var close: Button
    private lateinit var launcher: ActivityResultLauncher<YandexAuthLoginOptions>
    private val configured get() = BuildConfig.VOT_YANDEX_CLIENT_ID.isNotEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        val openBrowser = intent.getBooleanExtra(OPEN_BROWSER_EXTRA, false)
        intent.removeExtra(OPEN_BROWSER_EXTRA)
        setTitle(R.string.vot_login)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        model = ViewModelProvider(this)[VotYandexLoginViewModel::class.java]
        model.restorePending(savedInstanceState?.getBoolean("waiting") == true)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val padding = (20 * resources.displayMetrics.density).toInt()
            setPadding(padding, padding, padding, padding)
        }
        status = TextView(this).apply { tag = "vot_yandex_login_status" }
        nativeLogin = Button(this).apply {
            tag = "vot_yandex_native"
            setText(R.string.vot_sdk_native)
            setOnClickListener { begin(LoginType.NATIVE) }
        }
        embeddedLogin = Button(this).apply {
            tag = "vot_yandex_embedded"
            setText(R.string.vot_sdk_embedded)
            setOnClickListener {
                startActivity(
                    Intent(this@VotYandexLoginActivity, VotAuthActivity::class.java)
                        .putExtra(VotAuthActivity.DIRECT_ONLY_EXTRA, true)
                        .putExtra(VotAuthActivity.ANDROID_CLIENT_EXTRA, configured)
                )
                finish()
            }
        }
        browserLogin = Button(this).apply {
            tag = "vot_yandex_browser"
            setText(R.string.vot_sdk_browser)
            setOnClickListener { beginBrowser() }
        }
        close = Button(this).apply {
            tag = "vot_yandex_close"
            setText(R.string.close)
            setOnClickListener { finish() }
        }
        listOf(status, embeddedLogin, nativeLogin, browserLogin, close).forEach(layout::addView)
        setContentView(ScrollView(this).apply { addView(layout) })
        if (configured) {
            val sdk = YandexAuthSdk.create(YandexAuthOptions(this, loggingEnabled = false))
            launcher = registerForActivityResult(sdk.contract, model::receive)
        }
        render(model.state.value)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.state.collect { outcome ->
                    if (outcome == VotYandexLoginState.SIGNED_IN) {
                        Toast.makeText(this@VotYandexLoginActivity, R.string.vot_logged_in, Toast.LENGTH_LONG).show()
                        finish()
                    } else {
                        render(outcome)
                    }
                }
            }
        }
        if (savedInstanceState == null && openBrowser) beginBrowser()
    }

    private fun beginBrowser() {
        if (!configured) return
        startActivity(
            Intent(this, VotAuthActivity::class.java)
                .putExtra(VotAuthActivity.ANDROID_CLIENT_EXTRA, true)
                .putExtra(VotAuthActivity.START_BROWSER_EXTRA, true)
        )
        finish()
    }

    private fun begin(type: LoginType) {
        if (!configured) return
        try {
            if (!model.begin()) return
            render(model.state.value)
            launcher.launch(YandexAuthLoginOptions(type))
        } catch (_: Exception) {
            model.launchFailed()
            Log.w("VotAuth", "Yandex LoginSDK launch failed")
        }
    }

    private fun render(outcome: VotYandexLoginState) {
        val busy = outcome == VotYandexLoginState.WAITING || outcome == VotYandexLoginState.SAVING
        status.setText(
            if (!configured) {
                R.string.vot_sdk_not_configured
            } else {
                when (outcome) {
                    VotYandexLoginState.WAITING -> R.string.vot_sdk_waiting
                    VotYandexLoginState.SAVING -> R.string.vot_login_finishing
                    VotYandexLoginState.CANCELLED -> R.string.vot_sdk_cancelled
                    VotYandexLoginState.NETWORK_ERROR -> R.string.vot_sdk_network_error
                    VotYandexLoginState.SECURITY_ERROR -> R.string.vot_login_callback_rejected
                    VotYandexLoginState.PROVIDER_ERROR -> R.string.vot_sdk_error
                    VotYandexLoginState.STORAGE_ERROR -> R.string.vot_sdk_storage_error
                    else -> R.string.vot_sdk_hint
                }
            }
        )
        nativeLogin.isEnabled = configured && !busy
        browserLogin.isEnabled = configured && !busy
        embeddedLogin.isEnabled = !busy
        close.isEnabled = outcome != VotYandexLoginState.SAVING
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("waiting", model.state.value == VotYandexLoginState.WAITING)
        super.onSaveInstanceState(outState)
    }

    companion object {
        internal const val OPEN_BROWSER_EXTRA = "org.schabi.newpipe.vot.OPEN_BROWSER"

        internal fun browserSignInIntent(context: Context): Intent = Intent(context, VotYandexLoginActivity::class.java).putExtra(OPEN_BROWSER_EXTRA, true)
    }
}
