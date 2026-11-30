package com.darkvoidz.tunetable.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.LocalCafe
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.BlurOn
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.Tune
import kotlin.math.abs
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.settings.VinylAmounts
import com.darkvoidz.tunetable.data.settings.VinylPreset
import com.darkvoidz.tunetable.data.settings.VinylSettings
import com.darkvoidz.tunetable.ui.components.IosSwitch
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentFill
import kotlin.math.roundToInt

/** Speed the 33⅓ setting plays at: Lo-fi's slowed tempo. 45 is the record's own speed. */

/** How far a finger drags, in pixels, to turn a knob from empty to full. */
private const val KNOB_DRAG_RANGE_PX = 420f

/** A knob's sweep, either side of straight up. */
private const val KNOB_SWEEP_DEGREES = 135f

/**
 * What the player's ☕ opens on a long press: the record's sound as a deck's
 * controls — four knobs, a 33⅓/45 switch, Lo-fi and the presets — on one
 * screen. Every amount and its explanation is a tap away, in the same sheet,
 * so changing the sound never leaves the song.
 */
@Composable
fun VinylQuickSheet() {
    var full by rememberSaveable { mutableStateOf(false) }
    AnimatedContent(targetState = full, label = "vinyl-sheet") { showFull ->
        if (showFull) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    IconButton(onClick = { full = false }) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.back),
                            tint = MaterialTheme.colorScheme.onBackground,
                        )
                    }
                    Text(
                        stringResource(R.string.vinyl_sound),
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                VinylSoundPage(contentPadding = PaddingValues(bottom = 32.dp))
            }
        } else {
            Deck(onAllSettings = { full = true })
        }
    }
}

@Composable
private fun Deck(onAllSettings: () -> Unit) {
    val preset by VinylSettings.preset.collectAsStateWithLifecycle()
    val amounts by VinylSettings.amounts.collectAsStateWithLifecycle()
    val on = preset != VinylPreset.OFF
    val onBackground = MaterialTheme.colorScheme.onBackground
    val muted = MaterialTheme.colorScheme.onSurfaceVariant

    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, bottom = 28.dp)) {
        // The switch, and what's playing through it.
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.vinyl_sound), fontWeight = FontWeight.Bold, fontSize = 20.sp, color = onBackground)
                Text(stringResource(presetLabel(preset)), style = MaterialTheme.typography.bodySmall, color = muted)
            }
            IosSwitch(checked = on, onCheckedChange = { VinylSettings.choose(if (it) VinylPreset.CLASSIC else VinylPreset.OFF) })
        }

        Spacer(Modifier.height(20.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Knob(R.string.vinyl_crackle, amounts.crackle) { a, v -> a.copy(crackle = v) }
            Knob(R.string.vinyl_warmth, amounts.warmth) { a, v -> a.copy(warmth = v) }
            Knob(R.string.vinyl_wobble, amounts.wobble) { a, v -> a.copy(wobble = v) }
            Knob(R.string.vinyl_echo, amounts.echo) { a, v -> a.copy(echo = v) }
        }

        Spacer(Modifier.height(20.dp))
        // The turntable's four speeds, the nearest one lit.
        Text(stringResource(R.string.vinyl_speed), color = muted, modifier = Modifier.padding(bottom = 8.dp))
        val nearest = com.darkvoidz.tunetable.data.settings.TURNTABLE_SPEEDS.minBy { abs(it.second - amounts.speed) }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(onBackground.copy(alpha = 0.07f))
                .padding(4.dp),
        ) {
            com.darkvoidz.tunetable.data.settings.TURNTABLE_SPEEDS.forEach { (label, speed) ->
                RpmOption(label, selected = nearest.second == speed, modifier = Modifier.weight(1f)) {
                    VinylSettings.adjust { it.copy(speed = speed) }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        // The sounds, three to a row; Lo-fi among them.
        val cards = listOf(
            Triple(VinylPreset.LIGHT, R.string.vinyl_light, presetIcon(VinylPreset.LIGHT)),
            Triple(VinylPreset.CLASSIC, R.string.vinyl_classic, presetIcon(VinylPreset.CLASSIC)),
            Triple(VinylPreset.WORN, R.string.vinyl_worn, presetIcon(VinylPreset.WORN)),
            Triple(VinylPreset.LOFI, R.string.vinyl_lofi, presetIcon(VinylPreset.LOFI)),
            Triple(VinylPreset.SLOWED, R.string.vinyl_slowed_short, presetIcon(VinylPreset.SLOWED)),
            Triple(VinylPreset.CUSTOM, R.string.vinyl_custom, presetIcon(VinylPreset.CUSTOM)),
        )
        cards.chunked(3).forEachIndexed { row, three ->
            if (row > 0) Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                three.forEach { (p, label, glyph) ->
                    val selected = p == preset
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) Accent.Fill.copy(alpha = 0.14f) else onBackground.copy(alpha = 0.06f))
                            .border(1.5.dp, if (selected) Accent.Fill else Color.Transparent, RoundedCornerShape(16.dp))
                            .clickable { if (p == VinylPreset.LOFI) VinylSettings.toggleLofi() else VinylSettings.choose(p) }
                            .padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(glyph, contentDescription = null, tint = if (selected) Accent.Icon else onBackground, modifier = Modifier.size(24.dp))
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(label), fontSize = 13.sp, color = onBackground, maxLines = 1)
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Text(
            stringResource(R.string.vinyl_all_settings) + " ›",
            color = Accent.Icon,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onAllSettings)
                .padding(horizontal = 12.dp, vertical = 8.dp),
        )
    }
}

