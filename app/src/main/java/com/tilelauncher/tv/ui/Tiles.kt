package com.tilelauncher.tv.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.Quote
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import com.tilelauncher.tv.web.WebWidget
import java.util.Locale

/** Renders one tile: app icon, folder, live market tile or a web/JS widget. */
@Composable
fun TileView(
    tile: Tile,
    state: LauncherState,
    showLabels: Boolean,
    iconScale: Float,
    onOpen: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester? = null
) {
    val colors = LocalLauncherColors.current
    val kind = tile.kind
    val accent = when {
        tile.accent != 0L -> Color(tile.accent)
        kind == TileKind.MARKET -> colors.accent
        kind == TileKind.WEB -> colors.accentAlt
        kind == TileKind.FOLDER -> Color(0xFFFFB84C)
        else -> colors.surfaceElevated
    }
    val background = when (kind) {
        TileKind.APP -> colors.surface
        TileKind.FOLDER -> colors.surface
        TileKind.MARKET -> Brush.linearGradient(
            listOf(colors.accent.copy(alpha = 0.30f), colors.surface)
        ).let { colors.surface }
        TileKind.WEB -> colors.surface
    }

    TvTile(
        modifier = modifier,
        focusRequester = focusRequester,
        containerColor = if (kind == TileKind.MARKET) colors.surface else background,
        borderColor = when {
            tile.accent != 0L -> Color(tile.accent).copy(alpha = 0.75f)
            kind == TileKind.MARKET -> colors.accent.copy(alpha = 0.55f)
            else -> colors.focusRing
        },
        onClick = onOpen,
        onMenu = onMenu
    ) { focused ->
        Box(Modifier.fillMaxSize()) {
            if (kind == TileKind.MARKET || tile.accent != 0L) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    accent.copy(alpha = if (kind == TileKind.MARKET) 0.28f else 0.18f),
                                    Color.Transparent
                                )
                            )
                        )
                )
            }
            when (kind) {
                TileKind.APP -> AppTile(tile, state, showLabels, iconScale)
                TileKind.FOLDER -> FolderTile(tile, state, showLabels, focused)
                TileKind.MARKET -> MarketTile(tile, state)
                TileKind.WEB -> WebTile(tile, state, onOpen)
            }
            if (focused) {
                Text(
                    text = "MENU",
                    color = colors.textMuted,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                )
            }
        }
    }
}

@Composable
private fun AppTile(tile: Tile, state: LauncherState, showLabels: Boolean, iconScale: Float) {
    val colors = LocalLauncherColors.current
    val bitmap = remember(tile.packageName, tile.iconUri) {
        state.apps.iconFromUri(tile.iconUri) ?: state.apps.icon(tile.packageName)
    }
    val label = remember(tile.packageName, tile.label) {
        tile.label.ifBlank { state.apps.labelOf(tile.packageName) }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = label,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size((46 * iconScale).dp)
            )
        } else {
            Box(
                Modifier
                    .fillMaxWidth(0.55f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceElevated),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label.take(1).uppercase(),
                    color = colors.text,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (showLabels) {
            Spacer(Modifier.height(8.dp))
            Text(
                label,
                color = colors.text,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun FolderTile(tile: Tile, state: LauncherState, showLabels: Boolean, focused: Boolean) {
    val colors = LocalLauncherColors.current
    val preview = tile.packages.take(4)
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.8f)
                .aspectRatio(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surfaceElevated.copy(alpha = 0.55f))
                .padding(6.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            for (row in 0 until 2) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    for (col in 0 until 2) {
                        val pkg = preview.getOrNull(row * 2 + col)
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            val bitmap = pkg?.let { remember(it) { state.apps.icon(it) } }
                            if (bitmap != null) {
                                Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }
        if (showLabels) {
            Spacer(Modifier.height(6.dp))
            Text(
                tile.label.ifBlank { "Folder" },
                color = colors.text,
                fontSize = 12.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MarketTile(tile: Tile, state: LauncherState) {
    val colors = LocalLauncherColors.current
    val symbols = tile.symbols.ifEmpty { listOf("BTC") }
    val primary = symbols.first()
    val quote: Quote? = state.quotes[primary]
    val up = (quote?.changePct ?: 0.0) >= 0
    val changeColor = if (up) colors.up else colors.down

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                primary,
                color = colors.text,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = quote?.takeIf { it.error == null }?.let { formatPrice(it.price) } ?: "—",
                color = colors.text,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(Modifier.fillMaxWidth().height(38.dp)) {
            val spark = quote?.spark ?: emptyList()
            if (spark.size > 2) {
                Sparkline(spark, Modifier.fillMaxSize(), changeColor)
            } else {
                Box(
                    Modifier.fillMaxWidth().height(1.dp).align(Alignment.Center)
                        .background(colors.divider)
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = quote?.takeIf { it.error == null }?.let {
                    String.format(Locale.US, "%+.2f%%", it.changePct)
                } ?: (quote?.error ?: "loading…"),
                color = changeColor,
                fontSize = 12.sp,
                maxLines = 1
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = symbols.drop(1).take(2).joinToString("  ") { sym ->
                    val q = state.quotes[sym]
                    val pct = q?.changePct
                    if (pct == null) sym else String.format(Locale.US, "%s %+.1f%%", sym, pct)
                },
                color = colors.textMuted,
                fontSize = 10.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WebTile(tile: Tile, state: LauncherState, onOpen: () -> Unit) {
    val colors = LocalLauncherColors.current
    if (tile.html.isBlank()) {
        Box(Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
            Text(
                "Web widget\npress OK to edit",
                color = colors.textMuted,
                fontSize = 12.sp,
                textAlign = TextAlign.Center
            )
        }
        return
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tile.label.ifBlank { "Web widget" },
                color = colors.textMuted,
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        WebWidget(
            html = tile.html,
            interactive = false,
            modifier = Modifier.fillMaxSize(),
            onOpenApp = { pkg -> state.launch(pkg) },
            // A preview tile still swallows touches; give the mouse a way in.
            onTap = onOpen
        )
    }
}

@Composable
private fun Sparkline(values: List<Double>, modifier: Modifier, color: Color) {
    Canvas(modifier) {
        val min = values.minOrNull() ?: return@Canvas
        val max = values.maxOrNull() ?: return@Canvas
        val range = (max - min).takeIf { it > 0.0 } ?: 1.0
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)
        val path = Path()
        values.forEachIndexed { index, value ->
            val x = index * stepX
            val y = size.height - (((value - min) / range) * size.height).toFloat()
            if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        drawPath(
            Path().apply {
                addPath(path)
                lineTo(size.width, size.height)
                lineTo(0f, size.height)
                close()
            },
            brush = Brush.verticalGradient(
                listOf(color.copy(alpha = 0.22f), Color.Transparent)
            )
        )
        drawCircle(color, radius = 3.dp.toPx(), center = Offset(size.width, size.height * 0.5f).let {
            val minY = size.height - (((values.last() - min) / range) * size.height).toFloat()
            Offset(size.width - 1.dp.toPx(), minY)
        })
    }
}

internal fun formatPrice(value: Double): String = when {
    value >= 1000 -> String.format(Locale.US, "%,.0f", value)
    value >= 10 -> String.format(Locale.US, "%,.2f", value)
    value >= 1 -> String.format(Locale.US, "%.2f", value)
    else -> String.format(Locale.US, "%.4f", value)
}
