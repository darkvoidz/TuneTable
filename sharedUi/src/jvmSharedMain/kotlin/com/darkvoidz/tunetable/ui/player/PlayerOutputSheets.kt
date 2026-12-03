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
 * The player's Audio output sheet, with the audio pipeline and cast dialogs it opens, for a
 * player layout drawn outside [NowPlayingScreen]. [hazeState] is the layout's own backdrop.
 */
@Composable
fun PlayerOutputSheets(
    hazeState: HazeState,
    accountName: String?,
    isPlaying: Boolean,
    onDismiss: () -> Unit,
) {
    var pipeline by remember { mutableStateOf(false) }
    var cast by remember { mutableStateOf(false) }
    AudioOutputSheet(
        hazeState = hazeState,
        accountName = accountName,
        onDismiss = onDismiss,
        onOpenPipeline = { pipeline = true },
        onOpenCast = { cast = true },
    )
    if (pipeline) AudioPipelineDialog(hazeState = hazeState, isPlaying = isPlaying, onDismiss = { pipeline = false })
    if (cast) PlayerPlatform.host.CastDialog(hazeState = hazeState, onDismiss = { cast = false })
}
