package com.tilelauncher.tv.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.data.TickerItem
import java.util.Locale

/**
 * The moving banner. Every ticker item (news headline, scraped quote, market price) is its
 * own chip, so up/down changes keep their colour while the strip scrolls.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewsBanner(
    items: List<TickerItem>,
    speedDp: Float,
    modifier: Modifier = Modifier,
    onOpenLink: (String) -> Unit = {}
) {
    val colors = LocalLauncherColors.current
    val visible = items.filter { it.text.isNotBlank() }.take(80)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.horizontalGradient(
                    listOf(
                        colors.accent.copy(alpha = 0.22f),
                        colors.surface.copy(alpha = 0.85f),
                        colors.accentAlt.copy(alpha = 0.16f)
                    )
                )
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(96.dp)
                .background(colors.down.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
                Text(
                    "LIVE",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }
        if (visible.isEmpty()) {
            Text(
                "No ticker items yet — add a source in Customize → Banner",
                color = colors.textMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(horizontal = 14.dp)
            )
        } else {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 14.dp)
                    .basicMarquee(
                        iterations = Int.MAX_VALUE,
                        velocity = speedDp.dp,
                        initialDelayMillis = 0
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                visible.forEachIndexed { index, item ->
                    if (index > 0) {
                        Text("•", color = colors.textMuted.copy(alpha = 0.7f), fontSize = 13.sp)
                    }
                    TickerChip(item = item, onOpenLink = onOpenLink)
                }
            }
        }
    }
}

@Composable
private fun TickerChip(item: TickerItem, onOpenLink: (String) -> Unit) {
    val colors = LocalLauncherColors.current
    val link = item.href
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
        modifier = Modifier
            .then(
                if (link != null) Modifier.pointerTap { onOpenLink(link) } else Modifier
            )
    ) {
        if (item.label.isNotBlank()) {
            Text(
                item.label,
                color = if (item.value.isNotBlank()) colors.textMuted else colors.text,
                fontSize = 14.sp,
                maxLines = 1
            )
        }
        if (item.value.isNotBlank()) {
            Text(
                item.value,
                color = colors.text,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
        val change = item.change
        if (change != null) {
            Text(
                text = String.format(Locale.US, "%+.2f%%", change),
                color = if (change >= 0) colors.up else colors.down,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}
