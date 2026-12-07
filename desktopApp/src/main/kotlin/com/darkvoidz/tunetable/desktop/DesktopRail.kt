package com.darkvoidz.tunetable.desktop

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.darkvoidz.tunetable.data.model.ROW_ART_PX
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentFill

/** How wide the TuneTable layout's right rail is. */
internal val DESKTOP_RAIL_WIDTH: Dp = 316.dp

/** The narrowest window that still has room for the rail beside the sidebar and the page. */
internal val DESKTOP_RAIL_MIN_WINDOW: Dp = 1180.dp

/**
 * The TuneTable layout's right rail, on every page: what is playing, in a card lit by the accent,
 * and what is up next, the playing song lit as the style lights a selection.
 */
@Composable
internal fun DesktopRail(
    song: Song?,
    isPlaying: Boolean,
    queue: List<Song>,
    queueIndex: Int,
    onOpenNowPlaying: () -> Unit,
    onOpenQueue: () -> Unit,
    onJumpTo: (Int) -> Unit,
) {
    val outline = DesktopLook.outline
    Column(
        Modifier
            .width(DESKTOP_RAIL_WIDTH)
            .fillMaxHeight()
            .background(DesktopLook.panel)
            .drawBehind {
                drawRect(outline ?: Color.White.copy(alpha = 0.07f), size = Size(1.dp.toPx(), size.height))
            }
            .padding(start = 18.dp, end = 16.dp, top = 16.dp),
    ) {
        Text("Currently playing", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(10.dp))
        if (song == null) {
            Text(
                "Play something and it shows here",
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        } else {
            DesktopRailNowCard(song, isPlaying, onOpenNowPlaying)
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Up next", fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(
                "Queue ›",
                color = DesktopSecondary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onOpenQueue).padding(4.dp),
            )
        }
        val start = queueIndex.coerceAtLeast(0)
        val ahead = if (queue.isEmpty()) emptyList() else queue.subList(start.coerceAtMost(queue.size), minOf(queue.size, start + RAIL_QUEUE_AHEAD))
        if (ahead.isEmpty()) {
            Text("Nothing queued", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            itemsIndexed(ahead, key = { offset, item -> "${start + offset}:${item.videoId}" }) { offset, item ->
                DesktopRailRow(item, playing = offset == 0, onClick = { onJumpTo(start + offset) })
            }
        }
    }
}

/** The rail's card for the song that is playing: the cover round, between two moving meters. */
@Composable
private fun DesktopRailNowCard(song: Song, isPlaying: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val outline = DesktopLook.outline
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(railCardBrush())
            .then(
                if (outline != null) Modifier.border(1.dp, outline, shape)
                else Modifier.border(1.dp, Color.White.copy(alpha = 0.10f), shape),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DesktopRailMeter(isPlaying, seed = 1)
            DesktopArtwork(
                song.thumbnailUrl,
                Modifier
                    .size(84.dp)
                    .clip(CircleShape)
                    .border(5.dp, Color.White.copy(alpha = 0.08f), CircleShape),
                px = ROW_ART_PX * 2,
            )
            DesktopRailMeter(isPlaying, seed = 2)
        }
        Spacer(Modifier.height(12.dp))
        Text(song.title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleMedium)
        Text(song.artist, color = DesktopSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
    }
}

/** The card's fill in the style in force. */
private fun railCardBrush(): Brush = when {
    DesktopLook.outline != null -> Brush.linearGradient(listOf(Color.Black, Color.Black))
    DesktopLook.none || DesktopLook.graphite -> Brush.linearGradient(listOf(Color.White.copy(alpha = 0.08f), Color.White.copy(alpha = 0.05f)))
    DesktopLook.coverLit -> Brush.linearGradient(listOf(DesktopLook.ambientPrimary.copy(alpha = 0.35f), DesktopLook.ambientSecondary.copy(alpha = 0.30f)))
    else -> Brush.linearGradient(listOf(Accent.Start.copy(alpha = 0.22f), Accent.End.copy(alpha = 0.22f)))
}

/** Nine bars that rise and fall while the song plays, and rest low while it is paused. */
@Composable
private fun DesktopRailMeter(isPlaying: Boolean, seed: Int) {
    val heights = remember(seed) { List(RAIL_METER_BARS) { i -> 0.25f + ((i * 37 + seed * 53) % 70) / 100f } }
    val transition = rememberInfiniteTransition(label = "railMeter")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(RAIL_METER_MS), RepeatMode.Reverse),
        label = "railMeterPhase",
    )
    val reduceAnimation by DesktopPlayerSettings.reduceAnimation.collectAsState()
    Box(
        Modifier
            .width((RAIL_METER_BARS * 5).dp)
            .height(36.dp)
            .drawBehind {
                val step = size.width / RAIL_METER_BARS
                val bar = 3.dp.toPx()
                heights.forEachIndexed { i, base ->
                    val live = if (isPlaying && !reduceAnimation) {
                        val swing = if (i % 2 == 0) phase else 1f - phase
                        (base * (0.55f + 0.45f * swing)).coerceIn(0.15f, 1f)
                    } else {
                        base * 0.35f
                    }
                    val h = size.height * live
                    drawRoundRect(
                        Color.White.copy(alpha = if (i < RAIL_METER_BARS / 2) 0.9f else 0.45f),
                        topLeft = Offset(i * step, (size.height - h) / 2f),
                        size = Size(bar, h),
                        cornerRadius = CornerRadius(bar / 2f),
                    )
                }
            },
    )
}

/** One song in the rail's Up next: the playing one lit in the accent. */
@Composable
private fun DesktopRailRow(song: Song, playing: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val ink = if (playing) Accent.OnFill else Color.White
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(if (playing) Modifier.accentFill(shape) else Modifier.background(Color.White.copy(alpha = 0.04f)))
            .desktopHoverWash()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopArtwork(song.thumbnailUrl, Modifier.size(40.dp).clip(RoundedCornerShape(8.dp)), px = ROW_ART_PX)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = ink, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(song.artist, color = ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
    }
}

private const val RAIL_QUEUE_AHEAD = 30
private const val RAIL_METER_BARS = 9
private const val RAIL_METER_MS = 520
