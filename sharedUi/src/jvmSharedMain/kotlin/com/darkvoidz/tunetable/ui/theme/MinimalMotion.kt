package com.darkvoidz.tunetable.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Which visit to a page this is; see [minimalEntrance]. */
val LocalMinimalVisit = compositionLocalOf { 0 }

private var minimalVisits = 0

/** A new visit number each time [keys] change, or each time the caller comes back into view. */
@Composable
fun rememberMinimalVisit(vararg keys: Any?): Int = remember(*keys) { ++minimalVisits }

/**
 * The Minimal layout's entrance: a row fades in and slides from the right,
 * [index] rows after the first. Off with Reduce animations, and anywhere
 * but Minimal.
 */
@Composable
fun Modifier.minimalEntrance(index: Int, everyTime: Boolean = false): Modifier {
    val look = LocalPanorama.current
    if (!look.minimal || !look.motion) return this
    // Played once per visit to the page: a row scrolled away and back keeps
    // still, but coming back to the page plays the slide again. [everyTime]
    // is for pages that aren't lists, which play it whenever they're shown.
    val visit = LocalMinimalVisit.current
    var played by if (everyTime) {
        remember { mutableStateOf(index >= MINIMAL_ENTRANCE_ROWS) }
    } else {
        rememberSaveable(visit) { mutableStateOf(index >= MINIMAL_ENTRANCE_ROWS) }
    }
    val shown = remember(visit) { Animatable(if (played) 1f else 0f) }
    LaunchedEffect(visit) {
        if (played) return@LaunchedEffect
        delay(index * 35L)
        withContext(MinimalFullSpeed) { shown.animateTo(1f, tween(360, easing = FastOutSlowInEasing)) }
        played = true
    }
    val slide = with(LocalDensity.current) { 56.dp.toPx() }
    return graphicsLayer {
        alpha = shown.value
        translationX = (1f - shown.value) * slide
    }
}

/** How many rows from the top get [minimalEntrance]'s slide. */
private const val MINIMAL_ENTRANCE_ROWS = 14

/**
 * Minimal's own slides run at full speed even when the phone's animation
 * speed is turned down or off in its system settings: the app's own Reduce
 * animations switch is what turns them off.
 */
object MinimalFullSpeed : MotionDurationScale {
    override val scaleFactor: Float get() = 1f
}
