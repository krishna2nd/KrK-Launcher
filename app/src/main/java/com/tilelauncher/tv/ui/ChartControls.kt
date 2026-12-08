package com.tilelauncher.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Interval label -> TradingView resolution. */
internal val chartIntervals: List<Pair<String, String>> = listOf(
    "1m" to "1",
    "5m" to "5",
    "15m" to "15",
    "1h" to "60",
    "4h" to "240",
    "1D" to "D",
    "1W" to "W"
)

/** Style label -> TradingView style id (0 bars, 1 candles, 2 line, 3 area). */
internal val chartStyles: List<Pair<String, String>> = listOf(
    "Candles" to "1",
    "Bars" to "0",
    "Line" to "2",
    "Area" to "3"
)

/** Source label -> provider name stored in the widget. */
internal val chartProviders: List<String> = listOf("TradingView", "GoCharting")

/**
 * Shared chart settings: source, symbol, interval and style. Used both when creating a
 * chart tile and when re-editing one.
 */
@Composable
fun ChartControls(
    provider: String,
    onProviderChange: (String) -> Unit,
    symbol: String,
    onSymbolChange: (String) -> Unit,
    interval: String,
    onIntervalChange: (String) -> Unit,
    style: String,
    onStyleChange: (String) -> Unit
) {
    val colors = LocalLauncherColors.current

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Source", color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.width(70.dp))
        chartProviders.forEach { name ->
            TvButton(
                text = name,
                onClick = { onProviderChange(name) },
                primary = provider == name
            )
        }
    }
    TvTextField(
        label = "Symbol — NASDAQ:AAPL · BINANCE:BTCUSDT · NSE:NIFTY · BYBIT:BTCUSD",
        value = symbol,
        onValueChange = onSymbolChange,
        monospace = true
    )
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Interval", color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.width(70.dp))
        chartIntervals.forEach { (label, value) ->
            TvButton(
                text = label,
                onClick = { onIntervalChange(value) },
                primary = interval == value
            )
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text("Style", color = colors.textMuted, fontSize = 12.sp, modifier = Modifier.width(70.dp))
        chartStyles.forEach { (label, value) ->
            TvButton(
                text = label,
                onClick = { onStyleChange(value) },
                primary = style == value
            )
        }
    }
}
