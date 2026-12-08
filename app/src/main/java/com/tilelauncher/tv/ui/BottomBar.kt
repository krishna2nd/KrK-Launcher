package com.tilelauncher.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.data.BottomBarSettings
import com.tilelauncher.tv.data.DeviceStatus
import com.tilelauncher.tv.data.MetricSlot
import com.tilelauncher.tv.data.NetworkSpeed
import com.tilelauncher.tv.data.SlotValue
import com.tilelauncher.tv.data.SpeedSample
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Docked strip under the home grid: live download/upload speed plus the user's own
 * scraped metrics (broker P&L, margin, VIX, …).
 *
 * A slot whose scrape failed keeps showing its last good value with a *stale* tag and the
 * age in minutes, so a broken login never leaves a blank space during market hours.
 */
@Composable
fun BottomBar(
    settings: BottomBarSettings,
    values: Map<String, SlotValue>,
    onSlotClick: (MetricSlot) -> Unit,
    onConfigure: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    val speed by produceState(initialValue = SpeedSample()) {
        while (true) {
            value = NetworkSpeed.sample()
            delay(1_000)
        }
    }
    val network by produceState(initialValue = DeviceStatus.snapshot(context).network) {
        while (true) {
            value = DeviceStatus.snapshot(context).network
            delay(10_000)
        }
    }
    val slots = settings.slots.filter { it.enabled }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface.copy(alpha = 0.55f))
            .border(1.dp, colors.divider, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (settings.showNetworkSpeed) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    "↓",
                    color = colors.accentAlt,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    if (speed.available) NetworkSpeed.format(speed.rxPerSecond) else "n/a",
                    color = colors.text,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Text("↑", color = colors.accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(
                    if (speed.available) NetworkSpeed.format(speed.txPerSecond) else "n/a",
                    color = colors.textMuted,
                    fontSize = 12.sp,
                    maxLines = 1
                )
                Box(
                    Modifier.size(6.dp).clip(CircleShape).background(
                        if (network.connected) colors.accentAlt else colors.down
                    )
                )
                Text(
                    if (network.connected) network.label else "Offline",
                    color = colors.textMuted,
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
        }

        if (slots.isEmpty()) {
            Text(
                "No metrics yet — add a P&L or custom slot in Customize → Bottom bar",
                color = colors.textMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp)
            )
        }

        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            slots.forEach { slot ->
                SlotChip(
                    slot = slot,
                    value = values[slot.id],
                    onClick = { onSlotClick(slot) }
                )
            }
        }

        TvButton("Metrics", onConfigure)
    }
}

@Composable
private fun SlotChip(slot: MetricSlot, value: SlotValue?, onClick: () -> Unit) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val currentClick by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(8.dp)
    val text = value?.text ?: "…"
    val stale = value?.stale == true
    val age = value?.let { ageLabel(it.at) }

    Row(
        modifier = Modifier
            .clip(shape)
            .background(if (stale) colors.down.copy(alpha = 0.12f) else colors.surfaceElevated.copy(alpha = 0.6f))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.focusRing else colors.divider,
                shape = shape
            )
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .pointerTap {
                runCatching { focus.requestFocus() }
                currentClick()
            }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp && isSelectKey(event.key)) {
                    currentClick(); true
                } else {
                    false
                }
            }
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Text(
            slot.label.uppercase(),
            color = colors.textMuted,
            fontSize = 10.sp,
            letterSpacing = 0.6.sp,
            maxLines = 1
        )
        Text(
            text,
            color = when {
                value?.text == null -> colors.textMuted
                stale -> colors.down
                else -> colors.text
            },
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        if (stale && age != null) {
            Text(
                "stale $age",
                color = colors.down,
                fontSize = 9.sp,
                maxLines = 1
            )
        }
    }
}

private fun ageLabel(at: Long): String? {
    if (at <= 0) return null
    val minutes = ((System.currentTimeMillis() - at) / 60_000L).coerceAtLeast(0)
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        else -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(at))
    }
}
