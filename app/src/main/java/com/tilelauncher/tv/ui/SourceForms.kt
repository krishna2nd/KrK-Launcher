package com.tilelauncher.tv.ui

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.AuthMode
import com.tilelauncher.tv.data.ExtractFormat
import com.tilelauncher.tv.data.MetricSlot
import com.tilelauncher.tv.data.Presets
import com.tilelauncher.tv.data.SourceMode
import com.tilelauncher.tv.data.TickerSource
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.net.URI

// ----------------------------------------------------------------- ticker sources

/**
 * Ticker source list with inline editing. Each source gets its own URL, refresh interval,
 * CSS/XPath/JS extraction, session auth, request headers and click-through URL.
 */
@Composable
fun TickerSourceList(
    sources: List<TickerSource>,
    onChange: (List<TickerSource>) -> Unit,
    state: LauncherState,
    onLogin: (String) -> Unit
) {
    val colors = LocalLauncherColors.current
    var editingId by remember { mutableStateOf<String?>(null) }

    fun replace(updated: TickerSource) =
        onChange(sources.map { if (it.id == updated.id) updated else it })

    fun move(index: Int, delta: Int) {
        val target = index + delta
        if (target !in sources.indices) return
        val list = sources.toMutableList()
        list.add(target, list.removeAt(index))
        onChange(list)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 6.dp)
    ) {
        TvButton(
            text = "+ Add source",
            onClick = {
                val source = Presets.newSource()
                onChange(sources + source)
                editingId = source.id
            },
            primary = true
        )
        Text(
            "${sources.count { it.enabled }} of ${sources.size} enabled",
            color = colors.textMuted,
            fontSize = 11.sp
        )
    }

    if (sources.isEmpty()) {
        Text(
            "No ticker sources yet — add an RSS feed, a web page, an XPath or a JS snippet.",
            color = colors.textMuted,
            fontSize = 13.sp
        )
    }

    sources.forEachIndexed { index, source ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvButton(
                text = if (source.enabled) "On" else "Off",
                onClick = { replace(source.copy(enabled = !source.enabled)) },
                primary = source.enabled
            )
            Column(Modifier.weight(1f)) {
                Text(
                    source.label.ifBlank { "Source ${index + 1}" },
                    color = colors.text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    sourceSubtitle(source),
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TvButton("◀", { move(index, -1) }, enabled = index > 0)
            TvButton("▶", { move(index, 1) }, enabled = index < sources.lastIndex)
            TvButton(
                text = if (editingId == source.id) "Done" else "Edit",
                onClick = { editingId = if (editingId == source.id) null else source.id },
                primary = editingId == source.id
            )
            TvButton("✕", { onChange(sources.filterNot { it.id == source.id }) })
        }

        if (editingId == source.id) {
            TickerSourceForm(
                source = source,
                onChange = { updated -> replace(updated) },
                state = state,
                onLogin = onLogin
            )
        }
    }
}

private fun sourceSubtitle(source: TickerSource): String {
    val mode = when (source.mode) {
        SourceMode.AUTO -> "auto"
        SourceMode.CSS -> "css"
        SourceMode.XPATH -> "xpath"
        SourceMode.JS -> "js"
    }
    val auth = if (source.auth == AuthMode.SESSION) " · session" else ""
    return "$mode · ${source.url.ifBlank { "no url" }} · ${source.refreshSeconds}s$auth"
}

