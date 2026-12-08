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
import androidx.compose.runtime.remember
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
import com.tilelauncher.tv.data.Tile

@Composable
fun FolderOverlay(tile: Tile, state: LauncherState, onClose: () -> Unit) {
    val colors = LocalLauncherColors.current
    val apps = remember(tile.packages) {
        tile.packages.map { pkg -> pkg to state.apps.labelOf(pkg) }
    }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.86f))) {
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text(
                        tile.label.ifBlank { "Folder" },
                        color = colors.text,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text("${apps.size} apps", color = colors.textMuted, fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                TvButton("Close", onClose)
            }
            Spacer(Modifier.height(20.dp))
            if (apps.isEmpty()) {
                Text(
                    "This folder is empty — press MENU on it and Edit to add apps",
                    color = colors.textMuted,
                    fontSize = 14.sp
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(6),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxWidth().weight(1f)
                ) {
                    items(count = apps.size, key = { apps[it].first }) { index ->
                        val (pkg, label) = apps[index]
                        val bitmap = remember(pkg) { state.apps.icon(pkg) }
                        TvTile(
                            modifier = Modifier.fillMaxWidth().height(120.dp),
                            containerColor = colors.surface,
                            onClick = {
                                state.launch(pkg)
                                onClose()
                            }
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier.fillMaxSize().padding(8.dp)
                            ) {
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = label,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxWidth(0.4f).aspectRatio(1f)
                                    )
                                } else {
                                    Box(
                                        Modifier
                                            .fillMaxWidth(0.4f)
                                            .aspectRatio(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(colors.surfaceElevated)
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    label,
                                    color = colors.text,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
        }
    }
}
