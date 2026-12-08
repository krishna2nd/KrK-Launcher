package com.tilelauncher.tv.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.ExtractFormat
import com.tilelauncher.tv.data.SourceMode
import com.tilelauncher.tv.data.TickerSource
import com.tilelauncher.tv.data.Tile
import com.tilelauncher.tv.data.TileKind
import com.tilelauncher.tv.web.WebWidget
import kotlinx.coroutines.launch

/**
 * Widget / tile settings popup.
 *
 * For a web widget this is the customiser: template picker, scrape script editor (CSS,
 * XPath or JavaScript), the HTML template editor, a live preview and a test runner that
 * fetches the source and shows the parsed values or the exact error — all before saving.
 */
@Composable
fun TileEditorOverlay(
    tile: Tile,
    state: LauncherState,
    onSave: (Tile) -> Unit,
    onCancel: () -> Unit
) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val config by state.store.state.collectAsState()

    var label by remember(tile.id) { mutableStateOf(tile.label) }
    var iconUri by remember(tile.id) { mutableStateOf(tile.iconUri) }
    var accent by remember(tile.id) { mutableStateOf(tile.accent) }
    var span by remember(tile.id) { mutableStateOf(tile.span) }
    var page by remember(tile.id) { mutableStateOf(tile.page) }
    var symbols by remember(tile.id) { mutableStateOf(tile.symbols.joinToString(", ")) }
    var html by remember(tile.id) { mutableStateOf(tile.html) }
    var packages by remember(tile.id) { mutableStateOf(tile.packages) }
    var showPicker by remember { mutableStateOf(false) }
    val iconPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri -> if (uri != null) iconUri = uri.toString() }

    var scrapeUrl by remember(tile.id) { mutableStateOf(readSetting(tile.html, "SOURCE")) }
    var scrapeMode by remember(tile.id) { mutableStateOf(SourceMode.CSS) }
    var scrapeSelector by remember(tile.id) {
        mutableStateOf(
            readSetting(tile.html, "ITEM_SELECTOR").ifBlank {
                readSetting(tile.html, "ROW_SELECTOR")
            }
        )
    }
    var scrapeFormat by remember(tile.id) { mutableStateOf(ExtractFormat.TEXT) }
    var testResult by remember(tile.id) { mutableStateOf<String?>(null) }
    var testOk by remember(tile.id) { mutableStateOf(true) }

    var chartProvider by remember(tile.id) {
        mutableStateOf(readSetting(tile.html, "CHART_PROVIDER").ifBlank { "TradingView" })
    }
    var chartSymbol by remember(tile.id) {
        mutableStateOf(
            readSetting(tile.html, "CHART_SYMBOL").ifBlank { WidgetTemplates.DEFAULT_CHART_SYMBOL }
        )
    }
    var chartInterval by remember(tile.id) {
        mutableStateOf(
            readSetting(tile.html, "CHART_INTERVAL").ifBlank { WidgetTemplates.DEFAULT_CHART_INTERVAL }
        )
    }
    var chartStyle by remember(tile.id) {
        mutableStateOf(readSetting(tile.html, "CHART_STYLE").ifBlank { "1" })
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.94f)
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

                SectionLabel("Icon & accent")
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TvButton("Pick icon image", { iconPicker.launch("image/*") })
                    TvButton("Use app icon", { iconUri = "" }, enabled = iconUri.isNotBlank())
                    Text(
                        if (iconUri.isBlank()) "default icon" else "custom image set",
                        color = colors.textMuted,
                        fontSize = 11.sp
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(vertical = 4.dp)
                ) {
                    Text("Accent", color = colors.text, fontSize = 14.sp)
                    listOf(
                        "Auto" to 0L,
                        "Blue" to 0xFF4C8DFFL,
                        "Green" to 0xFF2ED3A6L,
                        "Amber" to 0xFFFFB84CL,
                        "Pink" to 0xFFF2557BL,
                        "Violet" to 0xFF9B7BFFL
                    ).forEach { (name, value) ->
                        TvButton(name, { accent = value }, primary = accent == value)
                    }
                }

                StepperRow(
                    label = "Home page",
                    value = "Page ${page + 1}",
                    onMinus = { page = (page - 1).coerceAtLeast(0) },
                    onPlus = { page = (page + 1).coerceAtMost(config.pages - 1) },
                    minusEnabled = page > 0,
                    plusEnabled = page < config.pages - 1,
                    note = "Move this tile to another page (add pages in Settings → Pages)"
                )

                if (tile.kind != TileKind.APP && tile.kind != TileKind.FOLDER) {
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
                        SectionLabel("Starter templates")
                        WidgetTemplates.all.chunked(5).forEach { chunk ->
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(bottom = 8.dp)
                            ) {
                                chunk.forEach { (name, _) ->
                                    TvButton(name, {
                                        html = WidgetTemplates.load(context, name)
                                        label = if (label.isBlank()) name else label
                                    }, primary = false)
                                }
                            }
                        }

                        SectionLabel("Trading chart")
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
                        TvButton(
                            text = "Apply chart settings",
                            onClick = {
                                html = WidgetTemplates.chart(
                                    chartProvider,
                                    chartSymbol,
                                    chartInterval,
                                    chartStyle
                                )
                            },
                            primary = true,
                            enabled = chartSymbol.isNotBlank()
                        )

                        SectionLabel("Scrape script")
                        Text(
                            "Fetch a page or JSON endpoint through the launcher (no CORS), then " +
                                "extract values with CSS, XPath or a JavaScript snippet.",
                            color = colors.textMuted,
                            fontSize = 11.sp
                        )
                        Spacer(Modifier.height(6.dp))
                        TvTextField(
                            label = "Page / API URL",
                            value = scrapeUrl,
                            onValueChange = { scrapeUrl = it }
                        )
                        Spacer(Modifier.height(6.dp))
                        ModeSelector(scrapeMode) { scrapeMode = it }
                        if (scrapeMode != SourceMode.AUTO) {
                            Spacer(Modifier.height(6.dp))
                            TvTextField(
                                label = when (scrapeMode) {
                                    SourceMode.CSS -> "CSS selector for one item"
                                    SourceMode.XPATH -> "XPath expression"
                                    else -> "JavaScript — return a string or {label, value, change}"
                                },
                                value = scrapeSelector,
                                onValueChange = { scrapeSelector = it },
                                singleLine = false,
                                minLines = if (scrapeMode == SourceMode.JS) 5 else 2,
                                monospace = true
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            TvButton(
                                text = "Build scraper widget",
                                onClick = {
                                    html = WidgetTemplates.scraper(
                                        scrapeUrl.ifBlank { WidgetTemplates.DEFAULT_SCRAPE_URL },
                                        scrapeSelector.ifBlank {
                                            WidgetTemplates.DEFAULT_SCRAPE_SELECTOR
                                        }
                                    )
                                },
                                primary = true,
                                enabled = scrapeUrl.isNotBlank()
                            )
                            TvButton("Run test", {
                                if (scrapeUrl.isBlank()) {
                                    testResult = "Set a URL first"
                                    testOk = false
                                    return@TvButton
                                }
                                testResult = "Testing…"
                                testOk = true
                                scope.launch {
                                    val outcome = state.scrape.items(
                                        TickerSource(
                                            url = scrapeUrl.trim(),
                                            mode = scrapeMode,
                                            expression = scrapeSelector,
                                            format = scrapeFormat,
                                            maxItems = 8
                                        )
                                    )
                                    testResult = when {
                                        outcome.error != null -> "Error: ${outcome.error}"
                                        outcome.items.isEmpty() ->
                                            "No values matched — check the selector/expression"
                                        else -> outcome.items.take(6).joinToString("\n") { item ->
                                            buildString {
                                                append(item.label)
                                                if (item.value.isNotBlank()) {
                                                    append("  →  ").append(item.value)
                                                }
                                                item.change?.let {
                                                    append(String.format("  %+.2f%%", it))
                                                }
                                            }
                                        }
                                    }
                                    testOk = outcome.error == null && outcome.items.isNotEmpty()
                                }
                            }, primary = false)
                            TvButton(
                                text = if (scrapeFormat == ExtractFormat.QUOTE) {
                                    "Format: quote"
                                } else {
                                    "Format: text"
                                },
                                onClick = {
                                    scrapeFormat = if (scrapeFormat == ExtractFormat.QUOTE) {
                                        ExtractFormat.TEXT
                                    } else {
                                        ExtractFormat.QUOTE
                                    }
                                }
                            )
                        }
                        testResult?.let { output ->
                            Text(
                                output,
                                color = if (testOk) colors.accentAlt else colors.down,
                                fontSize = 11.sp,
                                modifier = Modifier.padding(top = 8.dp)
                            )
                        }

                        SectionLabel("HTML / JavaScript template")
                        TvTextField(
                            label = "Widget source (plain HTML + <script>)",
                            value = html,
                            onValueChange = { html = it },
                            singleLine = false,
                            minLines = 14,
                            monospace = true
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "window.TileTV.openApp('com.netflix.ninja') launches an app from JS\n" +
                                "tileTV.fetchText(url)  ·  tileTV.fetchJson(url)\n" +
                                "tileTV.scrape(url, 'css selector') → array of elements\n" +
                                "All fetches skip CORS, so any page can be scraped.",
                            color = colors.textMuted,
                            fontSize = 11.sp
                        )

                        SectionLabel("Live preview")
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.surface)
                        ) {
                            WebWidget(
                                html = html,
                                interactive = false,
                                modifier = Modifier.fillMaxSize()
                            )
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
                            page = page,
                            accent = accent,
                            iconUri = iconUri,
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

/** Pulls `var NAME = '…'` out of an existing widget so the editor can prefill. */
private fun readSetting(html: String, name: String): String =
    Regex("""var\s+$name\s*=\s*['"]([^'"]*)['"]""").find(html)?.groupValues?.get(1).orEmpty()
