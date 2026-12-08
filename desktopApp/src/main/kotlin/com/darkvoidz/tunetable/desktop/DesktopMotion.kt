package com.darkvoidz.tunetable.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * The app's motion, and the one switch over all of it (Settings → Appearance → Animations).
 *
 * Every animation the desktop adds asks [enabled] first. Off, a change lands at once and the
 * moving parts — the rail's meters, the spinning record, the cover's light — stand still, for
 * PCs where the motion costs more than it is worth.
 */
internal object DesktopMotion {
    /** Whether animations are on. Read in composition, so a flip of the switch applies at once. */
    val enabled: Boolean
        @Composable get() = !DesktopAppearanceSettings.reduceAnimation.collectAsState().value

    /** The app's easing: quick off the mark, settling gently. */
    val Ease = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

    /** A tween of [ms], or a cut when animations are off. */
    @Composable
    fun <T> spec(ms: Int, delayMs: Int = 0): FiniteAnimationSpec<T> =
        if (enabled) tween(ms, delayMs, Ease) else snap()
}

// ---------------------------------------------------------------------------------------------
// 1 · Changing page

/**
 * Hosts the pages outside Panorama: when [pageKey] changes, the old page fades and slides a
 * little to the left as the new one slides in from the right. The old page is the picture it
 * last drew, so nothing of it stays live. Off ([enabled] false) it is a plain box.
 */
@Composable
internal fun DesktopPageSlideHost(
    pageKey: Any?,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    val enteredAt = remember(pageKey) { System.nanoTime() }
    if (!enabled) {
        CompositionLocalProvider(LocalPageEnteredAt provides enteredAt) { Box(modifier, content = content) }
        return
    }
    val first = rememberGraphicsLayer()
    val second = rememberGraphicsLayer()
    val state = remember { SlideState() }
    if (state.key !== SlideState.UNSET && state.key != pageKey) {
        state.outgoing = if (state.liveIsFirst) first else second
        state.liveIsFirst = !state.liveIsFirst
        state.elapsed = 0f
    }
    state.key = pageKey
    LaunchedEffect(pageKey) {
        if (state.elapsed >= PAGE_IN_MS) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (true) {
            val now = withFrameMillis { it } - start
            state.elapsed = now.toFloat().coerceAtMost(PAGE_IN_MS.toFloat())
            if (now >= PAGE_IN_MS) break
        }
        state.outgoing = null
    }
    CompositionLocalProvider(LocalPageEnteredAt provides enteredAt) {
        Box(
            modifier.drawWithContent {
                val t = state.elapsed
                val live = if (state.liveIsFirst) first else second
                live.record { this@drawWithContent.drawContent() }
                val out = state.outgoing
                val shift = PAGE_SHIFT.toPx()
                if (out != null && t < PAGE_OUT_MS) {
                    val p = DesktopMotion.Ease.transform(t / PAGE_OUT_MS)
                    out.translationX = -shift * p
                    out.alpha = 1f - p
                    drawLayer(out)
                }
                val p = DesktopMotion.Ease.transform((t / PAGE_IN_MS).coerceIn(0f, 1f))
                live.translationX = shift * (1f - p)
                live.alpha = p
                drawLayer(live)
            },
            content = content,
        )
    }
}

private class SlideState {
    var elapsed by mutableFloatStateOf(PAGE_IN_MS.toFloat())
    var key: Any? = UNSET
    var liveIsFirst = true
    var outgoing: androidx.compose.ui.graphics.layer.GraphicsLayer? = null

    companion object {
        val UNSET = Any()
    }
}

private const val PAGE_OUT_MS = 180
private const val PAGE_IN_MS = 260
private val PAGE_SHIFT = 24.dp

// ---------------------------------------------------------------------------------------------
// 2 · Content arriving

/** When the page on screen was opened, on the [System.nanoTime] clock. */
internal val LocalPageEnteredAt = staticCompositionLocalOf { 0L }

/**
 * Fades the card up into place, [index] steps after the first. Only for what the page shows as
 * it opens: anything composed later — scrolled to, or loaded after the opening moment — is just
 * there, so scrolling never waits on an animation.
 */
internal fun Modifier.desktopEnter(index: Int): Modifier = composed {
    val enabled = DesktopMotion.enabled
    val enteredAt = LocalPageEnteredAt.current
    val animate = remember {
        enabled && (System.nanoTime() - enteredAt) / 1_000_000L < ENTER_WINDOW_MS
    }
    if (!animate) return@composed this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(ENTER_MS, delayMillis = index.coerceIn(0, ENTER_MAX_STEPS) * ENTER_STEP_MS, easing = DesktopMotion.Ease))
    }
    graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * ENTER_RISE.toPx()
    }
}

/** Long enough to take in a page that loads its first screenful a moment after it opens. */
private const val ENTER_WINDOW_MS = 1_500L
private const val ENTER_MS = 320
private const val ENTER_STEP_MS = 40
private const val ENTER_MAX_STEPS = 12
private val ENTER_RISE = 18.dp

// ---------------------------------------------------------------------------------------------
// 7 · Buttons

/** A small press: the button shrinks a touch while held, and springs back on release. */
internal fun Modifier.desktopPress(): Modifier = composed {
    val enabled = DesktopMotion.enabled
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (pressed && enabled) 0.9f else 1f, tween(if (pressed) 90 else 160, easing = DesktopMotion.Ease), label = "press")
    this
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                pressed = true
                waitForUpOrCancellation()
                pressed = false
            }
        }
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
}

