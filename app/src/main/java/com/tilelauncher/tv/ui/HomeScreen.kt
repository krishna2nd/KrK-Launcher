package com.tilelauncher.tv.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.LauncherConfig
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import com.tilelauncher.tv.web.WebWidget
import kotlinx.coroutines.delay

/** Overlays the home screen can show. */
private sealed interface Overlay {
    data object None : Overlay
    data object Customize : Overlay
    data object Alerts : Overlay
    data object AllApps : Overlay
    data class Folder(val tile: Tile) : Overlay
    data class WebFull(val tile: Tile) : Overlay
}

/** Customize tabs, so the status bar and the bottom bar can deep-link into one. */
object CustomizeTab {
    const val LAYOUT = 0
    const val PAGES = 1
    const val TILES = 2
    const val BANNER = 3
    const val BOTTOM = 4
    const val WIDGETS = 5
    const val BACKUP = 6
}

@Composable
fun HomeScreen(state: LauncherState) {
    val config by state.store.state.collectAsState()
    val colors = LocalLauncherColors.current
    var overlay by remember { mutableStateOf<Overlay>(Overlay.None) }
    var customizeTab by remember { mutableStateOf(CustomizeTab.LAYOUT) }
    var editTile by remember { mutableStateOf<Tile?>(null) }
    var page by remember { mutableStateOf(0) }
    var refreshBusy by remember { mutableStateOf(false) }
    val firstFocus = remember { FocusRequester() }

    val pages = config.pages.coerceIn(1, Tile.MAX_PAGES)
    LaunchedEffect(pages) { if (page >= pages) page = pages - 1 }

    LaunchedEffect(Unit) { state.seedIfEmpty() }

    val marketKey = config.tiles
        .filter { it.kind == TileKind.MARKET }
        .flatMap { it.symbols }
        .joinToString(",")
    LaunchedEffect(state.refreshSignal, config.banner) { state.tickerLoop() }
    LaunchedEffect(state.refreshSignal, marketKey, config.marketRefreshSeconds) { state.marketLoop() }
    LaunchedEffect(state.refreshSignal, config.bottomBar.slots) { state.slotLoop() }
    LaunchedEffect(overlay, page) {
        if (overlay == Overlay.None) {
            delay(160)
            runCatching { firstFocus.requestFocus() }
        }
    }
    LaunchedEffect(state.refreshSignal) {
        refreshBusy = true
        delay(1_400)
        refreshBusy = false
    }

    fun openCustomize(tab: Int, tile: Tile? = null) {
        customizeTab = tab
        editTile = tile
        overlay = Overlay.Customize
    }

    BackHandler(enabled = true) {
        if (overlay != Overlay.None) {
            overlay = Overlay.None
            editTile = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        colors.accent.copy(alpha = 0.12f),
                        colors.background,
                        colors.background
                    )
                )
            )
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyUp) return@onKeyEvent false
                val editingText = TextInputState.editing
                when {
                    // Esc is what a hardware keyboard reaches for; treat it like Back.
                    overlay != Overlay.None && event.key == Key.Escape -> {
                        overlay = Overlay.None
                        editTile = null
                        true
                    }
                    overlay != Overlay.None || editingText -> false
                    // Page up/down (and the channel keys many TV remotes have) flip pages.
                    event.key == Key.PageUp || event.key == Key.ChannelUp ||
                        event.key == Key.MoveHome -> {
                        page = (page - 1).coerceAtLeast(0)
                        true
                    }
                    event.key == Key.PageDown || event.key == Key.ChannelDown ||
                        event.key == Key.MoveEnd -> {
                        page = (page + 1).coerceAtMost(pages - 1)
                        true
                    }
                    event.key == Key.Menu || event.key == Key.C -> {
                        openCustomize(CustomizeTab.LAYOUT)
                        true
                    }
                    event.key == Key.A -> {
                        overlay = Overlay.AllApps
                        true
                    }
                    else -> false
                }
            }
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 16.dp)) {
            StatusBar(
                showClock = config.showClock,
                clockSeconds = config.clockSeconds,
                sessions = config.sessions,
                refreshBusy = refreshBusy,
                onOpenAlerts = { overlay = Overlay.Alerts },
                onOpenAllApps = { overlay = Overlay.AllApps },
                onOpenSettings = { openCustomize(CustomizeTab.LAYOUT) },
                onRefresh = { state.requestRefresh() }
            )
            Spacer(Modifier.height(10.dp))
            Header(
                page = page,
                pages = pages,
                onPage = { page = it },
                onAddPage = {
                    if (pages < Tile.MAX_PAGES) {
                        state.store.update {
                            it.copy(pages = (it.pages + 1).coerceAtMost(Tile.MAX_PAGES))
                        }
                        page = pages
                    }
                },
                onRemovePage = {
                    val target = pages - 1
                    if (target >= 1) {
                        state.store.update { current ->
                            current.copy(
                                pages = target,
                                // Tiles on the removed page move back to page 0 rather than vanish.
                                tiles = current.tiles.map {
                                    if (it.page >= target) it.copy(page = 0) else it
                                }
                            )
                        }
                        page = (page).coerceAtMost(target - 1)
                    }
                },
                onAllApps = { overlay = Overlay.AllApps },
                onCustomize = { openCustomize(CustomizeTab.LAYOUT) }
            )

            if (config.banner.enabled) {
                Spacer(Modifier.height(12.dp))
                NewsBanner(
                    items = state.tickerItems,
                    speedDp = config.banner.speedDp,
                    onOpenLink = { url -> state.openUrl(url) }
                )
            }

            Spacer(Modifier.height(14.dp))

            Box(Modifier.weight(1f).fillMaxWidth()) {
                PageGrid(
                    config = config,
                    tiles = config.tilesOn(page),
                    page = page,
                    state = state,
                    firstFocus = firstFocus,
                    onOpenTile = { tile ->
                        when (tile.kind) {
                            TileKind.APP -> state.launch(tile.packageName)
                            TileKind.FOLDER -> overlay = Overlay.Folder(tile)
                            TileKind.WEB -> overlay = Overlay.WebFull(tile)
                            TileKind.MARKET -> openCustomize(CustomizeTab.TILES, tile)
                        }
                    },
                    onEditTile = { tile -> openCustomize(CustomizeTab.TILES, tile) }
                )
            }

            if (config.bottomBar.enabled) {
                Spacer(Modifier.height(10.dp))
                BottomBar(
                    settings = config.bottomBar,
                    values = state.slotValues,
                    onSlotClick = { slot ->
                        if (slot.actionUrl.isNotBlank()) state.openUrl(slot.actionUrl)
                        else openCustomize(CustomizeTab.BOTTOM)
                    },
                    onConfigure = { openCustomize(CustomizeTab.BOTTOM) }
                )
            }
        }

        when (val current = overlay) {
            Overlay.None -> Unit
            Overlay.Alerts -> AlertsOverlay(
                onOpenApp = { pkg -> state.launch(pkg) },
                onClose = { overlay = Overlay.None }
            )
            Overlay.AllApps -> AppDrawerOverlay(
                state = state,
                onLaunch = { pkg -> state.launch(pkg) },
                onAddToHome = { pkg ->
                    state.store.update { current ->
                        current.copy(
                            tiles = current.tiles + Tile.app(
                                pkg,
                                state.apps.labelOf(pkg),
                                page = page
                            )
                        )
                    }
                },
                onClose = { overlay = Overlay.None }
            )
            Overlay.Customize -> CustomizeOverlay(
                state = state,
                initialTab = customizeTab,
                initialEditTileId = editTile?.id,
                currentPage = page,
                onClose = {
                    overlay = Overlay.None
                    editTile = null
                }
            )
            is Overlay.Folder -> FolderOverlay(
                tile = current.tile,
                state = state,
                onClose = { overlay = Overlay.None }
            )
            is Overlay.WebFull -> WebWidgetOverlay(
                tile = current.tile,
                state = state,
                onClose = { overlay = Overlay.None }
            )
        }
    }
}

