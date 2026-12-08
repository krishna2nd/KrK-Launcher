package com.tilelauncher.tv.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.Backup
import com.tilelauncher.tv.data.LauncherConfig
import com.tilelauncher.tv.data.MarketSession
import com.tilelauncher.tv.data.ThemeMode
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

private sealed interface PickerRequest {
    data object AddApp : PickerRequest
    data object NewFolder : PickerRequest
}

private val tabs = listOf(
    "Layout",
    "Pages",
    "Tiles",
    "Banner",
    "Bottom bar",
    "Widgets",
    "Backup"
)

/**
 * Launcher & widget settings hub.
 *
 * Layout · Pages · Tiles · Banner (ticker sources) · Bottom bar (slots) · Widgets · Backup.
 * Every tab works with the remote alone; the mouse and a hardware keyboard work too.
 */
@Composable
fun CustomizeOverlay(
    state: LauncherState,
    initialTab: Int,
    initialEditTileId: String?,
    currentPage: Int,
    onClose: () -> Unit
) {
    val config by state.store.state.collectAsState()
    val colors = LocalLauncherColors.current
    var tab by remember { mutableStateOf(initialTab.coerceIn(0, tabs.lastIndex)) }
    var editing by remember { mutableStateOf<Tile?>(null) }
    var picker by remember { mutableStateOf<PickerRequest?>(null) }
    var loginUrl by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(initialEditTileId) {
        if (initialEditTileId != null) {
            state.store.state.value.tiles.firstOrNull { it.id == initialEditTileId }
                ?.let { editing = it }
        }
    }

    fun commit(updated: LauncherConfig) = state.store.save(updated)

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxHeight(0.94f)
                .fillMaxWidth(0.94f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Settings", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(14.dp))
                Text(
                    "${config.tiles.size} tiles · ${config.pages} page(s) · " +
                        "${config.banner.sources.size} ticker sources",
                    color = colors.textMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "MENU / C opens this · Back closes",
                    color = colors.textMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.width(12.dp))
                TvButton("Close", onClose)
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                tabs.forEachIndexed { index, name ->
                    TvButton(name, { tab = index }, primary = tab == index)
                }
            }
            Spacer(Modifier.height(8.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when (tab) {
                    CustomizeTab.LAYOUT -> LayoutTab(config, ::commit)
                    CustomizeTab.PAGES -> PagesTab(config, currentPage, ::commit)
                    CustomizeTab.TILES -> TilesTab(
                        config = config,
                        currentPage = currentPage,
                        onEdit = { editing = it },
                        onAddApp = { picker = PickerRequest.AddApp },
                        onAddFolder = { picker = PickerRequest.NewFolder },
                        onAddMarket = {
                            commit(
                                config.copy(
                                    tiles = config.tiles + Tile.market(
                                        listOf("BTC", "ETH"),
                                        page = currentPage
                                    )
                                )
                            )
                        },
                        onAddWeb = {
                            commit(
                                config.copy(
                                    tiles = config.tiles + Tile.web(
                                        "New widget",
                                        "",
                                        span = 2,
                                        page = currentPage
                                    )
                                )
                            )
                        },
                        onChange = ::commit
                    )
                    CustomizeTab.BANNER -> BannerTab(
                        config = config,
                        state = state,
                        onChange = ::commit,
                        onLogin = { loginUrl = it }
                    )
                    CustomizeTab.BOTTOM -> BottomBarTab(
                        config = config,
                        state = state,
                        onChange = ::commit,
                        onLogin = { loginUrl = it }
                    )
                    CustomizeTab.WIDGETS -> WidgetsTab(
                        state = state,
                        currentPage = currentPage,
                        onAdd = { tile -> commit(config.copy(tiles = config.tiles + tile)) }
                    )
                    else -> BackupTab(state = state, config = config)
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    editing?.let { tile ->
        TileEditorOverlay(
            tile = tile,
            state = state,
            onSave = { updated ->
                commit(
                    config.copy(tiles = config.tiles.map { if (it.id == updated.id) updated else it })
                )
                editing = null
            },
            onCancel = { editing = null }
        )
    }

    loginUrl?.let { url ->
        SessionLoginOverlay(url = url, onClose = { loginUrl = null })
    }

    when (picker) {
        null -> Unit
        PickerRequest.AddApp -> AppPickerOverlay(
            state = state,
            title = "Add app to page ${currentPage + 1}",
            multiSelect = false,
            onCancel = { picker = null },
            onConfirm = { chosen ->
                val tiles = chosen.map { pkg ->
                    Tile.app(pkg, state.apps.labelOf(pkg), page = currentPage)
                }
                commit(config.copy(tiles = config.tiles + tiles))
                picker = null
            }
        )
        PickerRequest.NewFolder -> AppPickerOverlay(
            state = state,
            title = "Pick apps for the new folder",
            multiSelect = true,
            onCancel = { picker = null },
            onConfirm = { chosen ->
                val folder = Tile.folder("Folder", chosen, page = currentPage)
                commit(config.copy(tiles = config.tiles + folder))
                picker = null
            }
        )
    }
}

@Composable
private fun LayoutTab(config: LauncherConfig, onChange: (LauncherConfig) -> Unit) {
    val colors = LocalLauncherColors.current

    SectionLabel("Home grid")
    StepperRow(
        label = "Rows visible",
        value = "${config.rows}",
        onMinus = { onChange(config.copy(rows = (config.rows - 1).coerceAtLeast(1))) },
        onPlus = { onChange(config.copy(rows = (config.rows + 1).coerceAtMost(6))) },
        minusEnabled = config.rows > 1,
        plusEnabled = config.rows < 6,
        note = "1–6 rows; tiles beyond the visible rows scroll"
    )
    StepperRow(
        label = "Icon size",
        value = "${(config.iconScale * 100).roundToInt()}%",
        onMinus = {
            onChange(config.copy(iconScale = (config.iconScale - 0.1f).coerceAtLeast(0.6f)))
        },
        onPlus = {
            onChange(config.copy(iconScale = (config.iconScale + 0.1f).coerceAtMost(2f)))
        },
        minusEnabled = config.iconScale > 0.61f,
        plusEnabled = config.iconScale < 1.99f,
        note = "Bigger icons mean fewer columns — the grid reflows automatically"
    )

    SectionLabel("Appearance")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("Theme", color = colors.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        ThemeMode.values().forEach { mode ->
            TvButton(
                text = when (mode) {
                    ThemeMode.DARK -> "Dark"
                    ThemeMode.MIDNIGHT -> "Midnight"
                    ThemeMode.LIGHT -> "Light"
                },
                onClick = { onChange(config.copy(theme = mode)) },
                primary = config.theme == mode
            )
        }
    }
    ToggleRow(
        "Show app labels",
        config.showLabels,
        { onChange(config.copy(showLabels = !config.showLabels)) }
    )
    ToggleRow(
        "Show clock",
        config.showClock,
        { onChange(config.copy(showClock = !config.showClock)) }
    )
    ToggleRow(
        "Clock with seconds",
        config.clockSeconds,
        { onChange(config.copy(clockSeconds = !config.clockSeconds)) },
        note = "Useful in the minute before the open and after the close"
    )

    SectionLabel("Status bar market sessions")
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Badges", color = colors.text, fontSize = 16.sp, modifier = Modifier.weight(1f))
        MarketSession.keys.forEach { key ->
            val on = config.sessions.contains(key)
            TvButton(key, {
                onChange(
                    config.copy(
                        sessions = if (on) config.sessions - key else config.sessions + key
                    )
                )
            }, primary = on)
        }
    }

    SectionLabel("Live data")
    StepperRow(
        label = "Market tile refresh",
        value = "${config.marketRefreshSeconds}s",
        onMinus = {
            onChange(
                config.copy(
                    marketRefreshSeconds = (config.marketRefreshSeconds - 15).coerceAtLeast(15)
                )
            )
        },
        onPlus = {
            onChange(
                config.copy(
                    marketRefreshSeconds = (config.marketRefreshSeconds + 15).coerceAtMost(600)
                )
            )
        },
        minusEnabled = config.marketRefreshSeconds > 15,
        plusEnabled = config.marketRefreshSeconds < 600
    )
}

@Composable
private fun PagesTab(config: LauncherConfig, currentPage: Int, onChange: (LauncherConfig) -> Unit) {
    val colors = LocalLauncherColors.current

    SectionLabel("Home pages")
    StepperRow(
        label = "Pages",
        value = "${config.pages}",
        onMinus = {
            val target = (config.pages - 1).coerceAtLeast(1)
            onChange(
                config.copy(
                    pages = target,
                    tiles = config.tiles.map { if (it.page >= target) it.copy(page = 0) else it }
                )
            )
        },
        onPlus = { onChange(config.copy(pages = (config.pages + 1).coerceAtMost(Tile.MAX_PAGES))) },
        minusEnabled = config.pages > 1,
        plusEnabled = config.pages < Tile.MAX_PAGES,
        note = "Switch pages on the home screen with the page chips, Page Up/Down or the " +
            "remote's channel keys"
    )

    SectionLabel("What is on each page")
    repeat(config.pages) { pageIndex ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Page ${pageIndex + 1}",
                color = colors.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            Spacer(Modifier.width(10.dp))
            Text(
                "${config.tilesOn(pageIndex).size} tiles",
                color = colors.textMuted,
                fontSize = 12.sp
            )
            if (pageIndex == currentPage) {
                Spacer(Modifier.width(10.dp))
                Text("current", color = colors.accentAlt, fontSize = 11.sp)
            }
        }
        val pageTiles = config.tilesOn(pageIndex)
        if (pageTiles.isEmpty()) {
            Text(
                "  (empty)",
                color = colors.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 12.dp, bottom = 4.dp)
            )
        }
        pageTiles.forEach { tile ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 2.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TvButton("← P${pageIndex}", {
                    onChange(
                        config.copy(
                            tiles = config.tiles.map {
                                if (it.id == tile.id) {
                                    it.copy(page = (it.page - 1).coerceAtLeast(0))
                                } else {
                                    it
                                }
                            }
                        )
                    )
                }, enabled = pageIndex > 0)
                Text(
                    tile.label.ifBlank { tile.packageName.ifBlank { "Web widget" } },
                    color = colors.text,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                TvButton("P${pageIndex + 2} →", {
                    onChange(
                        config.copy(
                            tiles = config.tiles.map {
                                if (it.id == tile.id) {
                                    it.copy(page = (it.page + 1).coerceAtMost(config.pages - 1))
                                } else {
                                    it
                                }
                            }
                        )
                    )
                }, enabled = pageIndex < config.pages - 1)
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun TilesTab(
    config: LauncherConfig,
    currentPage: Int,
    onEdit: (Tile) -> Unit,
    onAddApp: () -> Unit,
    onAddFolder: () -> Unit,
    onAddMarket: () -> Unit,
    onAddWeb: () -> Unit,
    onChange: (LauncherConfig) -> Unit
) {
    val colors = LocalLauncherColors.current

    fun move(index: Int, delta: Int) {
        val target = index + delta
        if (target !in config.tiles.indices) return
        val list = config.tiles.toMutableList()
        val item = list.removeAt(index)
        list.add(target, item)
        onChange(config.copy(tiles = list))
    }

    SectionLabel("Add tiles to page ${currentPage + 1}")
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.padding(bottom = 6.dp)
    ) {
        TvButton("+ App", onAddApp, primary = true)
        TvButton("+ Folder", onAddFolder, primary = true)
        TvButton("+ Market", onAddMarket, primary = true)
        TvButton("+ Web widget", onAddWeb, primary = true)
    }
    Text(
        "A tile's page and width are set in its editor. Tiles are shown in this order.",
        color = colors.textMuted,
        fontSize = 11.sp
    )

    SectionLabel("Your tiles (order = home order)")
    if (config.tiles.isEmpty()) {
        Text("No tiles yet", color = colors.textMuted, fontSize = 13.sp)
    }
    config.tiles.forEachIndexed { index, tile ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "${index + 1}",
                color = colors.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.width(22.dp)
            )
            Column(Modifier.weight(1f)) {
                Text(
                    tile.label.ifBlank { tile.packageName.ifBlank { "Web widget" } },
                    color = colors.text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    tileSubtitle(tile),
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TvButton("◀", { move(index, -1) }, enabled = index > 0)
            TvButton("▶", { move(index, 1) }, enabled = index < config.tiles.lastIndex)
            TvButton("Edit", { onEdit(tile) })
            TvButton("✕", {
                onChange(config.copy(tiles = config.tiles.filterNot { it.id == tile.id }))
            })
        }
    }
}

private fun tileSubtitle(tile: Tile): String = when (tile.kind) {
    TileKind.APP -> "app · ${tile.packageName}"
    TileKind.FOLDER -> "folder · ${tile.packages.size} apps"
    TileKind.MARKET -> "market · ${tile.symbols.joinToString(", ")}"
    TileKind.WEB -> "web widget · ${tile.span} col · page ${tile.page + 1} · ${tile.html.length} chars"
}.let { text -> if (tile.kind == TileKind.WEB) text else "$text · page ${tile.page + 1}" }

@Composable
private fun BannerTab(
    config: LauncherConfig,
    state: LauncherState,
    onChange: (LauncherConfig) -> Unit,
    onLogin: (String) -> Unit
) {
    val colors = LocalLauncherColors.current
    var extraText by remember { mutableStateOf(config.banner.extraLines.joinToString("\n")) }

    SectionLabel("Moving banner")
    ToggleRow(
        "Show news banner",
        config.banner.enabled,
        { onChange(config.copy(banner = config.banner.copy(enabled = !config.banner.enabled))) }
    )
    StepperRow(
        label = "Scroll speed",
        value = "${config.banner.speedDp.roundToInt()} dp/s",
        onMinus = {
            onChange(
                config.copy(
                    banner = config.banner.copy(
                        speedDp = (config.banner.speedDp - 10f).coerceAtLeast(10f)
                    )
                )
            )
        },
        onPlus = {
            onChange(
                config.copy(
                    banner = config.banner.copy(
                        speedDp = (config.banner.speedDp + 10f).coerceAtMost(400f)
                    )
                )
            )
        }
    )

    SectionLabel("Ticker sources")
    Text(
        "RSS/Atom, JSON, any web page, a CSS selector, an XPath expression or a JavaScript " +
            "snippet. Each source has its own refresh interval and can use a signed-in session.",
        color = colors.textMuted,
        fontSize = 11.sp,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    TickerSourceList(
        sources = config.banner.sources,
        onChange = { updated -> onChange(config.copy(banner = config.banner.copy(sources = updated))) },
        state = state,
        onLogin = onLogin
    )

    SectionLabel("Pinned ticker lines")
    TvTextField(
        label = "Always shown first, one per line",
        value = extraText,
        onValueChange = { text ->
            extraText = text
            onChange(
                config.copy(
                    banner = config.banner.copy(
                        extraLines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    )
                )
            )
        },
        singleLine = false,
        minLines = 3
    )

    state.tickerIssues.takeIf { it.isNotEmpty() }?.let { issues ->
        Text(
            issues.joinToString("\n"),
            color = colors.down,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun BottomBarTab(
    config: LauncherConfig,
    state: LauncherState,
    onChange: (LauncherConfig) -> Unit,
    onLogin: (String) -> Unit
) {
    val colors = LocalLauncherColors.current

    SectionLabel("Bottom bar")
    ToggleRow(
        "Show bottom bar",
        config.bottomBar.enabled,
        { onChange(config.copy(bottomBar = config.bottomBar.copy(enabled = !config.bottomBar.enabled))) }
    )
    ToggleRow(
        "Live network speed",
        config.bottomBar.showNetworkSpeed,
        {
            onChange(
                config.copy(
                    bottomBar = config.bottomBar.copy(
                        showNetworkSpeed = !config.bottomBar.showNetworkSpeed
                    )
                )
            )
        },
        note = "Download/upload rate from TrafficStats, no permission needed"
    )

    SectionLabel("Metric slots")
    Text(
        "Each slot is scraped on its own schedule. When a fetch fails the last good value stays " +
            "on screen with a stale marker, so a login timeout never blanks the bar.",
        color = colors.textMuted,
        fontSize = 11.sp,
        modifier = Modifier.padding(bottom = 6.dp)
    )
    SlotList(
        slots = config.bottomBar.slots,
        onChange = { updated ->
            onChange(config.copy(bottomBar = config.bottomBar.copy(slots = updated)))
        },
        state = state,
        onLogin = onLogin
    )
    Text(
        "Values: " + config.bottomBar.slots.joinToString(" · ") { slot ->
            val value = state.slotValues[slot.id]
            "${slot.label}=${value?.text ?: "—"}${if (value?.stale == true) " (stale)" else ""}"
        },
        color = colors.textMuted,
        fontSize = 11.sp,
        modifier = Modifier.padding(top = 8.dp)
    )
}

@Composable
private fun WidgetsTab(state: LauncherState, currentPage: Int, onAdd: (Tile) -> Unit) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var scrapeUrl by remember { mutableStateOf(WidgetTemplates.DEFAULT_SCRAPE_URL) }
    var scrapeSelector by remember { mutableStateOf(WidgetTemplates.DEFAULT_SCRAPE_SELECTOR) }
    var chartProvider by remember { mutableStateOf("TradingView") }
    var chartSymbol by remember { mutableStateOf(WidgetTemplates.DEFAULT_CHART_SYMBOL) }
    var chartInterval by remember { mutableStateOf(WidgetTemplates.DEFAULT_CHART_INTERVAL) }
    var chartStyle by remember { mutableStateOf("1") }

    SectionLabel("Web / JS widget templates")
    Text(
        "Widgets are plain HTML + JavaScript in a WebView tile. Start from a template, then " +
            "open the tile's editor (MENU on the tile) to change the scrape script, the HTML " +
            "template and to run the test runner.",
        color = colors.textMuted,
        fontSize = 12.sp
    )
    Spacer(Modifier.height(10.dp))
    WidgetTemplates.all.chunked(5).forEach { chunk ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(bottom = 8.dp)
        ) {
            chunk.forEach { (name, _) ->
                TvButton("+ $name", {
                    onAdd(
                        Tile.web(
                            name,
                            WidgetTemplates.load(context, name),
                            span = if (name == "Chart") 3 else 2,
                            page = currentPage
                        )
                    )
                })
            }
        }
    }

    SectionLabel("Scrape a web page")
    Text(
        "Point at any page and give a CSS selector for one item. The widget fetches the page " +
            "through the launcher (so no CORS problems), keeps every match and renders it with " +
            "the template styling.",
        color = colors.textMuted,
        fontSize = 12.sp
    )
    Spacer(Modifier.height(8.dp))
    TvTextField(label = "Page URL", value = scrapeUrl, onValueChange = { scrapeUrl = it })
    Spacer(Modifier.height(6.dp))
    TvTextField(
        label = "CSS selector for one item (e.g. .titleline > a)",
        value = scrapeSelector,
        onValueChange = { scrapeSelector = it },
        monospace = true
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TvButton(
            text = "Create scraper widget",
            onClick = {
                onAdd(
                    Tile.web(
                        "Scraper",
                        WidgetTemplates.scraper(scrapeUrl, scrapeSelector),
                        span = 2,
                        page = currentPage
                    )
                )
            },
            primary = true,
            enabled = scrapeUrl.isNotBlank() && scrapeSelector.isNotBlank()
        )
        TvButton("+ Scraper template", {
            onAdd(
                Tile.web(
                    "Scraper",
                    WidgetTemplates.scraper(
                        WidgetTemplates.DEFAULT_SCRAPE_URL,
                        WidgetTemplates.DEFAULT_SCRAPE_SELECTOR
                    ),
                    span = 2,
                    page = currentPage
                )
            )
        })
    }

    SectionLabel("Trading charts")
    Text(
        "A live chart in a tile: TradingView's public Advanced Chart embed (free, no account or " +
            "key) or the GoCharting terminal. Open the tile to pan, zoom and add indicators.",
        color = colors.textMuted,
        fontSize = 12.sp
    )
    Spacer(Modifier.height(8.dp))
    ChartControls(
        provider = chartProvider,
        onProviderChange = { chartProvider = it },
        symbol = chartSymbol,
        onSymbolChange = { chartSymbol = it },
        interval = chartInterval,
        onIntervalChange = { chartInterval = it },
        style = chartStyle,
        onStyleChange = { chartStyle = it }
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TvButton(
            text = "Create chart tile",
            onClick = {
                onAdd(
                    Tile.web(
                        "Chart",
                        WidgetTemplates.chart(chartProvider, chartSymbol, chartInterval, chartStyle),
                        span = 3,
                        page = currentPage
                    )
                )
            },
            primary = true,
            enabled = chartSymbol.isNotBlank()
        )
        TvButton("+ BTC/USD", {
            onAdd(
                Tile.web(
                    "BTC/USD",
                    WidgetTemplates.chart(chartProvider, "BINANCE:BTCUSDT", chartInterval, chartStyle),
                    span = 3,
                    page = currentPage
                )
            )
        })
        TvButton("+ S&P 500", {
            onAdd(
                Tile.web(
                    "S&P 500",
                    WidgetTemplates.chart(chartProvider, "SP:SPX", chartInterval, chartStyle),
                    span = 3,
                    page = currentPage
                )
            )
        })
        TvButton("+ NIFTY 50", {
            onAdd(
                Tile.web(
                    "NIFTY 50",
                    WidgetTemplates.chart(chartProvider, "NSE:NIFTY", chartInterval, chartStyle),
                    span = 3,
                    page = currentPage
                )
            )
        })
    }

    SectionLabel("Import a widget pack from a URL")
    Text(
        "Host a widgets.json (see widgets.example.json) anywhere and paste the URL — " +
            "author widgets on your PC, the TV picks them up.",
        color = colors.textMuted,
        fontSize = 12.sp
    )
    Spacer(Modifier.height(8.dp))
    TvTextField(
        label = "https://example.com/widgets.json",
        value = url,
        onValueChange = { url = it }
    )
    Spacer(Modifier.height(8.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TvButton(
            text = if (busy) "Importing…" else "Import widgets",
            onClick = {
                if (url.isBlank() || busy) return@TvButton
                busy = true
                status = ""
                scope.launch {
                    val count = state.importWidgets(url)
                    status = if (count > 0) {
                        "Imported $count widget(s)"
                    } else {
                        "Nothing imported — check the URL"
                    }
                    busy = false
                }
            },
            primary = true,
            enabled = url.isNotBlank() && !busy
        )
        if (status.isNotEmpty()) {
            Text(status, color = colors.textMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BackupTab(state: LauncherState, config: LauncherConfig) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var status by remember { mutableStateOf("") }
    var paste by remember { mutableStateOf("") }
    var importUrl by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    SectionLabel("Backup & restore")
    Text(
        Backup.summary(config) + "\nThe whole layout — pages, tiles, widget scripts, ticker " +
            "sources and bottom-bar slots — is one JSON document. Session cookies are never " +
            "included.",
        color = colors.textMuted,
        fontSize = 12.sp
    )
    Spacer(Modifier.height(10.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TvButton(
            text = "Export to file",
            onClick = {
                scope.launch {
                    val file = withContext(Dispatchers.IO) { state.exportBackup() }
                    status = "Saved to ${file.absolutePath}"
                }
            },
            primary = true
        )
        TvButton("Copy JSON", {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                as? ClipboardManager
            clipboard?.setPrimaryClip(
                ClipData.newPlainText("Tile TV layout", config.toJson().toString())
            )
            status = "Layout copied to the clipboard"
        })
        TvButton("Paste into box", {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE)
                as? ClipboardManager
            paste = clipboard?.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
            status = if (paste.isBlank()) "Clipboard is empty" else "Pasted — press Import"
        })
    }

    if (status.isNotEmpty()) {
        Text(
            status,
            color = colors.accentAlt,
            fontSize = 11.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }

    SectionLabel("Restore from a URL")
    TvTextField(
        label = "https://example.com/tile-tv-backup.json",
        value = importUrl,
        onValueChange = { importUrl = it }
    )
    Spacer(Modifier.height(8.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        TvButton(
            text = if (busy) "Downloading…" else "Import from URL",
            onClick = {
                if (importUrl.isBlank() || busy) return@TvButton
                busy = true
                scope.launch {
                    val imported = state.downloadBackup(importUrl)
                    if (imported != null) {
                        state.applyConfig(imported)
                        status = "Imported ${Backup.summary(imported)}"
                    } else {
                        status = "That URL did not return a valid layout"
                    }
                    busy = false
                }
            },
            primary = true,
            enabled = importUrl.isNotBlank() && !busy
        )
    }

    SectionLabel("Restore from JSON text")
    TvTextField(
        label = "Paste a layout JSON document here",
        value = paste,
        onValueChange = { paste = it },
        singleLine = false,
        minLines = 4,
        monospace = true
    )
    Spacer(Modifier.height(8.dp))
    TvButton(
        text = "Import pasted JSON",
        onClick = {
            val parsed = Backup.parse(paste)
            if (parsed != null) {
                state.applyConfig(parsed)
                status = "Imported ${Backup.summary(parsed)}"
            } else {
                status = "That is not a valid layout JSON"
            }
        },
        primary = true,
        enabled = paste.isNotBlank()
    )
}
