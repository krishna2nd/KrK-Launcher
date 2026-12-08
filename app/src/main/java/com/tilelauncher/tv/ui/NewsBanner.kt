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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tilelauncher.tv.data.Headline

/**
 * The moving banner: headlines from every configured feed scroll continuously
 * across a strip at the top of the home screen.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NewsBanner(
    headlines: List<Headline>,
    extraLines: List<String>,
    speedDp: Float,
    modifier: Modifier = Modifier
) {
    val colors = LocalLauncherColors.current
    val ticker = (extraLines + headlines.map { "${it.source} · ${it.title}" })
        .filter { it.isNotBlank() }
        .joinToString(separator = "      •      ")
        .ifBlank { "No headlines yet — add RSS feeds in Customize → Banner" }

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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Color.White))
                Text("LIVE", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }
        Text(
            text = ticker,
            color = colors.text,
            fontSize = 15.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible,
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp)
                .basicMarquee(iterations = Int.MAX_VALUE, velocity = speedDp.dp, initialDelayMillis = 0)
        )
    }
}
