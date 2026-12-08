package com.tilelauncher.tv.ui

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
import com.tilelauncher.tv.data.LauncherConfig
import com.tilelauncher.tv.data.ThemeMode
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private sealed interface PickerRequest {
    data object AddApp : PickerRequest
    data object NewFolder : PickerRequest
}

private val tabNames = listOf("Layout", "Tiles", "Banner", "Widgets")

@Composable
fun CustomizeOverlay(
    state: LauncherState,
    initialEditTileId: String?,
    onClose: () -> Unit
) {
    val config by state.store.state.collectAsState()
    val colors = LocalLauncherColors.current
    var tab by remember { mutableStateOf(if (initialEditTileId != null) 1 else 0) }
    var editing by remember { mutableStateOf<Tile?>(null) }
    var picker by remember { mutableStateOf<PickerRequest?>(null) }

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
                .fillMaxWidth(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background)
                .padding(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Customize", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(14.dp))
                Text(
                    "${config.tiles.size} tiles · ${config.rows} rows",
                    color = colors.textMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.weight(1f))
                Text("MENU / C opens this  ·  Back closes", color = colors.textMuted, fontSize = 11.sp)
                Spacer(Modifier.width(12.dp))
                TvButton("Close", onClose)
            }

            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                tabNames.forEachIndexed { index, name ->
                    TvButton(name, { tab = index }, primary = tab == index)
                }
            }
            Spacer(Modifier.height(10.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                when (tab) {
                    0 -> LayoutTab(config, ::commit)
                    1 -> TilesTab(
                        config = config,
                        onEdit = { editing = it },
                        onAddApp = { picker = PickerRequest.AddApp },
                        onAddFolder = { picker = PickerRequest.NewFolder },
                        onAddMarket = {
                            commit(config.copy(tiles = config.tiles + Tile.market(listOf("BTC", "ETH"))))
                        },
                        onAddWeb = {
                            commit(
                                config.copy(
                                    tiles = config.tiles + Tile.web("New widget", "", span = 2)
                                )
                            )
                        },
                        onChange = ::commit
                    )
                    2 -> BannerTab(config, ::commit)
                    else -> WidgetsTab(
                        state = state,
                        onAdd = { tile -> commit(config.copy(tiles = config.tiles + tile)) }
                    )
                }
            }
        }
    }

    editing?.let { tile ->
        TileEditorOverlay(
            tile = tile,
            state = state,
            onSave = { updated ->
                commit(
                    config.copy(
                        tiles = config.tiles.map { if (it.id == updated.id) updated else it }
                    )
                )
                editing = null
            },
            onCancel = { editing = null }
        )
    }

    when (picker) {
        null -> Unit
        PickerRequest.AddApp -> AppPickerOverlay(
            state = state,
            title = "Add app to home",
            multiSelect = false,
            onCancel = { picker = null },
            onConfirm = { chosen ->
                val tiles = chosen.map { pkg ->
                    Tile.app(pkg, state.apps.labelOf(pkg))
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
                val folder = Tile.folder("Folder", chosen)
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

    SectionLabel("Live data")
    StepperRow(
        label = "Market refresh",
        value = "${config.marketRefreshSeconds}s",
        onMinus = {
            onChange(config.copy(marketRefreshSeconds = (config.marketRefreshSeconds - 15).coerceAtLeast(15)))
        },
        onPlus = {
            onChange(config.copy(marketRefreshSeconds = (config.marketRefreshSeconds + 15).coerceAtMost(600)))
        },
        minusEnabled = config.marketRefreshSeconds > 15,
        plusEnabled = config.marketRefreshSeconds < 600
    )
}

@Composable
private fun TilesTab(
    config: LauncherConfig,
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

    SectionLabel("Add tiles")
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 6.dp)) {
        TvButton("+ App", onAddApp, primary = true)
        TvButton("+ Folder", onAddFolder, primary = true)
        TvButton("+ Market", onAddMarket, primary = true)
        TvButton("+ Web widget", onAddWeb, primary = true)
    }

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
    TileKind.WEB -> "web widget · ${tile.span} column(s) · ${tile.html.length} chars"
}

@Composable
private fun BannerTab(config: LauncherConfig, onChange: (LauncherConfig) -> Unit) {
    var feedsText by remember { mutableStateOf(config.banner.feeds.joinToString("\n")) }
    var extraText by remember { mutableStateOf(config.banner.extraLines.joinToString("\n")) }

    SectionLabel("Moving banner")
    ToggleRow(
        "Show news banner",
        config.banner.enabled,
        { onChange(config.copy(banner = config.banner.copy(enabled = !config.banner.enabled))) }
    )
    Spacer(Modifier.height(6.dp))
    TvTextField(
        label = "RSS / Atom feed URLs — one per line",
        value = feedsText,
        onValueChange = { text ->
            feedsText = text
            onChange(
                config.copy(
                    banner = config.banner.copy(
                        feeds = text.lines().map { it.trim() }.filter { it.startsWith("http") }
                    )
                )
            )
        },
        singleLine = false,
        minLines = 4,
        monospace = true
    )
    Spacer(Modifier.height(10.dp))
    TvTextField(
        label = "Extra ticker lines (shown first, one per line)",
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
    Spacer(Modifier.height(6.dp))
    StepperRow(
        label = "Scroll speed",
        value = "${config.banner.speedDp.roundToInt()} dp/s",
        onMinus = {
            onChange(config.copy(banner = config.banner.copy(speedDp = (config.banner.speedDp - 10f).coerceAtLeast(10f))))
        },
        onPlus = {
            onChange(config.copy(banner = config.banner.copy(speedDp = (config.banner.speedDp + 10f).coerceAtMost(400f))))
        }
    )
    StepperRow(
        label = "Refresh headlines",
        value = "${config.banner.refreshMinutes} min",
        onMinus = {
            onChange(config.copy(banner = config.banner.copy(refreshMinutes = (config.banner.refreshMinutes - 5).coerceAtLeast(1))))
        },
        onPlus = {
            onChange(config.copy(banner = config.banner.copy(refreshMinutes = (config.banner.refreshMinutes + 5).coerceAtMost(240))))
        },
        minusEnabled = config.banner.refreshMinutes > 1,
        plusEnabled = config.banner.refreshMinutes < 240
    )
}

@Composable
private fun WidgetsTab(state: LauncherState, onAdd: (Tile) -> Unit) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var url by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    SectionLabel("Web / JS widgets")
    Text(
        "Widgets are plain HTML + JavaScript rendered in a WebView tile. " +
            "Use the templates below as a starting point, then edit the code in Tiles → Edit.",
        color = colors.textMuted,
        fontSize = 12.sp
    )
    Spacer(Modifier.height(10.dp))
    WidgetTemplates.all.chunked(4).forEach { chunk ->
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            chunk.forEach { (name, _) ->
                TvButton("+ $name", {
                    onAdd(Tile.web(name, WidgetTemplates.load(context, name), span = 2))
                })
            }
        }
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
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        TvButton(
            text = if (busy) "Importing…" else "Import widgets",
            onClick = {
                if (url.isBlank() || busy) return@TvButton
                busy = true
                status = ""
                scope.launch {
                    val count = state.importWidgets(url)
                    status = if (count > 0) "Imported $count widget(s)" else "Nothing imported — check the URL"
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
