package com.darkvoidz.tunetable.ui.panorama

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the animated cover behind Panorama's pages needs to know but is not
 * handed: whether the music is playing, and whether the full player is open
 * (it plays the same clip there, so the one behind the pages stands down).
 * Kept here rather than passed down because the screen that draws the
 * backdrop is at the JVM's method-size limit.
 */
object PanoramaBackdropSignals {
    var musicPlaying by mutableStateOf(false)
    internal var playersOpen by mutableIntStateOf(0)
    val playerOpen: Boolean get() = playersOpen > 0
}
