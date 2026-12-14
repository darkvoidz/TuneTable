package com.darkvoidz.tunetable.ui.player

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Asks made of the open player from outside it: the song menu is built by the app, but the
 * popups it opens (the audio pipeline) live in the player screen.
 */
object PlayerRequests {
    private val _audioPipeline = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Each emission: open the audio pipeline popup. */
    val audioPipeline: SharedFlow<Unit> = _audioPipeline.asSharedFlow()

    fun openAudioPipeline() {
        _audioPipeline.tryEmit(Unit)
    }

    private val _lyricsOffset = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Each emission: open the Lyrics offset drawer, for a player that draws its own (Panorama's). */
    val lyricsOffset: SharedFlow<Unit> = _lyricsOffset.asSharedFlow()

    fun openLyricsOffset() {
        _lyricsOffset.tryEmit(Unit)
    }
}