/** Play and pause, morphing into each other: one shrinks and fades as the other grows in. */
@Composable
internal fun DesktopPlayPauseIcon(isPlaying: Boolean, tint: Color, size: Dp, modifier: Modifier = Modifier) {
    val enabled = DesktopMotion.enabled
    AnimatedContent(
        targetState = isPlaying,
        transitionSpec = {
            if (enabled) {
                (scaleIn(tween(180, easing = DesktopMotion.Ease), initialScale = 0.6f) + fadeIn(tween(140))) togetherWith
                    (scaleOut(tween(140), targetScale = 0.6f) + fadeOut(tween(120)))
            } else {
                ContentTransform(fadeIn(snap()), fadeOut(snap()))
            }
        },
        contentAlignment = Alignment.Center,
        modifier = modifier,
        label = "playPause",
    ) { playing ->
        Icon(
            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            contentDescription = if (playing) "Pause" else "Play",
            tint = tint,
            modifier = Modifier.size(size),
        )
    }
}

/**
 * The like heart: liking it pops it up and back with a ring spreading from it. Unliking just
 * changes it. Nothing pops when the song changes, only when this song is liked.
 */
@Composable
internal fun DesktopLikeHeart(
    liked: Boolean,
    likedIcon: ImageVector,
    icon: ImageVector,
    likedTint: Color,
    tint: Color,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val enabled = DesktopMotion.enabled
    val pop = remember { Animatable(1f) }
    val ring = remember { Animatable(0f) }
    var last by remember { mutableStateOf(liked) }
    LaunchedEffect(liked) {
        if (liked && !last && enabled) {
            ring.snapTo(0f)
            kotlinx.coroutines.coroutineScope {
                launch { ring.animateTo(1f, tween(420, easing = DesktopMotion.Ease)) }
                pop.animateTo(1f, keyframes { durationMillis = 360; 1.35f at 120; 0.95f at 240 })
            }
            ring.snapTo(0f)
        }
        last = liked
    }
    Box(
        modifier.drawBehind {
            val r = ring.value
            if (r > 0f && r < 1f) {
                drawCircle(
                    likedTint.copy(alpha = 0.8f * (1f - r)),
                    radius = this.size.minDimension / 2f * (0.6f + 0.9f * r),
                    style = Stroke(2.dp.toPx()),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (liked) likedIcon else icon,
            contentDescription = if (liked) "Unlike" else "Like",
            tint = if (liked) likedTint else tint,
            modifier = Modifier.size(size).graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            },
        )
    }
}

/** Text that changes by sliding: the old line rises out as the new one rises in. */
@Composable
internal fun <T> DesktopSlideText(value: T, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    val enabled = DesktopMotion.enabled
    AnimatedContent(
        targetState = value,
        transitionSpec = {
            if (enabled) {
                (slideInVertically(tween(300, easing = DesktopMotion.Ease)) { it / 2 } + fadeIn(tween(240, 60))) togetherWith
                    (slideOutVertically(tween(240, easing = DesktopMotion.Ease)) { -it / 2 } + fadeOut(tween(160)))
            } else {
                ContentTransform(fadeIn(snap()), fadeOut(snap()))
            }
        },
        modifier = modifier,
        label = "slideText",
    ) { content(it) }
}


// ---------------------------------------------------------------------------------------------
// 3 · Hover

/** A play button that pops up in a card's corner while the card is hovered. */
@Composable
internal fun DesktopHoverPlayBadge(
    hover: androidx.compose.foundation.interaction.MutableInteractionSource,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val hovered by hover.collectIsHoveredAsState()
    val shown by animateFloatAsState(if (hovered) 1f else 0f, DesktopMotion.spec(200), label = "hoverPlay")
    if (shown <= 0.01f) return
    Box(
        modifier
            .graphicsLayer {
                alpha = shown
                val s = 0.8f + 0.2f * shown
                scaleX = s
                scaleY = s
                translationY = (1f - shown) * 8.dp.toPx()
            }
            .size(40.dp)
            .shadow(10.dp, CircleShape)
            .clip(CircleShape)
            .background(Color.White)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.PlayArrow, "Play", tint = Color(0xFF111111), modifier = Modifier.size(24.dp))
    }
}

// ---------------------------------------------------------------------------------------------
// 4 · Opening the player

/** How far open the player is, 0 (down in the bar) to 1; read in a draw phase only. */
internal val LocalPlayerOpen = staticCompositionLocalOf<() -> Float> { { 1f } }

/**
 * The player's cover, grown out of the bar's: while the player opens it starts as the bar's
 * little cover at the bottom left and grows into its own place, and shrinks back as it closes.
 */
internal fun Modifier.desktopGrowFromBar(): Modifier = composed {
    val open = LocalPlayerOpen.current
    var bounds by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var rootHeight by remember { mutableFloatStateOf(0f) }
    this
        .onGloballyPositioned { c ->
            bounds = c.boundsInRoot()
            rootHeight = c.findRootCoordinates().size.height.toFloat()
        }
        .graphicsLayer {
            val p = open().coerceIn(0f, 1f)
            val b = bounds
            if (p >= 1f || b == null || b.width <= 0f) return@graphicsLayer
            val barCover = BAR_COVER.toPx()
            val startScale = barCover / b.width
            val s = startScale + (1f - startScale) * p
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
            scaleX = s
            scaleY = s
            translationX = (BAR_COVER_LEFT.toPx() - b.left) * (1f - p)
            translationY = (rootHeight - BAR_COVER_FROM_BOTTOM.toPx() - b.top) * (1f - p)
        }
}

/** Where the TuneTable layout's player bar keeps its cover. */
private val BAR_COVER = 52.dp
private val BAR_COVER_LEFT = 18.dp
private val BAR_COVER_FROM_BOTTOM = 66.dp