@Composable
private fun TickerSourceForm(
    source: TickerSource,
    onChange: (TickerSource) -> Unit,
    state: LauncherState,
    onLogin: (String) -> Unit
) {
    val colors = LocalLauncherColors.current
    val scope = rememberCoroutineScope()
    var test by remember(source.id) { mutableStateOf<TestResult?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 6.dp, bottom = 10.dp)
    ) {
        TvTextField(
            label = "Label shown in the ticker (optional)",
            value = source.label,
            onValueChange = { onChange(source.copy(label = it)) }
        )
        Spacer(Modifier.height(6.dp))
        TvTextField(
            label = "URL — RSS, JSON, any web page or an API endpoint",
            value = source.url,
            onValueChange = { onChange(source.copy(url = it.trim())) }
        )
        Spacer(Modifier.height(6.dp))
        ModeSelector(source.mode) { mode ->
            val example = when (mode) {
                SourceMode.CSS -> Presets.CSS_EXAMPLE
                SourceMode.XPATH -> Presets.XPATH_EXAMPLE
                SourceMode.JS -> Presets.JS_EXAMPLE
                SourceMode.AUTO -> ""
            }
            onChange(
                source.copy(
                    mode = mode,
                    expression = if (source.expression.isBlank()) example else source.expression
                )
            )
        }
        Spacer(Modifier.height(6.dp))
        if (source.mode != SourceMode.AUTO) {
            TvTextField(
                label = expressionLabel(source.mode),
                value = source.expression,
                onValueChange = { onChange(source.copy(expression = it)) },
                singleLine = false,
                minLines = if (source.mode == SourceMode.JS) 5 else 2,
                monospace = true
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 6.dp)
            ) {
                TvButton("Insert example", {
                    onChange(
                        source.copy(
                            expression = when (source.mode) {
                                SourceMode.CSS -> Presets.CSS_EXAMPLE
                                SourceMode.XPATH -> Presets.XPATH_EXAMPLE
                                SourceMode.JS -> Presets.JS_EXAMPLE
                                SourceMode.AUTO -> ""
                            }
                        )
                    )
                })
                TvButton(
                    text = "Test source",
                    onClick = {
                        test = TestResult("Running…", null)
                        scope.launch {
                            val outcome = state.scrape.items(source)
                            test = if (outcome.error != null) {
                                TestResult("Error: ${outcome.error}", null)
                            } else if (outcome.items.isEmpty()) {
                                TestResult("No items matched — check the expression.", null)
                            } else {
                                TestResult(
                                    outcome.items.take(6).joinToString("\n") { item ->
                                        buildString {
                                            append(item.label)
                                            if (item.value.isNotBlank()) append("  ").append(item.value)
                                            item.change?.let { append(String.format("  %+.2f%%", it)) }
                                        }
                                    },
                                    outcome.items.size
                                )
                            }
                        }
                    },
                    primary = true
                )
                if (source.mode != SourceMode.AUTO) {
                    TvButton("Format: ${if (source.format == ExtractFormat.QUOTE) "Quote" else "Text"}", {
                        onChange(
                            source.copy(
                                format = if (source.format == ExtractFormat.QUOTE) {
                                    ExtractFormat.TEXT
                                } else {
                                    ExtractFormat.QUOTE
                                }
                            )
                        )
                    })
                }
            }
            test?.let { result ->
                Text(
                    result.message,
                    color = if (result.count == null) colors.down else colors.accentAlt,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(top = 6.dp)
                )
                if (result.count != null) {
                    Text(
                        "${result.count} item(s)",
                        color = colors.textMuted,
                        fontSize = 10.sp
                    )
                }
            }
        }

        Spacer(Modifier.height(6.dp))
        AuthSelector(source.auth, onChange = { onChange(source.copy(auth = it)) }, onLogin = {
            onLogin(source.url)
        })
        if (source.auth == AuthMode.SESSION || source.headers.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            TvTextField(
                label = "Extra headers, one per line (Authorization: Bearer …)",
                value = source.headers,
                onValueChange = { onChange(source.copy(headers = it)) },
                singleLine = false,
                minLines = 2,
                monospace = true
            )
        }
        Spacer(Modifier.height(6.dp))
        StepperRow(
            label = "Refresh every",
            value = "${source.refreshSeconds}s",
            onMinus = {
                onChange(source.copy(refreshSeconds = (source.refreshSeconds - 15).coerceAtLeast(15)))
            },
            onPlus = {
                onChange(source.copy(refreshSeconds = (source.refreshSeconds + 15).coerceAtMost(3600)))
            },
            note = "15s – 1h per source; the banner is refreshed in the background"
        )
        StepperRow(
            label = "Items from this source",
            value = "${source.maxItems}",
            onMinus = { onChange(source.copy(maxItems = (source.maxItems - 1).coerceAtLeast(1))) },
            onPlus = { onChange(source.copy(maxItems = (source.maxItems + 1).coerceAtMost(30))) },
            minusEnabled = source.maxItems > 1,
            plusEnabled = source.maxItems < 30
        )
        TvTextField(
            label = "Click action URL (optional) — opened when a ticker item is clicked",
            value = source.actionUrl,
            onValueChange = { onChange(source.copy(actionUrl = it.trim())) }
        )
    }
}

private data class TestResult(val message: String, val count: Int?)

// ----------------------------------------------------------------- bottom slots

