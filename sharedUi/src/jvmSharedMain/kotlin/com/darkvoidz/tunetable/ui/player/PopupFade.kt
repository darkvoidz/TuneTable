package com.darkvoidz.tunetable.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable

/**
 * A popup over the player (Cast, Audio pipeline) fading in and out with a
 * slight grow, instead of appearing and vanishing in a single frame.
 */
@Composable
internal fun PopupFade(visible: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(POPUP_IN_MS)) + scaleIn(tween(POPUP_IN_MS), initialScale = POPUP_START_SCALE),
        exit = fadeOut(tween(POPUP_OUT_MS)) + scaleOut(tween(POPUP_OUT_MS), targetScale = POPUP_START_SCALE),
    ) { content() }
}

private const val POPUP_IN_MS = 220
private const val POPUP_OUT_MS = 160
private const val POPUP_START_SCALE = 0.96f
