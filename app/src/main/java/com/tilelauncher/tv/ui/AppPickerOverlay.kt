package com.tilelauncher.tv.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.LauncherState

@Composable
fun AppPickerOverlay(
    state: LauncherState,
    title: String,
    multiSelect: Boolean,
    preselected: Set<String> = emptySet(),
    onCancel: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    val colors = LocalLauncherColors.current
    val apps = state.installedApps
    var selected by remember { mutableStateOf(preselected) }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.88f))) {
        Column(
            Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.86f)
                .clip(RoundedCornerShape(18.dp))
                .background(colors.background)
                .padding(24.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Text("${selected.size} selected", color = colors.textMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.height(14.dp))
            if (apps.isEmpty()) {
                Text(
                    "No launchable apps found on this device",
                    color = colors.textMuted,
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(14.dp))
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth().height(380.dp)
                ) {
                    items(count = apps.size, key = { apps[it].packageName }) { index ->
                        val app = apps[index]
                        val isSelected = app.packageName in selected
                        val bitmap = remember(app.packageName) { state.apps.icon(app.packageName) }
                        TvTile(
                            modifier = Modifier.fillMaxWidth().height(96.dp),
                            containerColor = if (isSelected) colors.accent.copy(alpha = 0.32f) else colors.surface,
                            borderColor = if (isSelected) colors.accent else colors.focusRing,
                            onClick = {
                                selected = when {
                                    multiSelect -> if (isSelected) selected - app.packageName
                                    else selected + app.packageName
                                    else -> setOf(app.packageName)
                                }
                            }
                        ) {
                            Column(
                                modifier = Modifier.fillMaxSize().padding(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = app.label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxWidth(0.42f).aspectRatio(1f)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    app.label,
                                    color = colors.text,
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TvButton("Cancel", onCancel)
                Spacer(Modifier.width(4.dp))
                TvButton(
                    text = "Add",
                    onClick = { if (selected.isNotEmpty()) onConfirm(selected.toList()) },
                    primary = true,
                    enabled = selected.isNotEmpty()
                )
            }
        }
    }
}