/** Bottom-bar slots: live scraped metrics next to the network speed. */
@Composable
fun SlotList(
    slots: List<MetricSlot>,
    onChange: (List<MetricSlot>) -> Unit,
    state: LauncherState,
    onLogin: (String) -> Unit
) {
    val colors = LocalLauncherColors.current
    var editingId by remember { mutableStateOf<String?>(null) }

    fun replace(updated: MetricSlot) =
        onChange(slots.map { if (it.id == updated.id) updated else it })

    fun move(index: Int, delta: Int) {
        val target = index + delta
        if (target !in slots.indices) return
        val list = slots.toMutableList()
        list.add(target, list.removeAt(index))
        onChange(list)
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(bottom = 6.dp)
    ) {
        TvButton(
            text = "+ P&L slot",
            onClick = {
                val slot = Presets.newSlot()
                onChange(slots + slot)
                editingId = slot.id
            },
            primary = true
        )
        TvButton(
            text = "+ Blank slot",
            onClick = {
                val slot = MetricSlot(label = "METRIC")
                onChange(slots + slot)
                editingId = slot.id
            }
        )
    }

    if (slots.isEmpty()) {
        Text(
            "No bottom-bar metrics yet. A slot can show broker P&L, margin, VIX or anything " +
                "you can scrape — it keeps the last good value when a fetch fails.",
            color = colors.textMuted,
            fontSize = 12.sp
        )
    }

    slots.forEachIndexed { index, slot ->
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TvButton(
                text = if (slot.enabled) "On" else "Off",
                onClick = { replace(slot.copy(enabled = !slot.enabled)) },
                primary = slot.enabled
            )
            Column(Modifier.weight(1f)) {
                Text(
                    slot.label.ifBlank { "Slot ${index + 1}" },
                    color = colors.text,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    slotSubtitle(slot),
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TvButton("◀", { move(index, -1) }, enabled = index > 0)
            TvButton("▶", { move(index, 1) }, enabled = index < slots.lastIndex)
            TvButton(
                text = if (editingId == slot.id) "Done" else "Edit",
                onClick = { editingId = if (editingId == slot.id) null else slot.id },
                primary = editingId == slot.id
            )
            TvButton("✕", { onChange(slots.filterNot { it.id == slot.id }) })
        }

        if (editingId == slot.id) {
            SlotForm(
                slot = slot,
                onChange = { updated -> replace(updated) },
                state = state,
                onLogin = onLogin
            )
        }
    }
}

private fun slotSubtitle(slot: MetricSlot): String {
    val auth = if (slot.auth == AuthMode.SESSION) " · session" else ""
    return "${slot.mode.name.lowercase()} · ${slot.url.ifBlank { "no url" }} · " +
        "${slot.refreshSeconds}s$auth"
}

@Composable
private fun SlotForm(
    slot: MetricSlot,
    onChange: (MetricSlot) -> Unit,
    state: LauncherState,
    onLogin: (String) -> Unit
) {
    val colors = LocalLauncherColors.current
    val scope = rememberCoroutineScope()
    var result by remember(slot.id) { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, top = 6.dp, bottom = 10.dp)
    ) {
        TvTextField(
            label = "Slot label (shown in the bottom bar)",
            value = slot.label,
            onValueChange = { onChange(slot.copy(label = it)) }
        )
        Spacer(Modifier.height(6.dp))
        TvTextField(
            label = "URL — a page or a JSON endpoint",
            value = slot.url,
            onValueChange = { onChange(slot.copy(url = it.trim())) }
        )
        Spacer(Modifier.height(6.dp))
        ModeSelector(slot.mode) { mode ->
            onChange(slot.copy(mode = mode, expression = if (slot.expression.isBlank()) {
                if (mode == SourceMode.JS) Presets.PNL_SNIPPET else ""
            } else {
                slot.expression
            }))
        }
        if (slot.mode != SourceMode.AUTO) {
            Spacer(Modifier.height(6.dp))
            TvTextField(
                label = expressionLabel(slot.mode),
                value = slot.expression,
                onValueChange = { onChange(slot.copy(expression = it)) },
                singleLine = false,
                minLines = if (slot.mode == SourceMode.JS) 6 else 2,
                monospace = true
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TvButton("Prefix", {
                onChange(slot.copy(prefix = if (slot.prefix.isEmpty()) "₹" else ""))
            }, primary = slot.prefix.isNotEmpty())
            TvButton("Suffix %", {
                onChange(slot.copy(suffix = if (slot.suffix.isEmpty()) "%" else ""))
            }, primary = slot.suffix.isNotEmpty())
            TvButton("Test slot", {
                result = "Fetching…"
                scope.launch {
                    val value = state.scrape.slot(slot)
                    result = (if (value.stale) "stale: " else "value: ") + value.text +
                        (value.error?.let { "  (${it})" } ?: "")
                }
            }, primary = true)
        }
        result?.let {
            Text(it, color = colors.accentAlt, fontSize = 11.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(6.dp))
        AuthSelector(slot.auth, onChange = { onChange(slot.copy(auth = it)) }, onLogin = {
            onLogin(slot.url)
        })
        if (slot.auth == AuthMode.SESSION || slot.headers.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            TvTextField(
                label = "Extra headers, one per line (Authorization: enctoken …, X-API-Key: …)",
                value = slot.headers,
                onValueChange = { onChange(slot.copy(headers = it)) },
                singleLine = false,
                minLines = 2,
                monospace = true
            )
        }
        Spacer(Modifier.height(6.dp))
        StepperRow(
            label = "Refresh every",
            value = "${slot.refreshSeconds}s",
            onMinus = {
                onChange(slot.copy(refreshSeconds = (slot.refreshSeconds - 15).coerceAtLeast(15)))
            },
            onPlus = {
                onChange(slot.copy(refreshSeconds = (slot.refreshSeconds + 15).coerceAtMost(3600)))
            },
            note = "Bottom-bar slots poll in the background; 60s is a good default"
        )
        TvTextField(
            label = "Click action URL (optional)",
            value = slot.actionUrl,
            onValueChange = { onChange(slot.copy(actionUrl = it.trim())) }
        )
    }
}

// ----------------------------------------------------------------- shared bits

@Composable
fun ModeSelector(mode: SourceMode, onChange: (SourceMode) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Text("Extract with", color = LocalLauncherColors.current.text, fontSize = 14.sp)
        Spacer(Modifier.width(6.dp))
        SourceMode.values().forEach { option ->
            TvButton(
                text = when (option) {
                    SourceMode.AUTO -> "Auto"
                    SourceMode.CSS -> "CSS"
                    SourceMode.XPATH -> "XPath"
                    SourceMode.JS -> "JavaScript"
                },
                onClick = { onChange(option) },
                primary = mode == option
            )
        }
    }
}

@Composable
fun AuthSelector(auth: AuthMode, onChange: (AuthMode) -> Unit, onLogin: () -> Unit) {
    val colors = LocalLauncherColors.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(vertical = 4.dp)
    ) {
        Text("Auth", color = colors.text, fontSize = 14.sp)
        Spacer(Modifier.width(6.dp))
        TvButton("Public", { onChange(AuthMode.PUBLIC) }, primary = auth == AuthMode.PUBLIC)
        TvButton("Session", { onChange(AuthMode.SESSION) }, primary = auth == AuthMode.SESSION)
        if (auth == AuthMode.SESSION) {
            TvButton("Sign in…", onLogin)
            Text(
                "Cookies from the launcher's web view are sent with the request",
                color = colors.textMuted,
                fontSize = 10.sp
            )
        }
    }
}