@Composable
private fun Header(
    page: Int,
    pages: Int,
    onPage: (Int) -> Unit,
    onAddPage: () -> Unit,
    onRemovePage: () -> Unit,
    onAllApps: () -> Unit,
    onCustomize: () -> Unit
) {
    val colors = LocalLauncherColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(colors.accent))
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(colors.accentAlt))
            Box(Modifier.size(9.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFFFB84C)))
        }
        Spacer(Modifier.width(10.dp))
        Text(
            "TILE TV",
            color = colors.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 3.sp
        )
        Spacer(Modifier.width(18.dp))

        // Page indicators: every page is one focusable chip, so the D-pad can flip pages.
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            repeat(pages) { index ->
                TvButton(
                    text = "${index + 1}",
                    onClick = { onPage(index) },
                    primary = index == page
                )
            }
            if (pages < Tile.MAX_PAGES) TvButton("+", onAddPage)
            if (pages > 1) TvButton("−", onRemovePage)
        }

        Spacer(Modifier.weight(1f))
        TvButton("All apps", onAllApps)
        Spacer(Modifier.width(8.dp))
        TvButton("Customize", onCustomize, primary = false)
    }
}

@Composable
private fun PageGrid(
    config: LauncherConfig,
    tiles: List<Tile>,
    page: Int,
    state: LauncherState,
    firstFocus: FocusRequester,
    onOpenTile: (Tile) -> Unit,
    onEditTile: (Tile) -> Unit
) {
    val colors = LocalLauncherColors.current

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val spacing = 14.dp
        val available = maxWidth.value
        val unit = (120.dp * config.iconScale + spacing).value
        val columns = (available / unit).toInt().coerceIn(2, 12)
        val tileWidth = ((available - spacing.value * (columns - 1)) / columns).dp
        val labelSpace = if (config.showLabels) 32.dp else 0.dp
        val tileHeight = tileWidth * 0.92f + labelSpace
        val fitRows = (((maxHeight.value + spacing.value) / (tileHeight.value + spacing.value))
            .toInt()).coerceAtLeast(1)
        val rows = config.rows.coerceIn(1, fitRows)
        val gridHeight = tileHeight * rows + spacing * (rows - 1).coerceAtLeast(0)

        if (tiles.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxWidth().height(140.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Page ${page + 1} is empty",
                    color = colors.text,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Press A for All apps, or MENU for Customize → Tiles to add apps, folders, widgets and charts",
                    color = colors.textMuted,
                    fontSize = 12.sp
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = rememberLazyGridState(),
                horizontalArrangement = Arrangement.spacedBy(spacing),
                verticalArrangement = Arrangement.spacedBy(spacing),
                modifier = Modifier.fillMaxWidth().height(gridHeight)
            ) {
                items(
                    count = tiles.size,
                    key = { index -> tiles[index].id },
                    span = { index -> GridItemSpan(tiles[index].span.coerceIn(1, columns)) }
                ) { index ->
                    val tile = tiles[index]
                    TileView(
                        tile = tile,
                        state = state,
                        showLabels = config.showLabels,
                        iconScale = config.iconScale,
                        onOpen = { onOpenTile(tile) },
                        onMenu = { onEditTile(tile) },
                        modifier = Modifier.height(tileHeight).fillMaxWidth(),
                        focusRequester = if (index == 0) firstFocus else null
                    )
                }
            }
        }
    }
}

@Composable
private fun WebWidgetOverlay(tile: Tile, state: LauncherState, onClose: () -> Unit) {
    val colors = LocalLauncherColors.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        delay(150)
        runCatching { focus.requestFocus() }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.86f))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 40.dp, vertical = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tile.label.ifBlank { "Web widget" },
                    color = colors.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                Text("D-pad + OK interact with the widget", color = colors.textMuted, fontSize = 12.sp)
                Spacer(Modifier.width(14.dp))
                TvButton("Close", onClose)
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(colors.surface)
            ) {
                WebWidget(
                    html = tile.html,
                    interactive = true,
                    modifier = Modifier.fillMaxSize().focusRequester(focus),
                    onOpenApp = { pkg -> state.launch(pkg) }
                )
            }
        }
    }
}
