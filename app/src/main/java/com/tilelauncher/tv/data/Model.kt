package com.tilelauncher.tv.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class TileKind { APP, FOLDER, MARKET, WEB }

enum class ThemeMode { DARK, MIDNIGHT, LIGHT }

/** One tile on the home grid: an app, a folder, a live market tile or a web/JS widget. */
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
    /** How many grid columns the tile occupies. */
    val span: Int = 1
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
        put("span", span)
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
            span = o.optInt("span", 1).coerceIn(1, 3)
        )

        fun app(packageName: String, label: String) =
            Tile(kind = TileKind.APP, label = label, packageName = packageName)

        fun folder(label: String, packages: List<String>) =
            Tile(kind = TileKind.FOLDER, label = label, packages = packages, span = 1)

        fun market(symbols: List<String>, span: Int = 2) =
            Tile(kind = TileKind.MARKET, label = "Markets", symbols = symbols, span = span)

        fun web(label: String, html: String, span: Int = 2) =
            Tile(kind = TileKind.WEB, label = label, html = html, span = span)
    }
}

/** Scrolling headline ticker at the top of the home screen. */
data class BannerSettings(
    val feeds: List<String> = DEFAULT_FEEDS,
    val refreshMinutes: Int = 15,
    /** Extra hand-written lines that are always shown in the ticker. */
    val extraLines: List<String> = emptyList(),
    /** Ticker speed in dp per second. */
    val speedDp: Float = 60f,
    val enabled: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("feeds", JSONArray(feeds))
        put("refreshMinutes", refreshMinutes)
        put("extraLines", JSONArray(extraLines))
        put("speedDp", speedDp.toDouble())
        put("enabled", enabled)
    }

    companion object {
        val DEFAULT_FEEDS = listOf(
            "https://feeds.bbci.co.uk/news/world/rss.xml",
            "https://www.theverge.com/rss/index.xml",
            "https://hnrss.org/frontpage"
        )

        fun fromJson(o: JSONObject?): BannerSettings {
            if (o == null) return BannerSettings()
            return BannerSettings(
                feeds = o.optJSONArray("feeds")?.toStringList() ?: DEFAULT_FEEDS,
                refreshMinutes = o.optInt("refreshMinutes", 15).coerceIn(1, 240),
                extraLines = o.optJSONArray("extraLines")?.toStringList() ?: emptyList(),
                speedDp = o.optDouble("speedDp", 60.0).toFloat().coerceIn(10f, 400f),
                enabled = o.optBoolean("enabled", true)
            )
        }
    }
}

/** Everything the user can customise; persisted as JSON in SharedPreferences. */
data class LauncherConfig(
    val rows: Int = 2,
    val iconScale: Float = 1f,
    val theme: ThemeMode = ThemeMode.DARK,
    val showLabels: Boolean = true,
    val showClock: Boolean = true,
    val banner: BannerSettings = BannerSettings(),
    val marketRefreshSeconds: Int = 60,
    val tiles: List<Tile> = emptyList()
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("rows", rows)
        put("iconScale", iconScale.toDouble())
        put("theme", theme.name)
        put("showLabels", showLabels)
        put("showClock", showClock)
        put("banner", banner.toJson())
        put("marketRefreshSeconds", marketRefreshSeconds)
        put("tiles", JSONArray().apply { tiles.forEach { put(it.toJson()) } })
    }

    companion object {
        fun fromJson(o: JSONObject): LauncherConfig = LauncherConfig(
            rows = o.optInt("rows", 2).coerceIn(1, 6),
            iconScale = o.optDouble("iconScale", 1.0).toFloat().coerceIn(0.6f, 2f),
            theme = runCatching { ThemeMode.valueOf(o.optString("theme")) }.getOrDefault(ThemeMode.DARK),
            showLabels = o.optBoolean("showLabels", true),
            showClock = o.optBoolean("showClock", true),
            banner = BannerSettings.fromJson(o.optJSONObject("banner")),
            marketRefreshSeconds = o.optInt("marketRefreshSeconds", 60).coerceIn(15, 3600),
            tiles = o.optJSONArray("tiles")?.let { arr ->
                (0 until arr.length()).map { Tile.fromJson(arr.getJSONObject(it)) }
            } ?: emptyList()
        )
    }
}

internal fun JSONArray.toStringList(): List<String> =
    (0 until length()).mapNotNull { idx -> optString(idx).takeIf { it.isNotBlank() } }
