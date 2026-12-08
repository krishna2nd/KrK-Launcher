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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import com.tilelauncher.tv.web.WebWidget

/** Edits a single tile: label, grid width, symbols, folder contents or widget HTML/JS. */
@Composable
fun TileEditorOverlay(
    tile: Tile,
    state: LauncherState,
    onSave: (Tile) -> Unit,
    onCancel: () -> Unit
) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    var label by remember { mutableStateOf(tile.label) }
    var span by remember { mutableStateOf(tile.span) }
    var symbols by remember { mutableStateOf(tile.symbols.joinToString(", ")) }
    var html by remember { mutableStateOf(tile.html) }
    var packages by remember { mutableStateOf(tile.packages) }
    var showPicker by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.9f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Edit ${tile.kind.name.lowercase()} tile",
                    color = colors.text,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.weight(1f))
                TvButton("Cancel", onCancel)
            }
            Spacer(Modifier.height(10.dp))

            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                TvTextField("Label", label, { label = it })

                if (tile.kind != TileKind.APP) {
                    StepperRow(
                        label = "Width in columns",
                        value = "$span",
                        onMinus = { span = (span - 1).coerceAtLeast(1) },
                        onPlus = { span = (span + 1).coerceAtMost(3) },
                        minusEnabled = span > 1,
                        plusEnabled = span < 3,
                        note = "Widget and market tiles look best at 2–3 columns"
                    )
                }

                when (tile.kind) {
                    TileKind.MARKET -> {
                        SectionLabel("Symbols")
                        TvTextField(
                            label = "Crypto or stock tickers, comma separated",
                            value = symbols,
                            onValueChange = { symbols = it }
                        )
                        Text(
                            "BTC, ETH, SOL (crypto, CoinGecko)  ·  AAPL, NVDA, ^GSPC (Yahoo Finance)",
                            color = colors.textMuted,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }

                    TileKind.WEB -> {
                        SectionLabel("Templates")
                        WidgetTemplates.all.chunked(4).forEach { chunk ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                chunk.forEach { (name, _) ->
                                    TvButton(name, {
                                        html = WidgetTemplates.load(context, name)
                                    })
                                }
                            }
                        }
                        SectionLabel("HTML / JavaScript")
                        TvTextField(
                            label = "Widget source (plain HTML + <script>)",
                            value = html,
                            onValueChange = { html = it },
                            singleLine = false,
                            minLines = 12,
                            monospace = true
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "window.TileTV.openApp('com.netflix.ninja') launches an app from JS",
                            color = colors.textMuted,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        SectionLabel("Live preview")
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface)
                        ) {
                            WebWidget(html = html, interactive = false, modifier = Modifier.fillMaxSize())
                        }
                    }

                    TileKind.FOLDER -> {
                        SectionLabel("Folder contents")
                        Text(
                            "${packages.size} apps in this folder",
                            color = colors.text,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        TvButton("Choose apps", { showPicker = true }, primary = true)
                    }

                    TileKind.APP -> {
                        SectionLabel("App")
                        Text(
                            state.apps.labelOf(tile.packageName),
                            color = colors.text,
                            fontSize = 14.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        TvButton("Change app", { showPicker = true }, primary = true)
                    }
                }
            }

            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                TvButton("Save", {
                    onSave(
                        tile.copy(
                            label = label.trim(),
                            span = span,
                            symbols = symbols.split(",").map { it.trim().uppercase() }
                                .filter { it.isNotBlank() }
                                .ifEmpty { tile.symbols },
                            html = html,
                            packages = if (tile.kind == TileKind.FOLDER) packages else tile.packages,
                            packageName = if (tile.kind == TileKind.APP) {
                                packages.firstOrNull() ?: tile.packageName
                            } else {
                                tile.packageName
                            }
                        )
                    )
                }, primary = true)
            }
        }
    }

    if (showPicker) {
        AppPickerOverlay(
            state = state,
            title = if (tile.kind == TileKind.FOLDER) "Choose folder apps" else "Choose app",
            multiSelect = tile.kind == TileKind.FOLDER,
            preselected = if (tile.kind == TileKind.APP) setOf(tile.packageName) else packages.toSet(),
            onCancel = { showPicker = false },
            onConfirm = { chosen ->
                packages = chosen
                if (tile.kind == TileKind.APP) {
                    label = state.apps.labelOf(chosen.first(), label)
                }
                showPicker = false
            }
        )
    }
}
