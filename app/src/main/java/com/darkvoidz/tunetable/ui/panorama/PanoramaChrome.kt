package com.darkvoidz.tunetable.ui.panorama

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.togetherWith
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.model.artworkAt
import com.darkvoidz.tunetable.ui.theme.PanoramaEase
import kotlin.math.abs

/** How tall the header of big words stands, the words' own line and the room under them. */
val PANORAMA_HEADER_HEIGHT = 62.dp

/**
 * The top of every main page in Panorama: the page's name huge, thin and lowercase.
 *
 * With [pivot] on — getting around by swiping — the other pages' names follow it, faint,
 * running off the right edge, and each is a tap away; as the page changes the row slides
 * along to bring the new one to the front, the way Zune's pivots moved. Without it the page's
 * name stands alone and the text tab bar does the getting around.
 */
@Composable
fun PanoramaHeader(
    words: List<String>,
    selected: Int,
    pivot: Boolean,
    motion: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * The words share their row with History and the square picture at the right: fade them
     * out before they reach those, so nothing is drawn on top of a word.
     */
    fadeBeforeActions: Boolean = false,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    // The direction the last change went, for the slide: +1 forward, -1 back.
    val last = remember { mutableIntStateOf(selected) }
    val slide = remember { Animatable(0f) }
    val travel = with(LocalDensity.current) { 80.dp.toPx() }
    LaunchedEffect(selected) {
        val from = last.intValue
        last.intValue = selected
        if (from == selected || !motion) return@LaunchedEffect
        val n = words.size
        val forward = ((selected - from + n) % n) <= n / 2
        slide.snapTo(if (forward) 1f else -1f)
        slide.animateTo(0f, tween(PIVOT_MS, easing = PanoramaEase))
    }
    val order = if (pivot) words.indices.map { (selected + it) % words.size } else listOf(selected)
    Row(
        modifier
            .fillMaxWidth()
            .height(PANORAMA_HEADER_HEIGHT)
            .clip(androidx.compose.ui.graphics.RectangleShape)
            .then(if (fadeBeforeActions) Modifier.fadeBeforeActions() else Modifier)
            .graphicsLayer {
                translationX = slide.value * travel
                alpha = 1f - abs(slide.value) * 0.6f
            }
            .padding(start = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        order.forEachIndexed { position, index ->
            Text(
                words[index].lowercase(),
                fontSize = 50.sp,
                fontWeight = FontWeight.W200,
                letterSpacing = (-1.4).sp,
                color = ink.copy(alpha = if (position == 0) 1f else 0.32f),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible,
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onSelect(index) },
            )
        }
    }
}

/**
 * Fades the words out from [FADE_START] before the bar's actions to fully gone at [FADE_END],
 * measured from the right edge, where History and the picture sit.
 */
private fun Modifier.fadeBeforeActions(): Modifier =
    graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen }
        .drawWithContent {
            drawContent()
            val end = size.width - FADE_END.toPx()
            val start = (size.width - FADE_START.toPx()).coerceAtMost(end - 1f)
            drawRect(
                brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                    0f to Color.Black,
                    (start / size.width).coerceIn(0f, 1f) to Color.Black,
                    (end / size.width).coerceIn(0f, 1f) to Color.Transparent,
                    1f to Color.Transparent,
                ),
                blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
            )
        }

/** From the right edge: where the fade begins, and where the words are gone (just left of History). */
private val FADE_START = 170.dp
private val FADE_END = 104.dp

/**
 * How far a sideways swipe has carried the page, in pixels, while a finger is on it: the
 * big words follow it one to one and the page a little behind, so a swipe feels held
 * rather than counted. Back to zero once the finger lifts.
 */
@androidx.compose.runtime.Stable
class PanoramaDragState {
    var offset by androidx.compose.runtime.mutableFloatStateOf(0f)
        internal set
}

/**
 * Swiping sideways on the page or on its big words: a swipe left goes on to the next page
 * ([onSwipe] with +1), right back to the one before (-1). A short flick does it as well as a
 * long drag. Rows that scroll sideways themselves take the drag first, so a shelf still
 * scrolls; only a drag nothing else wanted turns the page.
 */
fun Modifier.panoramaSwipe(
    enabled: Boolean,
    drag: PanoramaDragState? = null,
    onSwipe: (Int) -> Unit,
): Modifier = composed {
    if (!enabled) return@composed this
    val swipe by rememberUpdatedState(onSwipe)
    val density = LocalDensity.current
    val threshold = with(density) { 56.dp.toPx() }
    val flick = with(density) { 500.dp.toPx() }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    pointerInput(drag) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val velocity = androidx.compose.ui.input.pointer.util.VelocityTracker()
            velocity.addPosition(down.uptimeMillis, down.position)
            var total = 0f
            val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                total += over
                change.consume()
            } ?: return@awaitEachGesture
            drag?.offset = total
            horizontalDrag(slop.id) { change ->
                total += change.positionChange().x
                velocity.addPosition(change.uptimeMillis, change.position)
                drag?.offset = total
                change.consume()
            }
            val speed = velocity.calculateVelocity().x
            val dir = when {
                total < -threshold || (speed < -flick && total < 0f) -> 1
                total > threshold || (speed > flick && total > 0f) -> -1
                else -> 0
            }
            if (dir != 0) {
                drag?.offset = 0f
                swipe(dir)
            } else if (drag != null) {
                val from = drag.offset
                scope.launch {
                    androidx.compose.animation.core.animate(from, 0f, animationSpec = tween(220, easing = PanoramaEase)) { v, _ ->
                        drag.offset = v
                    }
                }
            }
        }
    }
}

