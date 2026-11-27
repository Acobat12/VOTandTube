package org.schabi.newpipe.player.vot

import android.graphics.Bitmap
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient

class VotAuthWebViewClient(
    private val isCallback: (String) -> Boolean,
    private val navigate: (String, Boolean) -> Boolean,
    private val onNetworkError: (String, Int) -> Unit = { _, _ -> },
    private val onHttpError: (String, Int) -> Unit = { _, _ -> }
) : WebViewClient() {
    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = navigate(request.url.toString(), request.isForMainFrame)

    @Deprecated("Compatibility with Android 6 WebView")
    override fun shouldOverrideUrlLoading(view: WebView, url: String): Boolean = navigate(url, true)

    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
        if (isCallback(url)) {
            view.stopLoading()
            navigate(url, true)
        }
    }

    override fun onPageFinished(view: WebView, url: String) {
        if (isCallback(url)) navigate(url, true)
    }

    override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
        // Passport can finish login via a same-document navigation, not a new page load.
        if (isCallback(url)) navigate(url, true)
    }

    override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
        if (request.isForMainFrame) onNetworkError(request.url.host.orEmpty(), error.errorCode)
    }

    override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, response: WebResourceResponse) {
        if (request.isForMainFrame) onHttpError(request.url.host.orEmpty(), response.statusCode)
    }
}
