package com.tilelauncher.tv.web

import android.annotation.SuppressLint
import android.graphics.Color
import android.util.Log
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors

/**
 * JS bridge for widgets.
 *
 * - `window.TileTV.openApp('com.netflix.ninja')` launches an app.
 * - `tileTV.fetchText(url)` / `tileTV.fetchJson(url)` / `tileTV.scrape(url, 'css selector')`
 *   are provided by the bootstrap script below. They fetch through the launcher
 *   (so cross-origin pages work without CORS) and hand the body back to the widget.
 */
class WidgetBridge(
    private val onOpenApp: (String) -> Unit,
    private val webViewProvider: () -> WebView?
) {

    @JavascriptInterface
    fun openApp(packageName: String) {
        onOpenApp(packageName)
    }

    @JavascriptInterface
    fun log(message: String) {
        Log.d("TileTVWidget", message)
    }

    /**
     * Called from widget JS as `TileTV.fetch(url, callbackId, cacheSeconds)`.
     * Answers with `window.__tileTVHttp(callbackId, ok, payload)`.
     */
    @JavascriptInterface
    fun fetch(url: String, callbackId: String, cacheSeconds: Int) {
        val normalized = normalizeUrl(url)
        if (normalized == null) {
            deliver(callbackId, false, "only http(s) URLs can be scraped")
            return
        }
        WidgetHttp.fetch(normalized, cacheSeconds) { ok, payload ->
            deliver(callbackId, ok, payload)
        }
    }

    private fun deliver(callbackId: String, ok: Boolean, payload: String) {
        val view = webViewProvider() ?: return
        val script = "window.__tileTVHttp && window.__tileTVHttp(" +
            JSONObject.quote(callbackId) + "," + ok + "," + JSONObject.quote(payload) + ")"
        view.post { runCatching { view.evaluateJavascript(script, null) } }
    }
}

private fun normalizeUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val withScheme = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
        trimmed
    } else {
        "https://$trimmed"
    }
    val uri = runCatching { URI(withScheme) }.getOrNull() ?: return null
    val scheme = uri.scheme ?: return null
    if (!scheme.equals("http", true) && !scheme.equals("https", true)) return null
    return withScheme
}

/** Shared, cached HTTP GET used by widget scraping. Runs off the UI thread. */
internal object WidgetHttp {

    private const val MAX_BYTES = 3_000_000

    private class Entry(val at: Long, val body: String)

    private val cache = ConcurrentHashMap<String, Entry>()
    private val pool = Executors.newFixedThreadPool(2) { runnable ->
        Thread(runnable, "tiletv-widget-http").apply { isDaemon = true }
    }

    fun fetch(url: String, cacheSeconds: Int, onResult: (Boolean, String) -> Unit) {
        val ttl = cacheSeconds.coerceIn(0, 3600) * 1000L
        val hit = cache[url]
        if (ttl > 0 && hit != null && System.currentTimeMillis() - hit.at <= ttl) {
            onResult(true, hit.body)
            return
        }
        pool.execute {
            runCatching { download(url) }
                .onSuccess { body ->
                    if (ttl > 0) {
                        if (cache.size > 40) cache.clear()
                        cache[url] = Entry(System.currentTimeMillis(), body)
                    }
                    onResult(true, body)
                }
                .onFailure { error ->
                    onResult(false, error.message ?: "network error")
                }
        }
    }

    private fun download(url: String): String {
        var current = url
        for (hop in 0 until 4) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 11; Android TV) TileTVLauncher/1.0"
                )
                setRequestProperty(
                    "Accept",
                    "text/html,application/xhtml+xml,application/json;q=0.9,*/*;q=0.8"
                )
                setRequestProperty("Accept-Language", "en-US,en;q=0.8")
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")
                        ?: error("redirect without a Location header")
                    current = URL(URL(current), location).toString()
                    continue
                }
                if (code !in 200..299) error("HTTP $code")
                val bytes = ByteArrayOutputStream().also { sink ->
                    connection.inputStream.use { input ->
                        val buffer = ByteArray(16 * 1024)
                        var total = 0
                        while (total < MAX_BYTES) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            sink.write(buffer, 0, read)
                            total += read
                        }
                    }
                }.toByteArray()
                val declared = connection.contentType
                    ?.let { Regex("charset=([^;]+)", RegexOption.IGNORE_CASE).find(it) }
                    ?.groupValues?.get(1)?.trim('"', ' ')
                val encoding: Charset = declared?.let { name ->
                    runCatching { Charset.forName(name) }.getOrNull()
                } ?: Charsets.UTF_8
                return String(bytes, encoding)
            } finally {
                connection.disconnect()
            }
        }
        error("too many redirects")
    }
}