/**
 * Panorama's tab bar, for those who would rather tap than swipe: the pages' names in plain
 * lowercase text along the bottom, the one showing in full white and the rest faint.
 */
@Composable
fun PanoramaTabBar(
    words: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onActiveTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.86f))
            .navigationBarsPadding()
            .height(52.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        words.forEachIndexed { index, word ->
            val on = index == selected
            Text(
                word.lowercase(),
                fontSize = 16.sp,
                fontWeight = if (on) FontWeight.W500 else FontWeight.W300,
                color = ink.copy(alpha = if (on) 1f else 0.45f),
                maxLines = 1,
                modifier = Modifier
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                    ) { if (on) onActiveTap() else onSelect(index) }
                    .padding(horizontal = 8.dp, vertical = 12.dp),
            )
        }
    }
}

/**
 * Panorama's mini player: flat, the width of the screen, the cover square at the left, the
 * song and artist in thin type, a round outlined play button, and the way through the song as
 * a hairline along its top. Tapping it opens the player; a swipe sideways skips.
 */
@Composable
fun PanoramaMiniPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    progress: () -> Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onExpand: () -> Unit,
    modifier: Modifier = Modifier,
    /** Leaves room under it for the navigation bar: true when nothing is drawn below it. */
    bottomInset: Boolean = false,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    val motion = com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.motion
    // Which way the last swipe went, so a song brought back with a right swipe
    // comes in from the left. A song that simply ends moves on, from the right.
    val lastDir = remember { mutableIntStateOf(1) }
    Column(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.86f))
            .then(if (bottomInset) Modifier.navigationBarsPadding() else Modifier),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(2.dp)
                .drawBehind {
                    drawRect(ink.copy(alpha = 0.18f))
                    drawRect(ink, size = size.copy(width = size.width * progress().coerceIn(0f, 1f)))
                },
        )
        Row(
            Modifier
                .fillMaxWidth()
                .height(62.dp)
                .panoramaSwipe(true) { dir ->
                    lastDir.intValue = dir
                    if (dir > 0) onNext() else onPrevious()
                }
                .clickable(onClick = onExpand)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // A new song: the old cover and name slide out to the left and the new ones
            // come in from the right, as the big player's title does.
            androidx.compose.animation.AnimatedContent(
                targetState = song,
                contentKey = { it.videoId },
                transitionSpec = {
                    if (!motion) {
                        androidx.compose.animation.EnterTransition.None togetherWith
                            androidx.compose.animation.ExitTransition.None
                    } else {
                        val dir = lastDir.intValue.also { lastDir.intValue = 1 }
                        (androidx.compose.animation.slideInHorizontally(tween(PIVOT_MS, easing = PanoramaEase)) { dir * it / 2 } +
                            androidx.compose.animation.fadeIn(tween(240, 60))) togetherWith
                            (androidx.compose.animation.slideOutHorizontally(tween(PIVOT_MS, easing = PanoramaEase)) { -dir * it / 3 } +
                                androidx.compose.animation.fadeOut(tween(160)))
                    }
                },
                label = "panoramaMiniSong",
                modifier = Modifier.weight(1f).clipToBounds(),
            ) { song ->
            Row(verticalAlignment = Alignment.CenterVertically) {
            AsyncImage(
                model = song.thumbnailUrl.artworkAt(160),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(44.dp).background(ink.copy(alpha = 0.08f)),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    song.title,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.W400,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    song.artist,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.W300,
                    color = ink.copy(alpha = 0.6f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            }
            }
            Spacer(Modifier.width(10.dp))
            PanoramaRoundButton(size = 38.dp, onClick = onPlayPause) {
                if (isLoading) {
                    CircularProgressIndicator(color = ink, strokeWidth = 1.5.dp, modifier = Modifier.size(16.dp))
                } else {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = ink,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

/** Zune's button: a thin white ring with the glyph in it. */
@Composable
fun PanoramaRoundButton(
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    ring: Dp = 1.8.dp,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .border(ring, tint.copy(alpha = if (enabled) 1f else 0.35f), CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/**
 * The page's colour in Panorama: the colour drawn from what is playing, or the accent, laid
 * over the top of the page and fading away down it, on the page's own near-black.
 */
fun Modifier.panoramaWash(color: () -> Color): Modifier = drawBehind {
    val c = color()
    drawRect(
        Brush.radialGradient(
            listOf(c.copy(alpha = 0.55f), c.copy(alpha = 0.18f), Color.Transparent),
            center = Offset(size.width * 0.18f, 0f),
            radius = size.maxDimension * 0.75f,
        ),
    )
}

private const val PIVOT_MS = 420
