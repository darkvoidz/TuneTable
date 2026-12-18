package com.darkvoidz.tunetable.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.ui.theme.Accent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.draw.drawBehind
import com.darkvoidz.tunetable.ui.theme.AccentStyle
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.darkvoidz.tunetable.ui.haptics.Haptic
import com.darkvoidz.tunetable.ui.haptics.rememberHaptics

/**
 * TuneTable's switch, dressed by the app's style: in Neon a thin accent outline
 * with a lit dot that slides across, in every other style a track filled with
 * the accent's gradient and a white thumb. Either way the thumb stretches a
 * little toward where it is going while pressed.
 *
 * Plain drawing only — a track, a thumb, a shadow. Every settings page has a
 * column of these, and anything heavier per switch is paid that many times
 * over on every scroll frame.
 *
 * It takes Material3's `Switch` call shape so a settings row adopts it by name
 * alone. [thumbContent] and [colors] are accepted and ignored: on is iOS green
 * whatever the theme's accent — the one place the platform keeps its own
 * colour, and the reason it reads as a switch.
 *
 * A null [onCheckedChange] makes it a read-out, the way M3's does: the row
 * around it owns the tap.
 *
 * Interactive, it takes up M3's 48dp touch target around the drawn capsule, as
 * M3's does. The settings rows were spaced around that height — a sub-row has
 * no top padding of its own — and without it they close up on each other.
 *
 * It buzzes when [checked] flips rather than when it is tapped: most rows also
 * toggle from their own `onClick`, which never passes through here, and the
 * value changing is the one thing every path has in common.
 */
