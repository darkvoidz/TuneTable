package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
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
