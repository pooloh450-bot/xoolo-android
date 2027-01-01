package app.xoolo.arcade.ui

import android.content.Intent
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * All web views in the app share one helper process. When Android ends it to free memory, every web view
 * must say "I've got this", or Android closes the whole app. The YouTube player didn't, so it does here.
 */
fun View.guardWebViews(onLost: () -> Unit) {
    if (this is WebView) webViewClient = object : WebViewClient() {
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { view.post { onLost() }; return true }
        // a link still opens outside, as before
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            runCatching { view.context.startActivity(Intent(Intent.ACTION_VIEW, request.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return true
        }
    }
    else if (this is ViewGroup) for (i in 0 until childCount) getChildAt(i).guardWebViews(onLost)
}
