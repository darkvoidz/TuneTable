package com.darkvoidz.tunetable.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.playback.PlaybackPosition
import com.darkvoidz.tunetable.ui.theme.Accent
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin

/**
 * How fast the platter turns compared with 33⅓, set by playback itself.
 *
 * 1 nearly all the time. The sleep timer's spin-down lowers it alongside the
 * music's own speed, so the record on screen winds down with the sound rather
 * than spinning on at full speed and then coasting from there.
 */
object PlatterSpeed {
    val factor = MutableStateFlow(1f)
}

/** One turn of a 33⅓ record, in milliseconds. */
private const val RPM_33_MS = 1800f

/** How far round the tonearm swings across the record, start to end of a song. */
private const val ARM_REST_DEG = -8f
private const val ARM_START_DEG = 14f
private const val ARM_END_DEG = 38f

/** One full drag round the record moves the song by this much. */
private const val SCRUB_MS_PER_TURN = 15_000f

/**
 * While the record is being turned, how often the song is moved to keep up
 * with it: often enough to hear it scrub, not so often that every seek is
 * dropped for the next before any sound comes out.
 */
private const val SCRUB_SEEK_EVERY_NS = 160_000_000L

/** Movements smaller than this aren't worth a seek of their own. */
private const val SCRUB_MIN_STEP_MS = 120L

/**
 * Turntable mode: the player's cover as the label of a record turning on a
 * platter, with a tonearm that tracks the song from the edge in towards the
 * label.
 *
 * The record turns at 33⅓ while playing and spins down to a stop when paused
 * (and back up on play), as a real platter does. Dragging the record round
 * scrubs: the needle lifts while the finger is on it, and the song follows
 * the record forwards and back as it turns.
 *
 * Drawn over the cover's own slot in the full player, in its place; it hands
 * back to the ordinary cover as the player collapses.
 */
@Composable
internal fun TurntableDeck(
    coverUrl: String?,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The record's angle, turned by the frame clock rather than an infinite
    // animation, so the platter can coast down and back up.
    val angle = remember { mutableStateOf(0f) }
    val speed = remember { Animatable(if (isPlaying) 1f else 0f) }
    LaunchedEffect(isPlaying) {
        speed.animateTo(if (isPlaying) 1f else 0f, tween(if (isPlaying) 700 else 1400, easing = LinearEasing))
    }
    val platter by PlatterSpeed.factor.collectAsState()
    val platterNow by rememberUpdatedState(platter)
    var dragging by remember { mutableStateOf(false) }
    // Where the drag is taking the song, while it is held.
    var scrubTo by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            // At rest: ask for no frames at all until the platter starts
            // again, rather than redrawing a record that isn't turning.
            if (speed.value == 0f) {
                last = 0L
                androidx.compose.runtime.snapshotFlow { speed.value }.first { it > 0f }
            }
            withFrameNanos { now ->
                if (last != 0L && !dragging) {
                    val dt = (now - last) / 1_000_000f
                    angle.value = (angle.value + 360f * dt / RPM_33_MS * speed.value * platterNow) % 360f
                }
                last = now
            }
        }
    }
    val currentSeek by rememberUpdatedState(onSeek)
    val currentDuration by rememberUpdatedState(durationMs)
    // The gesture below is set up once; read the playhead through this so a
    // new song's position object, not the first one, is what it starts from.
    val currentPosition by rememberUpdatedState(position)

    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val side = min(constraints.maxWidth, constraints.maxHeight).toFloat()
        val sideDp = with(androidx.compose.ui.platform.LocalDensity.current) { side.toDp() }
        // The plinth the platter sits in.
        Box(
            Modifier
                .size(sideDp)
                .shadow(14.dp, RoundedCornerShape(26.dp))
                .clip(RoundedCornerShape(26.dp)),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                drawRect(
                    Brush.linearGradient(
                        listOf(Color(0xFF2A2321), Color(0xFF141110)),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    ),
                )
            }
            val recordSide = sideDp * 0.84f
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(recordSide)
                    .pointerInput(Unit) {
                        // Scrubbing: the angle the finger has turned the record
                        // through, around its centre, becomes time — and the
                        // song follows it as it turns, not only when let go.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val centre = Offset(size.width / 2f, size.height / 2f)
                            var prev = atan2(down.position.y - centre.y, down.position.x - centre.x)
                            var turned = 0f
                            val startMs = currentPosition.positionMs
                            var started = false
                            var lastSeekAt = 0L
                            var lastSought = startMs
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val now = atan2(change.position.y - centre.y, change.position.x - centre.x)
                                var delta = now - prev
                                if (delta > PI) delta -= (2 * PI).toFloat()
                                if (delta < -PI) delta += (2 * PI).toFloat()
                                prev = now
                                if (!started && change.positionChange().getDistance() > 2f) started = true
                                if (started) {
                                    dragging = true
                                    turned += delta
                                    angle.value = (angle.value + delta * 180f / PI.toFloat()) % 360f
                                    val ms = (startMs + turned / (2 * PI).toFloat() * SCRUB_MS_PER_TURN).roundToLong()
                                        .coerceIn(0L, (currentDuration - 1000L).coerceAtLeast(0L))
                                    scrubTo = ms
                                    // Live: the song moves with the record.
                                    val nowNs = System.nanoTime()
                                    if (nowNs - lastSeekAt >= SCRUB_SEEK_EVERY_NS && kotlin.math.abs(ms - lastSought) >= SCRUB_MIN_STEP_MS) {
                                        currentSeek(ms)
                                        lastSeekAt = nowNs
                                        lastSought = ms
                                    }
                                    change.consume()
                                }
                            }
                            // Where it was let go, exactly.
                            if (started) scrubTo?.takeIf { it != lastSought }?.let(currentSeek)
                            dragging = false
                            scrubTo = null
                        }
                    }
                    .graphicsLayer { rotationZ = angle.value },
            ) {
                Record(coverUrl)
            }
            // The tonearm: lifted off while scrubbing, at rest when nothing
            // plays, otherwise tracking the song across the grooves.
            // Read while drawing, not here: the playhead moves many times a
            // second, and only the arm's angle needs to follow it.
            Tonearm(
                degrees = {
                    val fraction = if (durationMs > 0) (position.positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                    when {
                        dragging -> ARM_START_DEG - 4f
                        !isPlaying && position.positionMs == 0L -> ARM_REST_DEG
                        else -> ARM_START_DEG + (ARM_END_DEG - ARM_START_DEG) * fraction
                    }
                },
                lifted = dragging,
            )
            scrubTo?.let { ms ->
                Text(
                    text = "⟲ " + formatClock(ms),
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 10.dp)
                        .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                )
            }
        }
    }
}

