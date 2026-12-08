package com.tilelauncher.tv.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.LauncherConfig
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import com.tilelauncher.tv.web.WebWidget
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private sealed interface Overlay {
    data object None : Overlay
    data object Customize : Overlay
    data class Folder(val tile: Tile) : Overlay
    data class WebFull(val tile: Tile) : Overlay
}

@Composable
fun HomeScreen(state: LauncherState) {
    val config by state.store.state.collectAsState()
    val colors = LocalLauncherColors.current
    var overlay by remember { mutableStateOf<Overlay>(Overlay.None) }
    var editTile by remember { mutableStateOf<Tile?>(null) }
    val firstFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) { state.seedIfEmpty() }

    val marketKey = config.tiles
        .filter { it.kind == TileKind.MARKET }
        .flatMap { it.symbols }
        .joinToString(",")
    LaunchedEffect(config.banner.feeds, config.banner.refreshMinutes) { state.newsLoop() }
    LaunchedEffect(marketKey, config.marketRefreshSeconds) { state.marketLoop() }
    LaunchedEffect(overlay) {
        if (overlay == Overlay.None) {
            delay(180)
            runCatching { firstFocus.requestFocus() }
        }
    }

    BackHandler(enabled = true) {
        if (overlay != Overlay.None) overlay = Overlay.None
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
            .onPreviewKeyEvent { event ->
                val opensCustomize = event.key == Key.Menu || event.key == Key.C
                if (event.type == KeyEventType.KeyUp && opensCustomize && overlay == Overlay.None) {
                    overlay = Overlay.Customize
                    true
                } else {
                    false
                }
            }
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 22.dp)) {
            Header(config = config, onCustomize = { overlay = Overlay.Customize })

            if (config.banner.enabled) {
                Spacer(Modifier.height(12.dp))
                // Market data scrolls with the headlines, so the banner carries news *and* numbers.
                val quoteLines = state.quotes.values.sortedBy { it.symbol }.map { quote ->
                    if (quote.error != null) {
                        "${quote.symbol} —"
                    } else {
                        String.format(
                            Locale.US,
                            "%s %s %+.2f%%",
                            quote.symbol,
                            formatPrice(quote.price),
                            quote.changePct
                        )
                    }
                }
                NewsBanner(
                    headlines = state.headlines,
                    extraLines = config.banner.extraLines + quoteLines,
                    speedDp = config.banner.speedDp
                )
            }

            Spacer(Modifier.height(20.dp))

            TilesGrid(
                config = config,
                state = state,
                firstFocus = firstFocus,
                onOpenTile = { tile ->
                    when (tile.kind) {
                        TileKind.APP -> state.launch(tile.packageName)
                        TileKind.FOLDER -> overlay = Overlay.Folder(tile)
                        TileKind.WEB -> overlay = Overlay.WebFull(tile)
                        TileKind.MARKET -> {
                            editTile = tile
                            overlay = Overlay.Customize
                        }
                    }
                },
                onEditTile = { tile ->
                    editTile = tile
                    overlay = Overlay.Customize
                }
            )

            Spacer(Modifier.weight(1f))
            HintBar()
        }

        when (val current = overlay) {
            Overlay.None -> Unit
            Overlay.Customize -> CustomizeOverlay(
                state = state,
                initialEditTileId = editTile?.id,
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
private fun Header(config: LauncherConfig, onCustomize: () -> Unit) {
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
        Spacer(Modifier.weight(1f))
        if (config.showClock) {
            Clock()
            Spacer(Modifier.width(20.dp))
        }
        TvButton("Customize", onCustomize, primary = false)
    }
}

@Composable
private fun Clock() {
    val colors = LocalLauncherColors.current
    val formatter = remember { SimpleDateFormat("EEE d MMM · HH:mm", Locale.getDefault()) }
    var text by remember { mutableStateOf(formatter.format(Date())) }
    LaunchedEffect(Unit) {
        while (true) {
            text = formatter.format(Date())
            delay(15_000)
        }
    }
    Text(text, color = colors.textMuted, fontSize = 14.sp)
}

@Composable
private fun TilesGrid(
    config: LauncherConfig,
    state: LauncherState,
    firstFocus: FocusRequester,
    onOpenTile: (Tile) -> Unit,
    onEditTile: (Tile) -> Unit
) {
    val colors = LocalLauncherColors.current

    Box(Modifier.fillMaxWidth()) {
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val spacing = 14.dp
            val available = maxWidth.value
            val unit = (120.dp * config.iconScale + spacing).value
            val columns = (available / unit).toInt().coerceIn(2, 12)
            val tileWidth = ((available - spacing.value * (columns - 1)) / columns).dp
            val labelSpace = if (config.showLabels) 32.dp else 0.dp
            val tileHeight = tileWidth * 0.92f + labelSpace
            val gridHeight = tileHeight * config.rows + spacing * (config.rows - 1).coerceAtLeast(0)

            if (config.tiles.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth().height(180.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        "Your home screen is empty",
                        color = colors.text,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Press MENU (or C) to add apps, folders, widgets and market tiles",
                        color = colors.textMuted,
                        fontSize = 13.sp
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
                        count = config.tiles.size,
                        key = { index -> config.tiles[index].id },
                        span = { index ->
                            GridItemSpan(
                                config.tiles[index].span.coerceIn(1, columns)
                            )
                        }
                    ) { index ->
                        val tile = config.tiles[index]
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
}

@Composable
private fun HintBar() {
    val colors = LocalLauncherColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "D-pad navigate   ·   OK open   ·   MENU edit tile   ·   C customize   ·   Back closes overlays",
            color = colors.textMuted,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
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
