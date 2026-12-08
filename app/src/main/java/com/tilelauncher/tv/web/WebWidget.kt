package com.tilelauncher.tv.web

import android.annotation.SuppressLint
import android.graphics.Color
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/** JS bridge so a widget can launch an app: `window.TileTV.openApp('com.netflix.ninja')`. */
class WidgetBridge(private val onOpenApp: (String) -> Unit) {

    @JavascriptInterface
    fun openApp(packageName: String) {
        onOpenApp(packageName)
    }

    @JavascriptInterface
    fun log(message: String) {
        Log.d("TileTVWidget", message)
    }
}

/**
 * Renders a user-authored HTML/JS widget.
 * Non-interactive tiles never take D-pad focus; the full-screen view does.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebWidget(
    html: String,
    interactive: Boolean,
    modifier: Modifier = Modifier,
    onOpenApp: (String) -> Unit = {}
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                isHorizontalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.mediaPlaybackRequiresUserGesture = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                webViewClient = WebViewClient()
                addJavascriptInterface(WidgetBridge(onOpenApp), "TileTV")
                if (!interactive) {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                }
                loadHtml(this, html)
            }
        },
        update = { webView ->
            if (!interactive) {
                webView.isFocusable = false
                webView.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
            if (webView.tag != html) loadHtml(webView, html)
        }
    )
}

private fun loadHtml(webView: WebView, html: String) {
    webView.tag = html
    webView.loadDataWithBaseURL("https://widget.local/", html, "text/html", "utf-8", null)
}
