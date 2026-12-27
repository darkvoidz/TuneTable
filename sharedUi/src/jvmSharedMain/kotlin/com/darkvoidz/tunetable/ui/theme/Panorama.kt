package com.darkvoidz.tunetable.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import com.darkvoidz.tunetable.ui.theme.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * The Panorama layout as the shared pages see it: the desktop's Panorama on the phone, after
 * the Zune software — the sections as big thin lowercase words, flat lists, square tiles.
 *
 * Off ([on] false) every page draws as it always has; the desktop never turns it on, since its
 * Panorama has pages of its own.
 */
@Immutable
data class PanoramaLook(
    val on: Boolean = false,
    /**
     * The page's name is already up at the top, huge, in the shell's own header — so a page
     * leaves out its own heading rather than say it twice.
     */
    val headerShown: Boolean = false,
    /** Whether rows feather in and words slide; off under Reduce animation. */
    val motion: Boolean = true,
    /**
     * The Minimal layout: Panorama's look, quieter still. Song rows are text
     * only and release pages put one small cover beside their words.
     */
    val minimal: Boolean = false,
    /**
     * The Glass layout: the TuneTable layout's pages ([on] stays false) over the
     * song's colours, blurred, with heavy titles and a player of its own.
     */
    val glass: Boolean = false,
)

val LocalPanorama = staticCompositionLocalOf { PanoramaLook() }

/**
 * When the page now showing came up, as [System.nanoTime]. Rows composed soon after it
 * feather in (see [panoramaFeather]); rows scrolled into view later are simply there.
 */
val LocalPanoramaPageAt = staticCompositionLocalOf { 0L }

/** Panorama's own curve: quick off the mark, a long settle, the way Zune's pages moved. */
val PanoramaEase = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)

/** Rounded by [radius], or square under Panorama. */
@Composable
fun panoramaCorners(radius: androidx.compose.ui.unit.Dp): Shape =
    if (LocalPanorama.current.on) RectangleShape else RoundedCornerShape(radius)

/** A heading as Panorama sets it: lowercase. Unchanged in the other layouts. */
@Composable
fun panoramaText(text: String): String = if (LocalPanorama.current.on) text.lowercase() else text

/**
 * Zune's feathered entry: as a page comes up, each row slides in from the right and fades
 * up, the rows lower down the screen a beat after the ones above them. Only rows that are
 * there as the page arrives move; anything scrolled to later is just there. Nothing happens
 * outside Panorama or with motion off.
 */
fun Modifier.panoramaFeather(): Modifier = composed {
    val look = LocalPanorama.current
    if (!look.on || !look.motion) return@composed this
    val pageAt = LocalPanoramaPageAt.current
    val fresh = remember { System.nanoTime() - pageAt < FEATHER_WINDOW_NS }
    if (!fresh) return@composed this
    val progress = remember { Animatable(0f) }
    var delayMs by remember { mutableIntStateOf(-1) }
    LaunchedEffect(delayMs) {
        if (delayMs < 0) return@LaunchedEffect
        delay(delayMs.toLong())
        progress.animateTo(1f, tween(FEATHER_MS, easing = PanoramaEase))
    }
    this
        .onPlaced { c ->
            if (delayMs < 0) {
                val rootHeight = c.findRootCoordinates().size.height.coerceAtLeast(1)
                val y = c.positionInRoot().y.coerceIn(0f, rootHeight.toFloat())
                delayMs = (y / rootHeight * FEATHER_SPREAD_MS).toInt()
            }
        }
        .graphicsLayer {
            val p = progress.value
            if (p < 1f) {
                translationX = (1f - p) * FEATHER_TRAVEL.toPx()
                alpha = p
            }
        }
}

private const val FEATHER_WINDOW_NS = 600_000_000L
private const val FEATHER_MS = 340
private const val FEATHER_SPREAD_MS = 260f
private val FEATHER_TRAVEL = 56.dp
