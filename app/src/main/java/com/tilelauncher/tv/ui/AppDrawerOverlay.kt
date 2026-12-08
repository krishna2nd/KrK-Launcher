package com.tilelauncher.tv.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState
import com.tilelauncher.tv.data.AppsRepository

/**
 * All Apps: every launchable app on the device, filterable by typing, showing the TV
 * (leanback) banner when the app ships one and its icon otherwise.
 *
 * OK launches the app, MENU adds it to the current home page.
 */
@Composable
fun AppDrawerOverlay(
    state: LauncherState,
    onLaunch: (String) -> Unit,
    onAddToHome: (String) -> Unit,
    onClose: () -> Unit
) {
    val colors = LocalLauncherColors.current
    var query by remember { mutableStateOf("") }
    val apps = state.installedApps
    val filtered = remember(apps, query) {
        val needle = query.trim()
        if (needle.isEmpty()) {
            apps
        } else {
            apps.filter {
                it.label.contains(needle, ignoreCase = true) ||
                    it.packageName.contains(needle, ignoreCase = true)
            }
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.9f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.94f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background)
                .padding(22.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("All apps", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text(
                    "${filtered.size} of ${apps.size}",
                    color = colors.textMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "OK opens · MENU adds to this page",
                    color = colors.textMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.width(12.dp))
                TvButton("Close", onClose)
            }
            Spacer(Modifier.height(12.dp))
            TvTextField(
                label = "Search (type with a keyboard, or pick from the grid)",
                value = query,
                onValueChange = { query = it },
                modifier = Modifier.fillMaxWidth(0.6f)
            )
            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Text(
                    if (apps.isEmpty()) "No launchable apps found" else "No app matches \"$query\"",
                    color = colors.textMuted,
                    fontSize = 14.sp
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(filtered, key = { it.packageName }) { app ->
                        AppCard(
                            app = app,
                            state = state,
                            onClick = { onLaunch(app.packageName) },
                            onMenu = { onAddToHome(app.packageName) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppCard(
    app: AppsRepository.AppEntry,
    state: LauncherState,
    onClick: () -> Unit,
    onMenu: () -> Unit
) {
    val colors = LocalLauncherColors.current
    val banner = remember(app.packageName) { state.apps.banner(app.packageName) }
    val icon = remember(app.packageName) { state.apps.icon(app.packageName) }

    TvTile(
        modifier = Modifier.fillMaxWidth().height(104.dp),
        containerColor = colors.surface,
        onClick = onClick,
        onMenu = onMenu
    ) { focused ->
        Box(Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (banner != null) {
                    Image(
                        bitmap = banner,
                        contentDescription = app.label,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(16f / 9f)
                            .clip(RoundedCornerShape(6.dp))
                    )
                } else if (icon != null) {
                    Image(
                        bitmap = icon,
                        contentDescription = app.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(44.dp)
                    )
                } else {
                    Box(
                        Modifier.size(44.dp).clip(RoundedCornerShape(10.dp))
                            .background(colors.surfaceElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            app.label.take(1).uppercase(),
                            color = colors.text,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    app.label,
                    color = colors.text,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
            }
            if (focused) {
                Text(
                    "MENU +",
                    color = colors.textMuted,
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp)
                )
            }
        }
    }
}
