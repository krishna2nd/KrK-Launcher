package com.tilelauncher.tv.data

import android.content.Context
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/** One extracted value, ready to be shown in the ticker or a bottom-bar slot. */
data class ScrapeItem(
    val label: String,
    val value: String = "",
    val change: Double? = null,
    val href: String? = null
)

data class ScrapeOutcome(
    val items: List<ScrapeItem> = emptyList(),
    val error: String? = null,
    val at: Long = System.currentTimeMillis()
)

/** Last known good value of a bottom-bar slot (kept across reboots). */
data class SlotValue(
    val text: String,
    val at: Long,
    val stale: Boolean = false,
    val error: String? = null
)

/**
 * The single place that talks to the web for tickers and bottom-bar slots.
 *
 * Three ways to get data, exactly as a broker portal needs:
 *
 * 1. **Public HTTP** — any page or JSON endpoint, parsed with CSS, XPath or a JS snippet.
 * 2. **Session / token** — the same fetch, but with the WebView's cookies for that host
 *    (`AuthMode.SESSION`) and/or custom `Name: value` headers, so a logged-in Kite /
 *    broker page or an API endpoint behind a token keeps working.
 * 3. **Cached fallback** — every successful value is cached (memory + SharedPreferences),
 *    so a failed scrape shows the last known value marked *stale* instead of a blank tile.
 *
 * All network work happens on [Dispatchers.IO]; nothing here can block the launcher UI.
 */
class ScrapeEngine(private val context: Context) {

    private val http = HttpClient()
    private val prefs = context.getSharedPreferences("tile_tv_scrape_cache", Context.MODE_PRIVATE)
    // Sources are fetched in parallel, so both caches are shared across IO threads.
    private val bodyCache = ConcurrentHashMap<String, CachedBody>()
    private val slotCache = ConcurrentHashMap<String, SlotValue>()

    private data class CachedBody(val body: String, val at: Long)

    init {
        runCatching { prefs.all.forEach { (key, value) -> parseSlot(key, value as? String) } }
    }

    // ---------------------------------------------------------------- fetching

    /** GET [url], reusing a body younger than [ttlSeconds]. */
    suspend fun body(
        url: String,
        auth: AuthMode = AuthMode.PUBLIC,
        headers: String = "",
        ttlSeconds: Int = 0
    ): String = withContext(Dispatchers.IO) {
        val target = normalize(url)
        val key = "$target|${auth.name}|${headers.hashCode()}"
        if (ttlSeconds > 0) {
            bodyCache[key]?.let { hit ->
                if (System.currentTimeMillis() - hit.at <= ttlSeconds * 1000L) return@withContext hit.body
            }
        }
        val extra = parseHeaders(headers)
        if (auth == AuthMode.SESSION) {
            val cookie = runCatching { CookieManager.getInstance().getCookie(target) }.getOrNull()
            if (!cookie.isNullOrBlank()) extra["Cookie"] = cookie
        }
        val fetched = http.get(target, extra)
        if (bodyCache.size > 40) bodyCache.clear()
        bodyCache[key] = CachedBody(fetched, System.currentTimeMillis())
        fetched
    }

    /** Drops cached bodies so the next fetch hits the network (manual refresh). */
    fun invalidate() {
        bodyCache.clear()
    }

    fun cookiesFor(url: String): String =
        runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull().orEmpty()

    // ---------------------------------------------------------------- ticker

    /** Turns one ticker source into scrollable items, or an error for the settings panel. */
    suspend fun items(source: TickerSource): ScrapeOutcome = runCatching {
        if (source.url.isBlank()) error("no URL")
        val body = body(
            url = source.url,
            auth = source.auth,
            headers = source.headers,
            ttlSeconds = source.refreshSeconds
        )
        ScrapeOutcome(items = extract(body, source), at = System.currentTimeMillis())
    }.getOrElse { error ->
        ScrapeOutcome(error = error.message ?: "fetch failed", at = System.currentTimeMillis())
    }

    private fun extract(body: String, source: TickerSource): List<ScrapeItem> {
        val raw: List<ScrapeItem> = when (source.mode) {
            SourceMode.AUTO -> NewsSource().parseAuto(body, source.url).map { headline ->
                ScrapeItem(headline.title, href = headline.link)
            }
            SourceMode.CSS -> cssItems(body, source.url, source.expression)
            SourceMode.XPATH -> XPath.select(Jsoup.parse(body, source.url), source.expression)
                .map { ScrapeItem(it.text, href = it.href) }
            SourceMode.JS -> JsExtractor.run(body, source.url, source.expression)
                .map { ScrapeItem(it.label, it.value, it.change) }
        }
        val formatted = if (source.format == ExtractFormat.QUOTE) raw.map { quote(it) } else raw
        return formatted
            .filter { it.label.isNotBlank() || it.value.isNotBlank() }
            .distinctBy { it.label to it.value }
            .take(source.maxItems.coerceIn(1, 30))
    }

