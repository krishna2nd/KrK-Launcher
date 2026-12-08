package com.tilelauncher.tv.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class TileKind { APP, FOLDER, MARKET, WEB }

enum class ThemeMode { DARK, MIDNIGHT, LIGHT }

/** How a ticker/bottom-bar source turns a fetched document into values. */
enum class SourceMode {
    /** Guess: RSS/Atom, JSON, whole web page or `url :: css` (legacy syntax). */
    AUTO,
    /** CSS selector, e.g. `.ticker-row` or `table#gainers td`. */
    CSS,
    /** XPath subset, e.g. `//div[@id='gainers']//tr/td[2]/text()`. */
    XPATH,
    /** JavaScript snippet run in the embedded JS engine (Rhino). */
    JS
}

/** How the extracted text is displayed. */
enum class ExtractFormat {
    /** Plain text ticker item. */
    TEXT,
    /** `LABEL|VALUE|CHANGE` (or `LABEL VALUE +1.2%`) rendered as label + price + coloured %. */
    QUOTE
}

/** Where the HTTP request gets its credentials from. */
enum class AuthMode {
    /** Plain anonymous request. */
    PUBLIC,
    /** Sends the WebView's cookies for that host, so a logged-in portal keeps working. */
    SESSION
}

/**
 * One tile on a home page: an app, a folder, a live market tile or a web/JS widget.
 * [page] is the 0-based home page the tile lives on.
 */
data class Tile(
    val id: String = UUID.randomUUID().toString(),
    val kind: TileKind = TileKind.APP,
    val label: String = "",
    val packageName: String = "",
    val packages: List<String> = emptyList(),
    val symbols: List<String> = emptyList(),
    val html: String = "",
    /** Optional accent colour (ARGB). 0 means the launcher picks one. */
    val accent: Long = 0L,
    /** Custom icon picked with the system file picker (content:// URI). Empty = app icon. */
    val iconUri: String = "",
    /** How many grid columns the tile occupies. */
    val span: Int = 1,
    /** 0-based home page. */
    val page: Int = 0
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("kind", kind.name)
        put("label", label)
        put("packageName", packageName)
        put("packages", JSONArray(packages))
        put("symbols", JSONArray(symbols))
        put("html", html)
        put("accent", accent)
        put("iconUri", iconUri)
        put("span", span)
        put("page", page)
    }

    companion object {
        fun fromJson(o: JSONObject): Tile = Tile(
            id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
            kind = runCatching { TileKind.valueOf(o.optString("kind")) }.getOrDefault(TileKind.APP),
            label = o.optString("label"),
            packageName = o.optString("packageName"),
            packages = o.optJSONArray("packages")?.toStringList() ?: emptyList(),
            symbols = o.optJSONArray("symbols")?.toStringList() ?: emptyList(),
            html = o.optString("html"),
            accent = o.optLong("accent", 0L),
            iconUri = o.optString("iconUri"),
            span = o.optInt("span", 1).coerceIn(1, 3),
            page = o.optInt("page", 0).coerceIn(0, MAX_PAGES - 1)
        )

        fun app(packageName: String, label: String, page: Int = 0) =
            Tile(kind = TileKind.APP, label = label, packageName = packageName, page = page)

        fun folder(label: String, packages: List<String>, page: Int = 0) =
            Tile(kind = TileKind.FOLDER, label = label, packages = packages, span = 1, page = page)

        fun market(symbols: List<String>, span: Int = 2, page: Int = 0) =
            Tile(kind = TileKind.MARKET, label = "Markets", symbols = symbols, span = span, page = page)

        fun web(label: String, html: String, span: Int = 2, page: Int = 0) =
            Tile(kind = TileKind.WEB, label = label, html = html, span = span, page = page)

        const val MAX_PAGES = 8
    }
}

/**
 * A ticker source: fetch [url], run [expression] according to [mode] and turn the
 * matches into scrolling items.
 */
data class TickerSource(
    val id: String = UUID.randomUUID().toString(),
    /** Optional prefix shown in front of every item ("NIFTY", "NEWS", …). */
    val label: String = "",
    val url: String = "",
    val mode: SourceMode = SourceMode.AUTO,
    val expression: String = "",
    val format: ExtractFormat = ExtractFormat.TEXT,
    val refreshSeconds: Int = 300,
    val auth: AuthMode = AuthMode.PUBLIC,
    /** Extra request headers, one `Name: value` per line (bearer tokens, API keys…). */
    val headers: String = "",
    val maxItems: Int = 8,
    val enabled: Boolean = true,
    /** Opened when the ticker item is clicked. Empty means "do nothing". */
    val actionUrl: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("url", url)
        put("mode", mode.name)
        put("expression", expression)
        put("format", format.name)
        put("refreshSeconds", refreshSeconds)
        put("auth", auth.name)
        put("headers", headers)
        put("maxItems", maxItems)
        put("enabled", enabled)
        put("actionUrl", actionUrl)
    }

    companion object {
        fun fromJson(o: JSONObject): TickerSource = TickerSource(
            id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
            label = o.optString("label"),
            url = o.optString("url"),
            mode = runCatching { SourceMode.valueOf(o.optString("mode")) }
                .getOrDefault(SourceMode.AUTO),
            expression = o.optString("expression"),
            format = runCatching { ExtractFormat.valueOf(o.optString("format")) }
                .getOrDefault(ExtractFormat.TEXT),
            refreshSeconds = o.optInt("refreshSeconds", 300).coerceIn(15, 3600),
            auth = runCatching { AuthMode.valueOf(o.optString("auth")) }
                .getOrDefault(AuthMode.PUBLIC),
            headers = o.optString("headers"),
            maxItems = o.optInt("maxItems", 8).coerceIn(1, 30),
            enabled = o.optBoolean("enabled", true),
            actionUrl = o.optString("actionUrl")
        )
    }
}