/** The record: grooves, a sheen, and the cover as its label. */
@Composable
private fun Record(coverUrl: String?) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFF1C1C1C),
                    0.6f to Color(0xFF0B0B0B),
                    1f to Color(0xFF161616),
                    center = center,
                    radius = r,
                ),
                radius = r,
            )
            // Grooves.
            var g = r * 0.98f
            var i = 0
            while (g > r * 0.40f) {
                drawCircle(
                    color = Color.White.copy(alpha = if (i % 2 == 0) 0.05f else 0.03f),
                    radius = g,
                    style = Stroke(width = 1f),
                )
                g -= r * 0.025f
                i++
            }
            // A sheen that turns with the record.
            rotate(30f) {
                drawCircle(
                    Brush.sweepGradient(
                        0f to Color.Transparent,
                        0.10f to Color.White.copy(alpha = 0.10f),
                        0.18f to Color.Transparent,
                        0.55f to Color.Transparent,
                        0.62f to Color.White.copy(alpha = 0.07f),
                        0.70f to Color.Transparent,
                        1f to Color.Transparent,
                        center = center,
                    ),
                    radius = r,
                )
            }
            drawCircle(Color(0xFF222222), radius = r, style = Stroke(width = 2f))
        }
        // The label: the cover, round.
        AsyncImage(
            model = coverUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize(0.38f)
                .clip(CircleShape),
        )
        Canvas(Modifier.size(10.dp)) { drawCircle(Color(0xFFDDDDDD)) }
    }
}

/** The arm, pivoting from the plinth's top-right corner. */
@Composable
private fun Tonearm(degrees: () -> Float, lifted: Boolean) {
    val accent = Accent.Start
    Canvas(Modifier.fillMaxSize()) {
        val degrees = degrees()
        val pivot = Offset(size.width * 0.86f, size.height * 0.14f)
        val length = size.width * 0.66f
        // The arm hangs down from the pivot; degrees swing it in over the record.
        val theta = Math.toRadians((90.0 + degrees)).toFloat()
        val tip = Offset(pivot.x + cos(theta) * length, pivot.y + sin(theta) * length)
        val shadowShift = if (lifted) 10f else 4f
        drawLine(Color.Black.copy(alpha = 0.45f), pivot + Offset(shadowShift, shadowShift), tip + Offset(shadowShift, shadowShift), strokeWidth = size.width * 0.022f, cap = StrokeCap.Round)
        drawLine(
            Brush.linearGradient(listOf(Color(0xFF9CA3AF), Color(0xFFE5E7EB), Color(0xFF9CA3AF)), pivot, tip),
            pivot, tip, strokeWidth = size.width * 0.018f, cap = StrokeCap.Round,
        )
        // Headshell, in the accent.
        drawCircle(accent, radius = size.width * 0.026f, center = tip)
        // Pivot.
        drawCircle(Color(0xFF2C2C30), radius = size.width * 0.07f, center = pivot)
        drawCircle(Color(0xFF4A4A50), radius = size.width * 0.04f, center = pivot)
        drawCircle(Color(0xFFBDBDC2), radius = size.width * 0.014f, center = pivot)
    }
}

private fun formatClock(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}
