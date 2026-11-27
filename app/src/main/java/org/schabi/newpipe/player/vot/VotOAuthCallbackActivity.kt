package org.schabi.newpipe.player.vot

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Log
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity
import org.schabi.newpipe.BuildConfig
import org.schabi.newpipe.vot.VotOAuthReturn

class VotOAuthCallbackActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val callback = intent.dataString.takeIf { intent.action == Intent.ACTION_VIEW }
        intent.data = null
        if (BuildConfig.VOT_YANDEX_CLIENT_ID.isNotEmpty() && callback != null) {
            val destination = callbackIntent(this, callback, BuildConfig.VOT_YANDEX_CLIENT_ID)
            if (destination != null) {
                Log.i("VotAuth", "Android OAuth callback received")
                startActivity(destination)
            } else {
                Log.w("VotAuth", "Android OAuth callback rejected")
            }
        }
        finish()
    }

    companion object {
        internal fun callbackIntent(context: Context, callback: String, clientId: String): Intent? = when (VotOAuthReturn.classify(callback, clientId)) {
            VotOAuthReturn.PKCE -> Intent(context, VotAuthActivity::class.java)
                .putExtra(VotAuthActivity.ANDROID_CLIENT_EXTRA, true)
                .putExtra(VotAuthActivity.SCHEME_REDIRECT_EXTRA, Uri.parse(callback).scheme == "yx$clientId")
                .putExtra(VotAuthActivity.CALLBACK_EXTRA, callback)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

            // The native SDK may fall back to its implicit browser flow. It validates its own state.
            VotOAuthReturn.SDK -> Intent().setClassName(context, "com.yandex.authsdk.internal.ChromeTabDataActivity")
                .setData(Uri.parse(callback))

            VotOAuthReturn.REJECTED -> null
        }
    }
}
