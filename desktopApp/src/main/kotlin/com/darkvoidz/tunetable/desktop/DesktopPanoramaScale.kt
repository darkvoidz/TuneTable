package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp

/** Window height at which Panorama is drawn at its normal size. */
internal val PANORAMA_BASE_HEIGHT = 760.dp

/** Narrowest the page may become after scaling, so wide layouts stay wide. */
internal val PANORAMA_MIN_SCALED_WIDTH = 1000.dp

internal const val PANORAMA_MAX_SCALE = 1.6f

/**
 * How much larger Panorama is drawn in a window of this size: 1 up to [PANORAMA_BASE_HEIGHT],
 * then growing with the height, capped at [PANORAMA_MAX_SCALE] and never so much that the page
 * becomes narrower than [PANORAMA_MIN_SCALED_WIDTH].
 */
internal fun panoramaScale(width: Dp, height: Dp): Float {
    val byHeight = height / PANORAMA_BASE_HEIGHT
    val byWidth = width / PANORAMA_MIN_SCALED_WIDTH
    return minOf(byHeight, byWidth, PANORAMA_MAX_SCALE).coerceAtLeast(1f)
}

/**
 * Draws [content] larger on a big window when [enabled]: words, covers and text all scale
 * together. [padding] (the space under the top bar and above the player bar) keeps its size
 * on screen, so the page still starts and ends in the same place.
 */
@Composable
internal fun DesktopPanoramaScale(
    enabled: Boolean,
    padding: PaddingValues,
    content: @Composable (PaddingValues) -> Unit,
) {
    if (!enabled) {
        content(padding)
        return
    }
    BoxWithConstraints {
        val scale = panoramaScale(maxWidth, maxHeight)
        if (scale <= 1f) {
            content(padding)
            return@BoxWithConstraints
        }
        val density = LocalDensity.current
        val direction = LocalLayoutDirection.current
        val scaledPadding = PaddingValues(
            start = padding.calculateStartPadding(direction) / scale,
            top = padding.calculateTopPadding() / scale,
            end = padding.calculateEndPadding(direction) / scale,
            bottom = padding.calculateBottomPadding() / scale,
        )
        CompositionLocalProvider(
            LocalDensity provides Density(density.density * scale, density.fontScale),
        ) {
            content(scaledPadding)
        }
    }
}

/** Height of a Panorama strip's tallest section: its word, then three rows of covers under it. */
internal val PANORAMA_STRIP_HEIGHT = 64.dp - 26.dp + PANORAMA_TILE * 3 + PANORAMA_TILE_GAP * 2

/** How much of the height a strip fills once it has grown to fit. */
internal const val PANORAMA_STRIP_FILL = 0.88f

/** The most a strip grows on top of [panoramaScale], so very tall windows don't get giant covers. */
internal const val PANORAMA_STRIP_MAX_FIT = 1.5f

/** Narrowest a strip may become after growing, so a few sections still fit across it. */
internal val PANORAMA_STRIP_MIN_WIDTH = 900.dp

/**
 * How much more a strip of this size is drawn so its sections fill the height: 1 when they
 * already do, never more than [PANORAMA_STRIP_MAX_FIT], and never so much that the strip
 * becomes narrower than [PANORAMA_STRIP_MIN_WIDTH].
 */
internal fun panoramaStripFit(width: Dp, height: Dp): Float {
    val byHeight = height * PANORAMA_STRIP_FILL / PANORAMA_STRIP_HEIGHT
    val byWidth = width / PANORAMA_STRIP_MIN_WIDTH
    return minOf(byHeight, byWidth, PANORAMA_STRIP_MAX_FIT).coerceAtLeast(1f)
}

/**
 * Holds a Panorama strip (Home, Library): grows it to fill the height, and sets its top so the
 * sections sit centred as one band. The band's place depends on the window, never on which
 * sections are on screen, so scrolling sideways doesn't move the sections up or down.
 */
@Composable
internal fun PanoramaStripFrame(modifier: Modifier, content: @Composable () -> Unit) {
    BoxWithConstraints(modifier) {
        val fit = panoramaStripFit(maxWidth, maxHeight)
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density * fit, density.fontScale)) {
            val height = maxHeight / fit
            val top = ((height - PANORAMA_STRIP_HEIGHT) / 2).coerceAtLeast(0.dp)
            Box(Modifier.fillMaxSize().padding(top = top), contentAlignment = Alignment.TopStart) {
                content()
            }
        }
    }
}