/**
 * A preset's glyph, the same on the ☕ sheet and the full Vinyl Sound page so
 * the two read as one set of choices.
 */
internal fun presetIcon(p: VinylPreset): androidx.compose.ui.graphics.vector.ImageVector = when (p) {
    VinylPreset.OFF -> Icons.Rounded.DoNotDisturbOn
    VinylPreset.LIGHT -> Icons.Rounded.BlurOn
    VinylPreset.CLASSIC -> Icons.Rounded.Album
    VinylPreset.WORN -> Icons.Rounded.Waves
    VinylPreset.LOFI -> Icons.Outlined.LocalCafe
    VinylPreset.SLOWED -> Icons.Rounded.SlowMotionVideo
    VinylPreset.CUSTOM -> Icons.Rounded.Tune
}

internal fun presetLabel(p: VinylPreset): Int = when (p) {
    VinylPreset.OFF -> R.string.vinyl_off
    VinylPreset.LIGHT -> R.string.vinyl_light
    VinylPreset.CLASSIC -> R.string.vinyl_classic
    VinylPreset.WORN -> R.string.vinyl_worn
    VinylPreset.LOFI -> R.string.vinyl_lofi
    VinylPreset.SLOWED -> R.string.vinyl_slowed
    VinylPreset.CUSTOM -> R.string.vinyl_custom
}

@Composable
private fun RpmOption(label: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Accent.OnFill else MaterialTheme.colorScheme.onBackground,
        fontWeight = FontWeight.SemiBold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        modifier = modifier
            .clip(CircleShape)
            .then(if (selected) Modifier.accentFill(CircleShape) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 7.dp),
    )
}

/**
 * A deck's rotary control: drag up or right to turn it up, down or left to
 * turn it down, as hardware knobs on a screen usually work. The pointer sweeps
 * 270° and a ring of the accent fills behind it.
 */
@Composable
private fun Knob(label: Int, value: Float, change: (VinylAmounts, Float) -> VinylAmounts) {
    val current by rememberUpdatedState(value)
    var dragValue by remember { mutableFloatStateOf(value) }
    val name = stringResource(label)
    val track = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
    val fill = Accent.Fill
    val face = MaterialTheme.colorScheme.surfaceVariant
    val pointer = Accent.Icon
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(76.dp)) {
        Box(
            Modifier
                .size(68.dp)
                .semantics {
                    contentDescription = name
                    stateDescription = "${(value * 100).roundToInt()}%"
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { dragValue = current },
                    ) { change, delta ->
                        change.consume()
                        dragValue = (dragValue + (delta.x - delta.y) / KNOB_DRAG_RANGE_PX).coerceIn(0f, 1f)
                        val v = dragValue
                        VinylSettings.adjust { change(it, v) }
                    }
                },
        ) {
            Canvas(Modifier.matchParentSize()) {
                val stroke = 4.dp.toPx()
                val inset = stroke / 2
                val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                val start = 270f - KNOB_SWEEP_DEGREES
                drawArc(track, start, KNOB_SWEEP_DEGREES * 2, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                drawArc(fill, start, KNOB_SWEEP_DEGREES * 2 * value, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
                val faceRadius = size.minDimension / 2 - stroke * 2.2f
                drawCircle(
                    Brush.radialGradient(
                        listOf(face.copy(alpha = 1f), Color.Black.copy(alpha = 0.55f)),
                        center = Offset(center.x - faceRadius * 0.3f, center.y - faceRadius * 0.35f),
                        radius = faceRadius * 1.6f,
                    ),
                    radius = faceRadius,
                )
                rotate(-KNOB_SWEEP_DEGREES + value * KNOB_SWEEP_DEGREES * 2) {
                    drawLine(
                        pointer,
                        start = Offset(center.x, center.y - faceRadius + 6.dp.toPx()),
                        end = Offset(center.x, center.y - faceRadius * 0.35f),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(name, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}
