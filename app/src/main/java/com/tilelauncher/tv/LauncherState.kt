package com.tilelauncher.tv

import android.content.Context
import com.tilelauncher.tv.data.AppsRepository
import com.tilelauncher.tv.data.ConfigStore
import com.tilelauncher.tv.data.Headline
import com.tilelauncher.tv.data.MarketSource
import com.tilelauncher.tv.data.NewsSource
import com.tilelauncher.tv.data.Quote
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import com.tilelauncher.tv.data.WidgetImport
import com.tilelauncher.tv.ui.WidgetTemplates
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * Holds the live launcher state (layout config, installed apps, headlines, quotes)
 * and runs the background refresh loops for the banner and market tiles.
 */
class LauncherState(context: Context) {

    val store = ConfigStore(context)
    val apps = AppsRepository(context)
    private val news = NewsSource()
    private val market = MarketSource()
    private val appContext = context

    var installedApps by mutableStateOf<List<AppsRepository.AppEntry>>(emptyList())
        private set
    var headlines by mutableStateOf<List<Headline>>(emptyList())
        private set
    var quotes by mutableStateOf<Map<String, Quote>>(emptyMap())
        private set
    var lastNewsUpdate by mutableStateOf(0L)
        private set

    fun launch(packageName: String) {
        apps.launch(packageName)
    }

    /** First run: fill the grid with real apps plus a market tile and a clock widget. */
    suspend fun seedIfEmpty() {
        installedApps = apps.loadAppsAsync()
        if (store.state.value.tiles.isNotEmpty()) return
        val seeded = installedApps.take(9).map { Tile.app(it.packageName, it.label) } +
            Tile.market(listOf("BTC", "ETH")) +
            Tile.web("Clock", WidgetTemplates.load(appContext, "Clock"), span = 2)
        store.update { it.copy(tiles = seeded) }
    }

    suspend fun refreshApps() {
        installedApps = apps.loadAppsAsync()
    }

    suspend fun newsLoop() {
        while (true) {
            val banner = store.state.value.banner
            if (banner.feeds.isNotEmpty()) {
                val fetched = runCatching { news.fetch(banner.feeds) }.getOrDefault(emptyList())
                if (fetched.isNotEmpty()) {
                    headlines = fetched
                    lastNewsUpdate = System.currentTimeMillis()
                }
            }
            delay(banner.refreshMinutes.coerceAtLeast(1) * 60_000L)
        }
    }

    suspend fun marketLoop() {
        while (true) {
            val config = store.state.value
            val symbols = config.tiles
                .filter { it.kind == TileKind.MARKET }
                .flatMap { it.symbols }
                .distinct()
            if (symbols.isNotEmpty()) {
                val fetched = runCatching { market.fetch(symbols) }.getOrDefault(emptyMap())
                if (fetched.isNotEmpty()) quotes = fetched
            }
            delay(config.marketRefreshSeconds.coerceAtLeast(15) * 1000L)
        }
    }

    /** Pulls a hosted widget pack (`widgets.json`) and adds/updates those web widgets. */
    suspend fun importWidgets(url: String): Int = runCatching {
        val imported = WidgetImport.fetch(url.trim())
        if (imported.isEmpty()) return 0
        store.update { config ->
            val kept = config.tiles.filterNot { existing ->
                existing.kind == TileKind.WEB && imported.any { it.label == existing.label }
            }
            config.copy(tiles = kept + imported)
        }
        imported.size
    }.getOrDefault(0)

    suspend fun refreshNewsOnce() {
        val banner = store.state.value.banner
        if (banner.feeds.isEmpty()) return
        val fetched = runCatching { news.fetch(banner.feeds) }.getOrDefault(emptyList())
        if (fetched.isNotEmpty()) {
            headlines = fetched
            lastNewsUpdate = System.currentTimeMillis()
        }
    }

    fun marketSymbols(): List<String> = store.state.value.tiles
        .filter { it.kind == TileKind.MARKET }
        .flatMap { it.symbols }
        .distinct()
}