private fun expressionLabel(mode: SourceMode): String = when (mode) {
    SourceMode.CSS -> "CSS selector for one item (e.g. table#gainers td.symbol)"
    SourceMode.XPATH -> "XPath expression (e.g. //table[@id='gainers']//tr/td[2])"
    SourceMode.JS -> "JavaScript — return a string, an array, or {label, value, change}"
    SourceMode.AUTO -> ""
}

// ----------------------------------------------------------------- session login

/**
 * Opens a site in a real WebView so the user can log in (Kite, broker consoles, a private
 * dashboard). Cookies stay in the launcher's WebView store and are attached to every
 * Session-mode fetch; they are never written into the exported layout JSON.
 */
@Composable
fun SessionLoginOverlay(url: String, onClose: () -> Unit) {
    val colors = LocalLauncherColors.current
    val target = remember(url) {
        val trimmed = url.trim()
        if (trimmed.startsWith("http")) trimmed else "https://$trimmed"
    }
    val host = remember(target) {
        runCatching { URI(target).host }.getOrNull().orEmpty().ifBlank { target }
    }
    val cookieCount by produceState(initialValue = 0, target) {
        while (true) {
            value = runCatching {
                CookieManager.getInstance().getCookie(target)
                    ?.split(';')
                    ?.count { it.isNotBlank() }
            }.getOrNull() ?: 0
            delay(2_000)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.95f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.92f)
                .fillMaxHeight(0.92f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background)
                .padding(20.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sign in", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text(host, color = colors.textMuted, fontSize = 12.sp)
                Spacer(Modifier.weight(1f))
                Text(
                    "$cookieCount cookie(s) stored",
                    color = if (cookieCount > 0) colors.accentAlt else colors.textMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.width(12.dp))
                TvButton("Done", onClose, primary = true)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "Log in below once. Session-mode sources and slots then send these cookies with " +
                    "every fetch, so an authenticated dashboard keeps working after a reboot.",
                color = colors.textMuted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(10.dp))
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White)
            ) {
                LoginWebView(url = target, modifier = Modifier.fillMaxSize())
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LoginWebView(url: String, modifier: Modifier) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(android.graphics.Color.WHITE)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.mediaPlaybackRequiresUserGesture = true
                webViewClient = WebViewClient()
                isFocusable = true
                isFocusableInTouchMode = true
                runCatching {
                    val cookies = CookieManager.getInstance()
                    cookies.setAcceptCookie(true)
                    cookies.setAcceptThirdPartyCookies(this, true)
                }
                loadUrl(url)
            }
        },
        update = { view ->
            if (view.url != url && view.tag != url) {
                view.tag = url
                view.loadUrl(url)
            }
        },
        onRelease = { view -> runCatching { view.destroy() } }
    )
}
