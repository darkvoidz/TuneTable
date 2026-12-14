package com.darkvoidz.tunetable.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.darkvoidz.tunetable.data.model.Song

/**
 * The song's animated cover (Settings → Animated cover art), cropped to fill
 * [modifier], for a player drawn outside this module — the phone's Panorama
 * player. Draws nothing when the setting is off, the network rules it out, or
 * the song has no clip, so the still cover under it shows as before.
 */
@Composable
fun PanoramaCanvas(
    song: Song,
    isPlaying: Boolean,
    motion: Boolean,
    modifier: Modifier = Modifier,
    /** False for a second surface (the cover behind the pages): it opens its own decoder rather than the player's. */
    nowPlaying: Boolean = true,
    onRenderedChanged: (Boolean) -> Unit = {},
) {
    val canvas = rememberCanvasArtwork(song) ?: return
    CanvasArtworkPlayer(
        canvas = canvas,
        isPlaying = isPlaying,
        modifier = modifier,
        contentMode = CanvasContentMode.CROP,
        pausedForTransition = !motion,
        nowPlaying = nowPlaying,
        onRenderedChanged = onRenderedChanged,
    )
}