/**
 * One bottom-bar slot: a scraped metric (broker P&L, margin, VIX, a custom number…).
 * [prefix] / [suffix] wrap the value ("₹" + value + "" or value + "%").
 */
data class MetricSlot(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "P&L",
    val url: String = "",
    val mode: SourceMode = SourceMode.JS,
    val expression: String = "",
    val refreshSeconds: Int = 60,
    val auth: AuthMode = AuthMode.SESSION,
    val headers: String = "",
    val prefix: String = "",
    val suffix: String = "",
    val enabled: Boolean = true,
    val actionUrl: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("label", label)
        put("url", url)
        put("mode", mode.name)
        put("expression", expression)
        put("refreshSeconds", refreshSeconds)
        put("auth", auth.name)
        put("headers", headers)
        put("prefix", prefix)
        put("suffix", suffix)
        put("enabled", enabled)
        put("actionUrl", actionUrl)
    }

    companion object {
        fun fromJson(o: JSONObject): MetricSlot = MetricSlot(
            id = o.optString("id").ifEmpty { UUID.randomUUID().toString() },
            label = o.optString("label"),
            url = o.optString("url"),
            mode = runCatching { SourceMode.valueOf(o.optString("mode")) }
                .getOrDefault(SourceMode.JS),
            expression = o.optString("expression"),
            refreshSeconds = o.optInt("refreshSeconds", 60).coerceIn(15, 3600),
            auth = runCatching { AuthMode.valueOf(o.optString("auth")) }
                .getOrDefault(AuthMode.SESSION),
            headers = o.optString("headers"),
            prefix = o.optString("prefix"),
            suffix = o.optString("suffix"),
            enabled = o.optBoolean("enabled", true),
            actionUrl = o.optString("actionUrl")
        )
    }
}

/** Bottom bar: live network speed plus user-defined scraped metrics. */
data class BottomBarSettings(
    val enabled: Boolean = true,
    val showNetworkSpeed: Boolean = true,
    val slots: List<MetricSlot> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("enabled", enabled)
        put("showNetworkSpeed", showNetworkSpeed)
        put("slots", JSONArray().apply { slots.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject?): BottomBarSettings {
            if (o == null) return BottomBarSettings()
            val slots = o.optJSONArray("slots")?.let { arr ->
                (0 until arr.length()).mapNotNull { index ->
                    runCatching { MetricSlot.fromJson(arr.getJSONObject(index)) }.getOrNull()
                }
            } ?: emptyList()
            return BottomBarSettings(
                enabled = o.optBoolean("enabled", true),
                showNetworkSpeed = o.optBoolean("showNetworkSpeed", true),
                slots = slots
            )
        }
    }
}