/** Injected into every widget so authors only touch friendly helpers. */
private val BOOTSTRAP = """
<script>
(function () {
  if (window.tileTV && window.tileTV.scrape) return;
  var seq = 0, pending = {};
  window.__tileTVHttp = function (id, ok, payload) {
    var fn = pending[id];
    if (!fn) return;
    delete pending[id];
    fn(ok, payload);
  };
  function request(url, cacheSeconds) {
    return new Promise(function (resolve, reject) {
      var id = 'q' + (++seq);
      pending[id] = function (ok, payload) {
        ok ? resolve(payload) : reject(new Error(payload));
      };
      try {
        TileTV.fetch(String(url), id, cacheSeconds === undefined ? 90 : cacheSeconds);
      } catch (e) {
        delete pending[id];
        reject(e);
      }
    });
  }
  function parse(html) {
    return new DOMParser().parseFromString(html, 'text/html');
  }
  var api = window.tileTV || {};
  api.fetchText = function (url, cacheSeconds) { return request(url, cacheSeconds); };
  api.fetchJson = function (url, cacheSeconds) {
    return request(url, cacheSeconds).then(function (text) { return JSON.parse(text); });
  };
  api.html = parse;
  api.scrape = function (url, selector, cacheSeconds) {
    return request(url, cacheSeconds).then(function (text) {
      return Array.prototype.slice.call(parse(text).querySelectorAll(selector));
    });
  };
  api.text = function (node) {
    return node ? (node.textContent || '').replace(/\s+/g, ' ').trim() : '';
  };
  api.log = function (message) {
    try { TileTV.log(String(message)); } catch (e) {}
  };
  window.tileTV = api;
})();
</script>
""".trimIndent()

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
    onOpenApp: (String) -> Unit = {},
    onTap: (() -> Unit)? = null
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            lateinit var view: WebView
            view = WebView(context).apply {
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
                addJavascriptInterface(WidgetBridge(onOpenApp) { view }, "TileTV")
                if (!interactive) {
                    isFocusable = false
                    isFocusableInTouchMode = false
                    descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
                    if (onTap != null) {
                        // Preview tiles ignore the remote, so a click opens the full view.
                        isClickable = false
                        isLongClickable = false
                        setOnTouchListener { _, event ->
                            if (event.actionMasked == MotionEvent.ACTION_UP) onTap()
                            true
                        }
                    }
                }
                loadWidget(this, html)
            }
            view
        },
        update = { webView ->
            if (!interactive) {
                webView.isFocusable = false
                webView.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
            }
            if (webView.tag != html) loadWidget(webView, html)
        },
        onRelease = { webView ->
            runCatching { webView.removeJavascriptInterface("TileTV") }
            runCatching { (webView.parent as? ViewGroup)?.removeView(webView) }
            runCatching { webView.destroy() }
        }
    )
}

private fun loadWidget(webView: WebView, html: String) {
    webView.tag = html
    webView.loadDataWithBaseURL(
        "https://widget.local/",
        injectBootstrap(html),
        "text/html",
        "utf-8",
        null
    )
}

private fun injectBootstrap(html: String): String {
    val headIndex = html.indexOf("<head", ignoreCase = true)
    if (headIndex < 0) return BOOTSTRAP + html
    val close = html.indexOf('>', headIndex)
    if (close < 0) return BOOTSTRAP + html
    return html.substring(0, close + 1) + "\n" + BOOTSTRAP + html.substring(close + 1)
}
