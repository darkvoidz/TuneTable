package com.darkvoidz.tunetable.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import dev.chrisbanes.haze.HazeState

/**
 * The output control for a player drawn outside this module — the phone's
 * Panorama player — with the same picker, drawers and dialogs the regular
 * player opens, so the two never disagree about where the music is going.
 *
 * Read [name] and [icon] for the button, call [open] on a tap, and mount
 * [Overlays] once over the whole player.
 */
@Stable
class PanoramaOutputState internal constructor(
    private val accountName: String?,
    val hazeState: HazeState,
) {
    internal var showOutput by mutableStateOf(false)
    internal var showPipeline by mutableStateOf(false)
    internal var showCast by mutableStateOf(false)
    internal var showLyricsOffset by mutableStateOf(false)

    /** Opens the system's picker where the platform has one, else the drawer. */
    var open: () -> Unit = {}
        internal set

    /** What the music is coming out of: "This phone", buds, a speaker, a PC. */
    val name: String @Composable get() = rememberAudioOutputName(accountName)

    /** The glyph for [name], as the regular player draws it. */
    val icon: ImageVector @Composable get() = rememberOutputGlyph().icon

    /** The drawers the button opens, over the whole player. */
    @Composable
    fun Overlays(isPlaying: Boolean) {
        // From the player's ⋯ menu.
        androidx.compose.runtime.LaunchedEffect(Unit) { PlayerRequests.audioPipeline.collect { showPipeline = true } }
        androidx.compose.runtime.LaunchedEffect(Unit) { PlayerRequests.lyricsOffset.collect { showLyricsOffset = true } }
        if (showOutput) {
            AudioOutputSheet(
                hazeState = hazeState,
                accountName = accountName,
                onDismiss = { showOutput = false },
                onOpenCast = { showCast = true },
            )
        }
        PopupFade(showPipeline) {
            AudioPipelineDialog(hazeState = hazeState, isPlaying = isPlaying, onDismiss = { showPipeline = false })
        }
        if (showLyricsOffset) {
            LyricsOffsetSheet(hazeState = hazeState, onDismiss = { showLyricsOffset = false })
        }
        PopupFade(showCast) {
            PlayerPlatform.host.CastDialog(hazeState = hazeState, onDismiss = { showCast = false })
        }
    }
}

/** See [PanoramaOutputState]. [hazeState] is what the drawers blur, if anything. */
@Composable
fun rememberPanoramaOutput(accountName: String?, hazeState: HazeState): PanoramaOutputState {
    val state = remember(accountName, hazeState) { PanoramaOutputState(accountName, hazeState) }
    state.open = rememberOutputPicker { state.showOutput = true }
    return state
}
