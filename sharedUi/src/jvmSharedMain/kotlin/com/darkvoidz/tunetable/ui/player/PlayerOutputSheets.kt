package com.darkvoidz.tunetable.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.chrisbanes.haze.HazeState

/**
 * The name of where the music is playing, as the player's caption shows it, for a player
 * layout drawn outside [NowPlayingScreen] (the desktop's full-art player).
 */
@Composable
fun rememberPlayerOutputName(accountName: String?): String = rememberAudioOutputName(accountName)

/**
 * The player's Audio output sheet, with the cast dialog it opens, for a player layout drawn
 * outside [NowPlayingScreen]. [hazeState] is the layout's own backdrop. The audio pipeline is
 * no longer in this sheet (on the phone it moved to the player's ⋯ menu): see [AudioPipelineSheet].
 */
@Composable
fun PlayerOutputSheets(
    hazeState: HazeState,
    accountName: String?,
    isPlaying: Boolean,
    onDismiss: () -> Unit,
) {
    var cast by remember { mutableStateOf(false) }
    AudioOutputSheet(
        hazeState = hazeState,
        accountName = accountName,
        onDismiss = onDismiss,
        onOpenCast = { cast = true },
    )
    if (cast) PlayerPlatform.host.CastDialog(hazeState = hazeState, onDismiss = { cast = false })
}

/** The audio pipeline, for a player layout drawn outside [NowPlayingScreen] to open from its own menu. */
@Composable
fun AudioPipelineSheet(hazeState: HazeState, isPlaying: Boolean, onDismiss: () -> Unit) =
    AudioPipelineDialog(hazeState = hazeState, isPlaying = isPlaying, onDismiss = onDismiss)