@Composable
fun IosSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") thumbContent: (@Composable () -> Unit)? = null,
    enabled: Boolean = true,
    @Suppress("UNUSED_PARAMETER") colors: SwitchColors? = null,
) {
    // Minimal: the state as a word, on in the accent and off in grey.
    if (com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.minimal) {
        androidx.compose.material3.Text(
            androidx.compose.ui.res.stringResource(
                if (checked) com.darkvoidz.tunetable.R.string.turntable_on else com.darkvoidz.tunetable.R.string.turntable_off,
            ).lowercase(),
            fontSize = 15.sp,
            color = if (checked && enabled) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f)
            },
            modifier = modifier
                .then(
                    if (onCheckedChange != null && enabled) {
                        Modifier.clickable { onCheckedChange(!checked) }
                    } else {
                        Modifier
                    },
                )
                .padding(horizontal = 4.dp, vertical = 12.dp),
        )
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val position by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 700f),
        label = "iosSwitchThumb",
    )
    val stretch by animateFloatAsState(
        targetValue = if (pressed) 1.18f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 900f),
        label = "iosSwitchStretch",
    )
    val ltr = LocalLayoutDirection.current == LayoutDirection.Ltr
    // Neon draws in lines, so its switch is an outline with a lit dot; every
    // other style fills the track with the accent's gradient.
    val outlined = Accent.style == AccentStyle.NEON
    // Panorama: the square toggle of the Metro look — an outlined box filling
    // with the accent behind a solid bar of a thumb.
    val panorama = com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.on
    // Deep's switch takes its icon circles' colours — the accent's dark fill
    // with a pale accent thumb — rather than the bright gradient.
    val deep = Accent.style == AccentStyle.DEEP
    val deepFill = Accent.Fill
    val deepThumb = Accent.Icon
    val start = Accent.Start
    val end = Accent.End
    val ink = MaterialTheme.colorScheme.onSurface
    val offThumb = if (dark) Color(0xFF8A8592) else Color(0xFFB4AFBB)

    val haptics = rememberHaptics()
    // Skips the first run, so a switch scrolling into view stays quiet.
    var settled by remember { mutableStateOf(false) }
    LaunchedEffect(checked) {
        if (settled) haptics.play(if (checked) Haptic.ToggleOn else Haptic.ToggleOff)
        settled = true
    }

    Box(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .then(
                if (onCheckedChange != null) {
                    Modifier.minimumInteractiveComponentSize().toggleable(
                        value = checked,
                        enabled = enabled,
                        interactionSource = interaction,
                        indication = null,
                        role = Role.Switch,
                        onValueChange = onCheckedChange,
                    )
                } else {
                    Modifier
                },
            )
            .size(TrackWidth, TrackHeight)
            .drawBehind {
                val r = CornerRadius(size.height / 2f)
                val on = position.coerceIn(0f, 1f)
                if (panorama) {
                    val stroke = 2.dp.toPx()
                    val gap = 4.dp.toPx()
                    drawRect(
                        lerp(ink.copy(alpha = 0.55f), ink, on),
                        topLeft = Offset(stroke / 2f, stroke / 2f),
                        size = Size(size.width - stroke, size.height - stroke),
                        style = Stroke(stroke),
                    )
                    if (on > 0f) {
                        drawRect(
                            start,
                            topLeft = Offset(stroke + gap, stroke + gap),
                            size = Size((size.width - (stroke + gap) * 2) * on, size.height - (stroke + gap) * 2),
                        )
                    }
                } else if (outlined) {
                    val stroke = 1.5.dp.toPx()
                    val inset = stroke / 2f
                    drawRoundRect(start.copy(alpha = 0.14f * on), cornerRadius = r)
                    drawRoundRect(
                        lerp(ink.copy(alpha = 0.28f), start, on),
                        topLeft = Offset(inset, inset),
                        size = Size(size.width - stroke, size.height - stroke),
                        cornerRadius = CornerRadius(size.height / 2f - inset),
                        style = Stroke(stroke),
                    )
                } else {
                    // Off: a quiet dark track with a hairline. On: the gradient,
                    // and a faint halo of it around the track.
                    drawRoundRect(ink.copy(alpha = if (dark) 0.10f else 0.12f), cornerRadius = r)
                    drawRoundRect(
                        ink.copy(alpha = 0.08f * (1f - on)),
                        cornerRadius = r,
                        style = Stroke(1.dp.toPx()),
                    )
                    if (deep) {
                        if (on > 0f) drawRoundRect(deepFill, cornerRadius = r, alpha = on)
                    } else if (on > 0f) {
                        val halo = 3.dp.toPx()
                        drawRoundRect(
                            Brush.horizontalGradient(listOf(start, end)),
                            topLeft = Offset(-halo, -halo),
                            size = Size(size.width + halo * 2, size.height + halo * 2),
                            cornerRadius = CornerRadius(size.height / 2f + halo),
                            alpha = 0.18f * on,
                        )
                        drawRoundRect(Brush.horizontalGradient(listOf(start, end)), cornerRadius = r, alpha = on)
                    }
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        val thumb = if (panorama) PanoramaThumb else if (outlined) OutlinedThumb else FilledThumb
        Box(
            Modifier
                .graphicsLayer {
                    val pad = if (panorama) 0.dp else ThumbPadding
                    val travel = (TrackWidth - thumb - pad * 2).toPx()
                    val x = pad.toPx() + travel * position
                    translationX = if (ltr) x else -x
                    // Grows from the edge it is leaving, so the stretch reads
                    // as reaching toward the other side.
                    transformOrigin = TransformOrigin(if (checked == ltr) 1f else 0f, 0.5f)
                    scaleX = if (panorama) 1f else stretch
                }
                .then(if (panorama) Modifier.size(PanoramaThumbWidth, TrackHeight) else Modifier.size(thumb))
                .drawBehind {
                    val on = position.coerceIn(0f, 1f)
                    val radius = size.minDimension / 2f
                    if (panorama) {
                        drawRect(ink)
                    } else if (outlined) {
                        // The lit dot: plain accent, no glow around it.
                        drawCircle(lerp(ink.copy(alpha = 0.45f), start, on), radius = radius)
                    } else {
                        drawCircle(lerp(offThumb, if (deep) deepThumb else Accent.OnBrush, on), radius = radius)
                    }
                },
        )
    }
}

private val TrackWidth = 52.dp
private val PanoramaThumbWidth = 12.dp
private val PanoramaThumb = 12.dp
private val TrackHeight = 30.dp
private val FilledThumb = 22.dp
private val OutlinedThumb = 19.dp
private val ThumbPadding = 4.dp
