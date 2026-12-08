package com.tilelauncher.tv.ui

import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.tilelauncher.tv.data.AlertItem
import com.tilelauncher.tv.data.Alerts
import com.tilelauncher.tv.data.DeviceStatus
import com.tilelauncher.tv.data.MarketSession
import com.tilelauncher.tv.data.MarketSessionInfo
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Docked status strip: network, Bluetooth, attached keyboard/mouse, market sessions,
 * alert count, clock, and the shortcuts a trader reaches for (All apps, Settings, refresh).
 */
@Composable
fun StatusBar(
    showClock: Boolean,
    clockSeconds: Boolean,
    sessions: List<String>,
    refreshBusy: Boolean,
    onOpenAlerts: () -> Unit,
    onOpenAllApps: () -> Unit,
    onOpenSettings: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    val alerts = Alerts.items
    val device by produceState(initialValue = DeviceStatus.snapshot(context)) {
        while (true) {
            value = DeviceStatus.snapshot(context)
            delay(5_000)
        }
    }
    val marketSessions by produceState(initialValue = MarketSession.snapshot(sessions)) {
        while (true) {
            value = MarketSession.snapshot(sessions)
            delay(30_000)
        }
    }
    val network = device.network

    Row(
        modifier = modifier.fillMaxWidth().height(30.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        StatusChip(
            text = if (network.connected) {
                "${network.label} ${network.detail}".trim()
            } else {
                "Offline"
            },
            dotColor = if (network.connected) colors.accentAlt else colors.down,
            bars = network.bars
        )
        if (device.bluetooth.available) {
            StatusChip(
                text = if (device.bluetooth.on) "Bluetooth" else "BT off",
                dotColor = if (device.bluetooth.on) colors.accent else colors.textMuted
            )
        }
        if (device.keyboard) StatusChip(text = "Keyboard")
        if (device.mouse) StatusChip(text = "Mouse")

        marketSessions.forEach { session -> MarketChip(session) }

        StatusChip(
            text = if (alerts.isEmpty()) "Alerts" else "Alerts ${alerts.size}",
            dotColor = if (alerts.isEmpty()) null else colors.down,
            active = alerts.isNotEmpty(),
            onClick = onOpenAlerts
        )
        StatusChip(text = "Apps", onClick = onOpenAllApps)
        StatusChip(text = "Settings", onClick = onOpenSettings)
        StatusChip(
            text = if (refreshBusy) "Refreshing…" else "Refresh",
            dotColor = if (refreshBusy) colors.accent else colors.accentAlt,
            onClick = onRefresh
        )

        Spacer(Modifier.weight(1f))
        if (showClock) {
            val clock = rememberClock(clockSeconds)
            Text(
                clock.first,
                color = colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.sp
            )
            Text(
                clock.second,
                color = colors.textMuted,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 8.dp)
            )
        }
    }
}

@Composable
private fun MarketChip(session: MarketSessionInfo) {
    val colors = LocalLauncherColors.current
    StatusChip(
        text = "${session.label} ${if (session.open) "OPEN" else "CLOSED"}",
        dotColor = if (session.open) colors.up else colors.textMuted,
        active = session.open
    )
}

@Composable
private fun rememberClock(withSeconds: Boolean): Pair<String, String> {
    val now by produceState(initialValue = Date()) {
        while (true) {
            value = Date()
            delay(if (withSeconds) 1_000 else 10_000)
        }
    }
    val timeFormat = remember(withSeconds) {
        SimpleDateFormat(if (withSeconds) "HH:mm:ss" else "HH:mm", Locale.getDefault())
    }
    val dateFormat = remember { SimpleDateFormat("EEE d MMM", Locale.getDefault()) }
    return timeFormat.format(now) to dateFormat.format(now)
}