/** Scrolling market/web ticker at the top of the home screen. */
data class BannerSettings(
    val sources: List<TickerSource> = DEFAULT_SOURCES,
    /** Legacy global interval, kept for older configs. Per-source intervals win. */
    val refreshMinutes: Int = 15,
    /** Extra hand-written lines that are always shown in the ticker. */
    val extraLines: List<String> = emptyList(),
    /** Ticker speed in dp per second. */
    val speedDp: Float = 60f,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("sources", JSONArray().apply { sources.forEach { put(it.toJson()) } })
        put("refreshMinutes", refreshMinutes)
        put("extraLines", JSONArray(extraLines))
        put("speedDp", speedDp.toDouble())
        put("enabled", enabled)
    }

    companion object {
        val DEFAULT_SOURCES = listOf(
            TickerSource(
                label = "BBC",
                url = "https://feeds.bbci.co.uk/news/world/rss.xml",
                mode = SourceMode.AUTO,
                refreshSeconds = 900
            ),
            TickerSource(
                label = "VERGE",
                url = "https://www.theverge.com/rss/index.xml",
                mode = SourceMode.AUTO,
                refreshSeconds = 900
            ),
            TickerSource(
                label = "HN",
                url = "https://hnrss.org/frontpage",
                mode = SourceMode.AUTO,
                refreshSeconds = 900
            )
        )

        /** Old configs stored plain feed strings; turn each one into a source. */
        fun fromLegacyFeeds(feeds: List<String>): List<TickerSource> = feeds.map { entry ->
            val trimmed = entry.trim()
            val index = trimmed.indexOf(" :: ")
            val url = if (index > 0) trimmed.substring(0, index).trim() else trimmed
            val selector = if (index > 0) trimmed.substring(index + 4).trim() else ""
            TickerSource(
                url = url,
                mode = if (selector.isEmpty()) SourceMode.AUTO else SourceMode.CSS,
                expression = selector,
                refreshSeconds = 900
            )
        }

        fun fromJson(o: JSONObject?): BannerSettings {
            if (o == null) return BannerSettings()
            val parsed = o.optJSONArray("sources")?.let { arr ->
                (0 until arr.length()).mapNotNull { index ->
                    runCatching { TickerSource.fromJson(arr.getJSONObject(index)) }.getOrNull()
                }
            }
            val legacy = o.optJSONArray("feeds")?.toStringList() ?: emptyList()
            val sources = when {
                !parsed.isNullOrEmpty() -> parsed
                legacy.isNotEmpty() -> fromLegacyFeeds(legacy)
                else -> DEFAULT_SOURCES
            }
            return BannerSettings(
                sources = sources,
                refreshMinutes = o.optInt("refreshMinutes", 15).coerceIn(1, 240),
                extraLines = o.optJSONArray("extraLines")?.toStringList() ?: emptyList(),
                speedDp = o.optDouble("speedDp", 60.0).toFloat().coerceIn(10f, 400f),
                enabled = o.optBoolean("enabled", true)
            )
        }
    }
}

/** One line of the scrolling ticker. */
data class TickerItem(
    val label: String = "",
    val value: String = "",
    val change: Double? = null,
    val href: String? = null
) {
    val text: String
        get() = when {
            value.isNotBlank() -> "$label $value".trim()
            else -> label
        }
}

/** Everything the user can customise; persisted as JSON in SharedPreferences. */
data class LauncherConfig(
    val rows: Int = 2,
    val iconScale: Float = 1f,
    val theme: ThemeMode = ThemeMode.DARK,
    val showLabels: Boolean = true,
    val showClock: Boolean = true,
    /** Show seconds in the status-bar clock (useful around the open/close). */
    val clockSeconds: Boolean = false,
    val banner: BannerSettings = BannerSettings(),
    val bottomBar: BottomBarSettings = BottomBarSettings(),
    val marketRefreshSeconds: Int = 60,
    /** Market session badges in the status bar: NSE, NYSE, LSE, CRYPTO. */
    val sessions: List<String> = DEFAULT_SESSIONS,
    val pages: Int = 1,
    val tiles: List<Tile> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("rows", rows)
        put("iconScale", iconScale.toDouble())
        put("theme", theme.name)
        put("showLabels", showLabels)
        put("showClock", showClock)
        put("clockSeconds", clockSeconds)
        put("banner", banner.toJson())
        put("bottomBar", bottomBar.toJson())
        put("marketRefreshSeconds", marketRefreshSeconds)
        put("sessions", JSONArray(sessions))
        put("pages", pages)
        put("tiles", JSONArray().apply { tiles.forEach { put(it.toJson()) } })
    }

    /** Tiles that belong to [page] (0-based). */
    fun tilesOn(page: Int): List<Tile> = tiles.filter { it.page == page }

    companion object {
        val DEFAULT_SESSIONS = listOf("NSE", "NYSE")

        fun fromJson(o: JSONObject): LauncherConfig {
            val pages = o.optInt("pages", 1).coerceIn(1, Tile.MAX_PAGES)
            val tiles = o.optJSONArray("tiles")?.let { arr ->
                (0 until arr.length()).map { Tile.fromJson(arr.getJSONObject(it)) }
            } ?: emptyList()
            return LauncherConfig(
                rows = o.optInt("rows", 2).coerceIn(1, 6),
                iconScale = o.optDouble("iconScale", 1.0).toFloat().coerceIn(0.6f, 2f),
                theme = runCatching { ThemeMode.valueOf(o.optString("theme")) }
                    .getOrDefault(ThemeMode.DARK),
                showLabels = o.optBoolean("showLabels", true),
                showClock = o.optBoolean("showClock", true),
                clockSeconds = o.optBoolean("clockSeconds", false),
                banner = BannerSettings.fromJson(o.optJSONObject("banner")),
                bottomBar = BottomBarSettings.fromJson(o.optJSONObject("bottomBar")),
                marketRefreshSeconds = o.optInt("marketRefreshSeconds", 60).coerceIn(15, 3600),
                sessions = o.optJSONArray("sessions")?.toStringList() ?: DEFAULT_SESSIONS,
                pages = pages,
                // A tile on a page that no longer exists falls back to page 0.
                tiles = tiles.map { if (it.page < pages) it else it.copy(page = 0) }
            )
        }
    }
}

internal fun JSONArray.toStringList(): List<String> =
    (0 until length()).mapNotNull { idx -> optString(idx).takeIf { it.isNotBlank() } }