    private fun cssItems(body: String, url: String, selector: String): List<ScrapeItem> {
        if (selector.isBlank()) return emptyList()
        val doc = runCatching { Jsoup.parse(body, url) }.getOrNull() ?: return emptyList()
        val nodes = runCatching { doc.select(selector) }.getOrNull() ?: return emptyList()
        return nodes.mapNotNull { node ->
            val text = node.text().replace(Regex("\\s+"), " ").trim()
            if (text.isEmpty()) return@mapNotNull null
            val anchor = if (node.tagName() == "a") node else node.selectFirst("a[href]")
            ScrapeItem(text, href = anchor?.absUrl("href")?.takeIf { it.startsWith("http") })
        }
    }

    /** `LABEL|VALUE|CHANGE` or `LABEL 23456.70 +0.42%` -> structured item. */
    private fun quote(item: ScrapeItem): ScrapeItem {
        if (item.value.isNotBlank()) return item
        val text = item.label
        if (text.contains('|')) {
            val parts = text.split('|').map { it.trim() }
            if (parts.size >= 2) {
                return ScrapeItem(
                    label = parts[0],
                    value = parts[1],
                    change = parseChange(parts.getOrNull(2)),
                    href = item.href
                )
            }
        }
        val percent = Regex("([+-]?\\d+(?:\\.\\d+)?)\\s*%").find(text)
        val number = Regex("[-+]?\\d[\\d,.]*").find(text.replace(percent?.value.orEmpty(), ""))
        if (number == null) return item
        val label = text.substring(0, number.range.first).trim().trimEnd(':', '-', '|')
        val value = number.value.trim()
        return ScrapeItem(
            label = label.ifBlank { text },
            value = value,
            change = parseChange(percent?.groupValues?.get(1)),
            href = item.href
        )
    }

    private fun parseChange(raw: String?): Double? {
        if (raw == null) return null
        return raw.replace("%", "").replace(",", "").trim().toDoubleOrNull()
    }

    // ---------------------------------------------------------------- slots

    /** Fetches one bottom-bar metric; falls back to the cached value when the scrape fails. */
    suspend fun slot(slot: MetricSlot): SlotValue {
        val result = runCatching {
            if (slot.url.isBlank()) error("no URL")
            val body = body(
                url = slot.url,
                auth = slot.auth,
                headers = slot.headers,
                ttlSeconds = slot.refreshSeconds
            )
            val items = when (slot.mode) {
                SourceMode.AUTO -> NewsSource().parseAuto(body, slot.url)
                    .map { ScrapeItem(it.title) }
                SourceMode.CSS -> cssItems(body, slot.url, slot.expression)
                SourceMode.XPATH -> XPath.select(Jsoup.parse(body, slot.url), slot.expression)
                    .map { ScrapeItem(it.text) }
                SourceMode.JS -> JsExtractor.run(body, slot.url, slot.expression)
                    .map { ScrapeItem(it.label, it.value, it.change) }
            }
            val value = items.firstOrNull { it.value.isNotBlank() }?.value
                ?: items.firstOrNull()?.label
                ?: error("nothing matched")
            value
        }
        return result.fold(
            onSuccess = { value ->
                val clean = "${slot.prefix}$value${slot.suffix}".trim()
                SlotValue(clean, System.currentTimeMillis())
                    .also { rememberSlot(slot.id, it) }
            },
            onFailure = { error ->
                val cached = slotCache[slot.id]
                if (cached != null) {
                    cached.copy(stale = true, error = error.message ?: "failed")
                } else {
                    SlotValue("—", 0L, stale = true, error = error.message ?: "failed")
                }
            }
        )
    }

    fun cachedSlot(slotId: String): SlotValue? = slotCache[slotId]

    private fun rememberSlot(id: String, value: SlotValue) {
        slotCache[id] = value
        runCatching {
            prefs.edit()
                .putString(id, JSONObject().put("v", value.text).put("at", value.at).toString())
                .apply()
        }
    }

    private fun parseSlot(key: String, raw: String?) {
        if (raw == null) return
        runCatching {
            val json = JSONObject(raw)
            val text = json.optString("v")
            if (text.isNotBlank()) {
                slotCache[key] = SlotValue(text, json.optLong("at", 0L), stale = true)
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun parseHeaders(raw: String): MutableMap<String, String> {
        val headers = LinkedHashMap<String, String>()
        raw.lines().forEach { line ->
            val index = line.indexOf(':')
            if (index > 0) {
                val name = line.substring(0, index).trim()
                val value = line.substring(index + 1).trim()
                if (name.isNotEmpty() && value.isNotEmpty()) headers[name] = value
            }
        }
        return headers
    }

    private fun normalize(raw: String): String {
        val trimmed = raw.trim()
        return if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
    }
}
