package com.tilelauncher.tv

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tilelauncher.tv.data.AppsRepository
import com.tilelauncher.tv.data.Backup
import com.tilelauncher.tv.data.ConfigStore
import com.tilelauncher.tv.data.HttpClient
import com.tilelauncher.tv.data.LauncherConfig
import com.tilelauncher.tv.data.MarketSource
import com.tilelauncher.tv.data.Quote
import com.tilelauncher.tv.data.ScrapeEngine
import com.tilelauncher.tv.data.ScrapeOutcome
import com.tilelauncher.tv.data.SlotValue
import com.tilelauncher.tv.data.TickerItem
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import com.tilelauncher.tv.data.WidgetImport
import com.tilelauncher.tv.ui.WidgetTemplates
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import java.io.File
import java.util.Locale

/**
 * Holds the live launcher state (layout config, installed apps, ticker items, quotes,
 * bottom-bar metrics) and runs the refresh loops.
 *
 * Every loop is fault tolerant: a source that fails keeps its last value, and the loops
 * never throw into the UI.
 */
class LauncherState(context: Context) {

    val store = ConfigStore(context)
    val apps = AppsRepository(context)
    val scrape = ScrapeEngine(context)
    private val market = MarketSource()
    private val appContext = context
    private val http = HttpClient()

    var installedApps by mutableStateOf<List<AppsRepository.AppEntry>>(emptyList())
        private set
    var quotes by mutableStateOf<Map<String, Quote>>(emptyMap())
        private set
    var tickerItems by mutableStateOf<List<TickerItem>>(emptyList())
        private set
    var tickerIssues by mutableStateOf<List<String>>(emptyList())
        private set
    var slotValues by mutableStateOf<Map<String, SlotValue>>(emptyMap())
        private set
    var lastNewsUpdate by mutableStateOf(0L)
        private set
    var lastMarketUpdate by mutableStateOf(0L)
        private set

    /** Bumped by the status bar's refresh chip; the loops restart and fetch immediately. */
    var refreshSignal by mutableStateOf(0)
        private set

    private val tickerOutcomes = HashMap<String, ScrapeOutcome>()

    fun requestRefresh() {
        scrape.invalidate()
        tickerOutcomes.clear()
        refreshSignal++
    }

    fun launch(packageName: String) {
        apps.launch(packageName)
    }

