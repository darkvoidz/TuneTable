package com.darkvoidz.tunetable.desktop

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.unit.dp

/**
 * Panorama's page change, after Metro's turnstile: the page swings away on a hinge at its left
 * edge, then the new one swings in the same way, a column at a time, each a beat behind the last
 * (Windows Phone's "feather"). Panorama only; every other style changes pages at once.
 *
 * The outgoing page is the last picture drawn of it, so it needs nothing kept alive: by the time
 * the new page composes, the old one's state is gone, but its picture is still in a layer.
 */
internal class PanoramaTurnstile {
    /** Milliseconds since the page changed; [SETTLED_MS] once everything has landed. */
    var elapsed by mutableFloatStateOf(SETTLED_MS)

    /** How many feathering pages ([PanoramaTurnstileStrip]) are showing; none swings as one. */
    var strips by mutableIntStateOf(0)

    internal var key: Any? = UNSET
    internal var liveIsFirst = true
    internal var outgoing: GraphicsLayer? = null
}

internal val LocalPanoramaTurnstile = staticCompositionLocalOf<PanoramaTurnstile?> { null }

/**
 * Hosts the pages: a change of [pageKey] plays the turnstile. Off ([enabled] false) it is a plain
 * box, with no layers drawn.
 */
@Composable
internal fun PanoramaTurnstileHost(
    pageKey: Any?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    if (!enabled) {
        Box(modifier, content = content)
        return
    }
    val turnstile = remember { PanoramaTurnstile() }
    val first = rememberGraphicsLayer()
    val second = rememberGraphicsLayer()
    if (turnstile.key !== UNSET && turnstile.key != pageKey) {
        // The layer the old page was last drawn into keeps that picture, to swing out; the
        // new page draws into the other one.
        turnstile.outgoing = if (turnstile.liveIsFirst) first else second
        turnstile.liveIsFirst = !turnstile.liveIsFirst
        turnstile.elapsed = 0f
    }
    turnstile.key = pageKey
    LaunchedEffect(pageKey) {
        if (turnstile.elapsed >= SETTLED_MS) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it } - start
            turnstile.elapsed = now.toFloat().coerceAtMost(SETTLED_MS)
            if (now >= SETTLED_MS) break
        }
        turnstile.outgoing = null
    }
    CompositionLocalProvider(LocalPanoramaTurnstile provides turnstile) {
        Box(
            modifier.drawWithContent {
                val t = turnstile.elapsed
                val live = if (turnstile.liveIsFirst) first else second
                live.record { this@drawWithContent.drawContent() }
                val out = turnstile.outgoing
                if (out != null && t < OUT_MS) {
                    val p = OUT_EASING.transform(t / OUT_MS)
                    hinge(out, rotation = OUT_ROTATION * p, shift = -OUT_SHIFT.toPx() * p, alpha = 1f - p)
                    drawLayer(out)
                }
                // A page that doesn't feather its columns swings in whole.
                val p = if (turnstile.strips == 0) turnstileProgress(t, 0) else 1f
                hinge(live, rotation = IN_ROTATION * (1f - p), shift = IN_SHIFT.toPx() * (1f - p), alpha = p)
                drawLayer(live)
            },
            content = content,
        )
    }
}

private fun DrawScope.hinge(layer: GraphicsLayer, rotation: Float, shift: Float, alpha: Float) {
    layer.pivotOffset = Offset(0f, size.height / 2f)
    layer.rotationY = rotation
    layer.translationX = shift
    layer.alpha = alpha.coerceIn(0f, 1f)
    layer.cameraDistance = PAGE_CAMERA * density
}

/**
 * Marks the page as one that feathers: its columns carry [panoramaTurnstile], so the page itself
 * doesn't swing as one.
 */
@Composable
internal fun PanoramaTurnstileStrip() {
    val turnstile = LocalPanoramaTurnstile.current ?: return
    DisposableEffect(turnstile) {
        turnstile.strips++
        onDispose { turnstile.strips-- }
    }
}

/** One column of a feathering page: the [index]th to swing in, counted from the left. */
internal fun Modifier.panoramaTurnstile(index: Int): Modifier = composed {
    val turnstile = LocalPanoramaTurnstile.current ?: return@composed this
    graphicsLayer { swingIn(turnstileProgress(turnstile.elapsed, index)) }
}

private fun GraphicsLayerScope.swingIn(p: Float) {
    if (p >= 1f) return
    transformOrigin = TransformOrigin(0f, 0.5f)
    rotationY = IN_ROTATION * (1f - p)
    translationX = IN_SHIFT.toPx() * (1f - p)
    alpha = p
    cameraDistance = ITEM_CAMERA * density
}

/**
 * How far along the [index]th column is, 0 to 1, [elapsed] milliseconds after the page changed:
 * it waits for the old page to leave and for the columns before it, then swings in.
 */
internal fun turnstileProgress(elapsed: Float, index: Int): Float {
    val start = OUT_MS + index.coerceIn(0, MAX_FEATHER) * FEATHER_MS
    val local = ((elapsed - start) / IN_MS).coerceIn(0f, 1f)
    return IN_EASING.transform(local)
}

/**
 * The big faint word behind a Panorama page sweeps in slower than the page, for depth. 0 to 1,
 * restarted whenever [word] changes.
 */
@Composable
internal fun rememberGhostSweep(word: String?): Float {
    val sweep = remember { Animatable(1f) }
    var last by remember { mutableIntStateOf(word.hashCode()) }
    LaunchedEffect(word) {
        if (word.hashCode() == last) return@LaunchedEffect
        last = word.hashCode()
        sweep.snapTo(0f)
        sweep.animateTo(1f, tween(GHOST_MS, delayMillis = OUT_MS.toInt(), easing = IN_EASING))
    }
    return sweep.value
}

private val UNSET = Any()

private const val OUT_MS = 230f
private const val IN_MS = 380f
private const val FEATHER_MS = 32f
private const val MAX_FEATHER = 16
internal const val SETTLED_MS = OUT_MS + MAX_FEATHER * FEATHER_MS + IN_MS
private const val GHOST_MS = 700
private const val IN_ROTATION = -72f
private const val OUT_ROTATION = 68f
private val IN_SHIFT = 60.dp
private val OUT_SHIFT = 30.dp
private const val PAGE_CAMERA = 24f
private const val ITEM_CAMERA = 12f
private val IN_EASING = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)
private val OUT_EASING = CubicBezierEasing(0.6f, 0f, 0.9f, 0.4f)
