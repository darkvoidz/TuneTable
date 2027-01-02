/*
 * TuneTable
 * Copyright (C) 2026 darkvoidz
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 */
package com.darkvoidz.tunetable.visualiser

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.settings.AppSettings
import kotlinx.coroutines.delay
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import kotlin.math.cos
import kotlin.math.sin

/**
 * What dock mode knows about itself across the app: whether its page is up,
 * and whether it was closed by hand since the phone was last plugged in, so
 * it doesn't come straight back.
 */
object DockState {
    @Volatile var open = false
    @Volatile var dismissed = false
}

/** Whether the phone is on a charger dock mode is set to start on ("any" or "wireless"). */
fun dockCharging(context: Context, mode: String = AppSettings.visualiserCharging.value): Boolean {
    if (mode == "off") return false
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return false
    val plugged = battery.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
    return when (mode) {
        "wireless" -> plugged == BatteryManager.BATTERY_PLUGGED_WIRELESS
        else -> plugged != 0
    }
}

private fun batteryPercent(context: Context): Int {
    val battery = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return -1
    val level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
    val scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
    return if (level < 0 || scale <= 0) -1 else level * 100 / scale
}

/**
 * Dock mode's own screen: a big clock, the cover, the song and the lyric being
 * sung, dim, on a blur of the cover. On its side the cover sits left of the
 * rest; upright they stack. The whole screen drifts a few pixels each minute
 * so nothing stays in one place long enough to burn in, and a tap brings up
 * play/pause and skip for a few seconds.
 *
 * [clockOnly] leaves out the song: just the clock and date.
 */
@Composable
fun DockScreen(
    song: Song?,
    playing: Boolean,
    positionMs: () -> Long,
    durationMs: () -> Long,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    clockOnly: Boolean = false,
) {
    val context = LocalContext.current
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var battery by remember { mutableIntStateOf(batteryPercent(context)) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            tick++
            if (tick % 30 == 0) battery = batteryPercent(context)
            delay(1_000)
        }
    }
    val nightDim by AppSettings.dockNightDim.collectAsStateWithLifecycle()
    val hour = remember(now / 60_000) { Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.HOUR_OF_DAY) }
    val dim = if (nightDim && (hour >= 22 || hour < 7)) 0.55f else 1f
    // A slow drift, a new spot each minute.
    val minute = (now / 60_000).toInt()
    val driftX = (sin(minute * 0.7) * 12).dp
    val driftY = (cos(minute * 0.9) * 10).dp

    var controlsAt by remember { mutableLongStateOf(0L) }
    val controlsShown = now - controlsAt < 4_000

    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val time = remember(minute, is24) {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        if (is24) "%d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
        else "%d:%02d".format(((cal.get(Calendar.HOUR) + 11) % 12) + 1, cal.get(Calendar.MINUTE))
    }
    val dateLine = if (battery >= 0) context.getString(R.string.dock_date_charging, dayMonth(now), battery) else dayMonth(now)
    val lyric = if (clockOnly) null else VisualiserLyrics.at(VisualiserLyrics.lines, positionMs())
    val lines: Pair<String, String>? = lyric ?: song?.let { it.albumName?.takeIf(String::isNotBlank)?.let { a -> a to "" } }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(Unit) { detectTapGestures { controlsAt = System.currentTimeMillis(); now = controlsAt } },
    ) {
        if (!clockOnly && song?.thumbnailUrl != null) {
            AsyncImage(
                model = song.thumbnailUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.3f; scaleY = 1.3f; alpha = 0.38f * dim }
                    .blur(60.dp),
            )
        }
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .offset(driftX, driftY)
                .graphicsLayer { alpha = dim },
        ) {
            val wide = maxWidth > maxHeight
            val boxW = maxWidth
            val boxH = maxHeight
            val white = Color.White
            val clock: @Composable (Float) -> Unit = { size ->
                Text(time, color = white.copy(alpha = 0.86f), fontSize = size.sp, fontWeight = FontWeight.ExtraLight, maxLines = 1)
                Text(dateLine, color = white.copy(alpha = 0.6f), fontSize = 14.sp, maxLines = 1)
            }
            val songBlock: @Composable (TextAlign) -> Unit = { align ->
                if (song != null) {
                    Text(song.title, color = white, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth())
                    Text(song.artist, color = white.copy(alpha = 0.65f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth())
                    if (lines != null) {
                        Spacer(Modifier.height(14.dp))
                        Text(lines.first, color = white.copy(alpha = 0.92f), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = align, modifier = Modifier.fillMaxWidth())
                        if (lines.second.isNotBlank()) Text(lines.second, color = white.copy(alpha = 0.35f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = align, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            val cover: @Composable (Dp) -> Unit = { size ->
                if (song?.thumbnailUrl != null) {
                    AsyncImage(
                        model = song.thumbnailUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(size)
                            .shadow(24.dp, RoundedCornerShape(18.dp))
                            .clip(RoundedCornerShape(18.dp)),
                    )
                }
            }
            when {
                clockOnly || song == null -> Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) { clock(if (wide) 120f else 96f) }
                wide -> Row(
                    Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 32.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (song.thumbnailUrl != null) {
                        cover(minOf(boxH - 64.dp, 280.dp))
                        Spacer(Modifier.width(36.dp))
                    }
                    Column(Modifier.weight(1f)) {
                        clock(80f)
                        Spacer(Modifier.height(20.dp))
                        songBlock(TextAlign.Start)
                        Spacer(Modifier.height(16.dp))
                        ProgressLine(positionMs, durationMs)
                    }
                }
                else -> Column(
                    Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 64.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    clock(84f)
                    Spacer(Modifier.weight(1f))
                    cover(minOf(boxW - 120.dp, 260.dp))
                    Spacer(Modifier.height(26.dp))
                    songBlock(TextAlign.Center)
                    Spacer(Modifier.weight(1f))
                }
            }
        }
        AnimatedVisibility(
            visible = controlsShown && song != null,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(400)),
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp),
        ) {
            Row(
                Modifier.clip(CircleShape).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockControl(Icons.Rounded.SkipPrevious, 30.dp) { controlsAt = System.currentTimeMillis(); onPrevious() }
                DockControl(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 40.dp) { controlsAt = System.currentTimeMillis(); onPlayPause() }
                DockControl(Icons.Rounded.SkipNext, 30.dp) { controlsAt = System.currentTimeMillis(); onNext() }
            }
        }
    }
}

private fun dayMonth(now: Long): String =
    android.text.format.DateFormat.format(
        android.text.format.DateFormat.getBestDateTimePattern(java.util.Locale.getDefault(), "EEEEdMMMM"),
        now,
    ).toString()

@Composable
private fun ProgressLine(positionMs: () -> Long, durationMs: () -> Long) {
    val d = durationMs()
    val f = if (d > 0) (positionMs().toFloat() / d).coerceIn(0f, 1f) else 0f
    Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f))) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(f).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
    }
}

@Composable
private fun DockControl(icon: ImageVector, size: Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size + 18.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size))
    }
}
