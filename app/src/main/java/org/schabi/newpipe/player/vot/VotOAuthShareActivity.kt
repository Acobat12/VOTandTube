package org.schabi.newpipe.player.vot

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper
import org.schabi.newpipe.vot.VotAccountStore
import org.schabi.newpipe.vot.VotCatalog

class VotOAuthShareActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        ThemeHelper.setTheme(this)
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val catalog = VotCatalog(this)
        val pending = VotAccountStore(this).pendingLogin(catalog.clientId, catalog.redirectUri)
            ?.takeIf { it.externalBrowser }?.session
        val shared = runCatching {
            if (intent.action == Intent.ACTION_SEND && intent.type == "text/plain") {
                intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString()
            } else {
                null
            }
        }.getOrNull()
        val callback = shared?.let { runCatching { pending?.sharedCallbackUrl(it) }.getOrNull() }
        intent.removeExtra(Intent.EXTRA_TEXT)
        intent.clipData = null
        if (callback != null) {
            // Only a validated URI with the active nonce enters the private token exchange screen.
            startActivity(
                Intent(this, VotAuthActivity::class.java)
                    .putExtra(VotAuthActivity.CALLBACK_EXTRA, callback)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
            finish()
            return
        }
        val layout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        layout.addView(
            TextView(this).apply {
                setPadding(24, 24, 24, 24)
                setText(if (pending == null) R.string.vot_login_session_expired else R.string.vot_login_share_invalid)
            }
        )
        layout.addView(
            Button(this).apply {
                setText(R.string.vot_login)
                setOnClickListener {
                    startActivity(Intent(this@VotOAuthShareActivity, VotAuthActivity::class.java))
                    finish()
                }
            }
        )
        layout.addView(
            Button(this).apply {
                setText(R.string.close)
                setOnClickListener { finish() }
            }
        )
        setContentView(layout)
    }
}