    fun openUrl(url: String) {
        if (url.isBlank()) return
        runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /** First run: fill the first page with real apps plus a market tile and a clock widget. */
    suspend fun seedIfEmpty() {
        installedApps = apps.loadAppsAsync()
        val config = store.state.value
        slotValues = config.bottomBar.slots.mapNotNull { slot ->
            scrape.cachedSlot(slot.id)?.let { slot.id to it }
        }.toMap()
        if (config.tiles.isNotEmpty()) {
            rebuildTicker()
            return
        }
        val seeded = installedApps.take(9).map { Tile.app(it.packageName, it.label) } +
            Tile.market(listOf("BTC", "ETH")) +
            Tile.web("Clock", WidgetTemplates.load(appContext, "Clock"), span = 2)
        store.update { it.copy(tiles = seeded) }
    }

    suspend fun refreshApps() {
        installedApps = apps.loadAppsAsync()
    }

    // ------------------------------------------------------------------ ticker

    suspend fun tickerLoop() {
        val lastRun = HashMap<String, Long>()
        while (true) {
            val banner = store.state.value.banner
            val now = System.currentTimeMillis()
            val due = banner.sources.filter { source ->
                source.enabled && source.url.isNotBlank() &&
                    now - (lastRun[source.id] ?: 0L) >= source.refreshSeconds * 1000L
            }
            if (due.isNotEmpty()) {
                val results = coroutineScope {
                    due.map { source -> async { source.id to scrape.items(source) } }.awaitAll()
                }
                results.forEach { (id, outcome) ->
                    tickerOutcomes[id] = outcome
                    lastRun[id] = System.currentTimeMillis()
                }
                tickerIssues = results.mapNotNull { (id, outcome) ->
                    val label = banner.sources.firstOrNull { it.id == id }?.label.orEmpty()
                    outcome.error?.let { error -> "${label.ifBlank { "source" }}: $error" }
                }
                rebuildTicker()
                if (results.any { it.second.items.isNotEmpty() }) {
                    lastNewsUpdate = System.currentTimeMillis()
                }
            }
            delay(5_000)
        }
    }

    private fun rebuildTicker() {
        val banner = store.state.value.banner
        val items = ArrayList<TickerItem>()
        banner.extraLines.forEach { line -> items += TickerItem(label = line) }
        banner.sources.filter { it.enabled }.forEach { source ->
            val outcome = tickerOutcomes[source.id] ?: return@forEach
            outcome.items.forEach { item ->
                val prefix = if (source.label.isBlank()) "" else "${source.label} · "
                items += TickerItem(
                    label = prefix + item.label,
                    value = item.value,
                    change = item.change,
                    href = item.href ?: source.actionUrl.takeIf { it.isNotBlank() }
                )
            }
        }
        // Live quotes ride along in the same ticker, as they always did.
        quotes.values.sortedBy { it.symbol }.forEach { quote ->
            if (quote.error != null) {
                items += TickerItem(label = quote.symbol, value = "—")
            } else {
                items += TickerItem(
                    label = quote.symbol,
                    value = formatQuotePrice(quote.price),
                    change = quote.changePct
                )
            }
        }
        tickerItems = items
    }

    private fun formatQuotePrice(value: Double): String = when {
        value >= 1000 -> String.format(Locale.US, "%,.0f", value)
        value >= 10 -> String.format(Locale.US, "%,.2f", value)
        value >= 1 -> String.format(Locale.US, "%.2f", value)
        else -> String.format(Locale.US, "%.4f", value)
    }

    // ----------------------------------------------------------------- markets

    suspend fun marketLoop() {
        while (true) {
            val config = store.state.value
            val symbols = config.tiles
                .filter { it.kind == TileKind.MARKET }
                .flatMap { it.symbols }
                .distinct()
            if (symbols.isNotEmpty()) {
                val fetched = runCatching { market.fetch(symbols) }.getOrDefault(emptyMap())
                if (fetched.isNotEmpty()) {
                    quotes = fetched
                    lastMarketUpdate = System.currentTimeMillis()
                    rebuildTicker()
                }
            }
            delay(config.marketRefreshSeconds.coerceAtLeast(15) * 1000L)
        }
    }

    // ------------------------------------------------------------- bottom bar

    suspend fun slotLoop() {
        val lastRun = HashMap<String, Long>()
        while (true) {
            val slots = store.state.value.bottomBar.slots.filter {
                it.enabled && it.url.isNotBlank()
            }
            val now = System.currentTimeMillis()
            val due = slots.filter { slot ->
                now - (lastRun[slot.id] ?: 0L) >= slot.refreshSeconds * 1000L
            }
            if (due.isNotEmpty()) {
                val results = coroutineScope {
                    due.map { slot -> async { slot.id to scrape.slot(slot) } }.awaitAll()
                }
                slotValues = slotValues + results
                due.forEach { lastRun[it.id] = System.currentTimeMillis() }
            }
            delay(3_000)
        }
    }

    // ----------------------------------------------------------- import/export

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

    fun exportBackup(): File = Backup.exportToFile(appContext, store.state.value)

    suspend fun downloadBackup(url: String): LauncherConfig? = runCatching {
        Backup.parse(http.get(url.trim()))
    }.getOrNull()

    fun applyConfig(config: LauncherConfig) {
        store.save(config)
        slotValues = config.bottomBar.slots.mapNotNull { slot ->
            scrape.cachedSlot(slot.id)?.let { slot.id to it }
        }.toMap()
        rebuildTicker()
    }

    fun marketSymbols(): List<String> = store.state.value.tiles
        .filter { it.kind == TileKind.MARKET }
        .flatMap { it.symbols }
        .distinct()
}