@Composable
internal fun StatusChip(
    text: String,
    dotColor: Color? = null,
    bars: Int = 0,
    active: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = LocalLauncherColors.current
    var focused by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }
    val currentClick by rememberUpdatedState(onClick)
    val shape = RoundedCornerShape(8.dp)

    Row(
        modifier = Modifier
            .clip(shape)
            .background(
                if (active) colors.down.copy(alpha = 0.16f) else colors.surface.copy(alpha = 0.55f)
            )
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) colors.focusRing else colors.divider,
                shape = shape
            )
            .then(
                if (onClick == null) {
                    Modifier
                } else {
                    Modifier
                        .focusRequester(focus)
                        .onFocusChanged { focused = it.isFocused }
                        .focusable()
                        .pointerTap {
                            runCatching { focus.requestFocus() }
                            currentClick?.invoke()
                        }
                        .onKeyEvent { event ->
                            if (event.type == KeyEventType.KeyUp && isSelectKey(event.key)) {
                                currentClick?.invoke()
                                true
                            } else {
                                false
                            }
                        }
                }
            )
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (dotColor != null) {
            Box(Modifier.size(7.dp).clip(CircleShape).background(dotColor))
        }
        if (bars > 0) {
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                repeat(3) { index ->
                    Box(
                        Modifier
                            .width(3.dp)
                            .height((4 + index * 3).dp)
                            .clip(RoundedCornerShape(1.dp))
                            .background(if (index < bars) colors.accentAlt else colors.divider)
                    )
                }
            }
        }
        Text(
            text = text,
            color = if (onClick != null) colors.text else colors.textMuted,
            fontSize = 11.sp,
            letterSpacing = 0.4.sp,
            maxLines = 1
        )
    }
}

/** Panel opened from the Alerts chip: active notifications, dismiss, and notification access. */
@Composable
fun AlertsOverlay(
    onOpenApp: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalLauncherColors.current
    val context = LocalContext.current
    val alerts = Alerts.items
    val enabled by produceState(initialValue = alertsEnabled(context)) {
        while (true) {
            value = alertsEnabled(context)
            delay(3_000)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.85f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.8f)
                .fillMaxHeight(0.86f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Alerts", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(10.dp))
                Text(
                    if (enabled) "${alerts.size} active" else "access off",
                    color = colors.textMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.weight(1f))
                TvButton(
                    text = "Dismiss all",
                    onClick = { Alerts.dismissAll() },
                    enabled = alerts.isNotEmpty()
                )
                Spacer(Modifier.width(8.dp))
                TvButton("Close", onClose)
            }
            Spacer(Modifier.height(14.dp))

            if (!enabled) {
                Text(
                    "The launcher can read notifications only after you allow notification access.",
                    color = colors.textMuted,
                    fontSize = 13.sp
                )
                Spacer(Modifier.height(10.dp))
                TvButton(
                    text = "Open notification access settings",
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    primary = true
                )
            } else if (alerts.isEmpty()) {
                Text("No active notifications", color = colors.textMuted, fontSize = 14.sp)
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(alerts, key = { it.key }) { alert ->
                        AlertRow(
                            alert = alert,
                            onClick = {
                                onOpenApp(alert.packageName)
                                onClose()
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AlertRow(alert: AlertItem, onClick: () -> Unit) {
    val colors = LocalLauncherColors.current
    val time = remember(alert.time) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(alert.time))
    }
    TvTile(
        modifier = Modifier.fillMaxWidth(),
        containerColor = colors.surface,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    alert.app.uppercase(),
                    color = colors.accentAlt,
                    fontSize = 10.sp,
                    letterSpacing = 1.sp,
                    maxLines = 1
                )
                if (alert.title.isNotBlank()) {
                    Text(
                        alert.title,
                        color = colors.text,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (alert.text.isNotBlank()) {
                    Text(
                        alert.text,
                        color = colors.textMuted,
                        fontSize = 12.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Text(time, color = colors.textMuted, fontSize = 11.sp)
        }
    }
}

private fun alertsEnabled(context: Context): Boolean = runCatching {
    NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)
}.getOrDefault(false)
