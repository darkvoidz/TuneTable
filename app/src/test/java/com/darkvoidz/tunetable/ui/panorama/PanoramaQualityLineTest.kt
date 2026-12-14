package com.darkvoidz.tunetable.ui.panorama

import com.darkvoidz.tunetable.data.NerdStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanoramaQualityLineTest {
    private fun snap(mime: String?, kbps: Int? = null, rate: Int? = null, depth: Int? = null) =
        NerdStats.Snapshot(mimeType = mime, bitrateKbps = kbps, sampleRateHz = rate, channels = 2, bitDepth = depth)

    @Test
    fun hiResFlacNamesCodecDepthAndRate() {
        assertEquals("flac · 24-bit · 96 khz", panoramaQualityLine(snap("audio/flac", rate = 96_000, depth = 24)))
    }

    @Test
    fun cdFlacKeepsTheDecimalRate() {
        assertEquals("flac · 16-bit · 44.1 khz", panoramaQualityLine(snap("audio/flac", rate = 44_100, depth = 16)))
    }

    @Test
    fun dolbyIsNamedAsDolby() {
        assertEquals("dolby atmos", panoramaQualityLine(snap("audio/eac3-joc", kbps = 768)))
        assertEquals("dolby digital plus", panoramaQualityLine(snap("audio/eac3", kbps = 640)))
    }

    @Test
    fun highLossyShowsItsBitrate() {
        assertEquals("high · aac · 320 kbps", panoramaQualityLine(snap("audio/mp4a-latm", kbps = 320)))
    }

    @Test
    fun ordinaryOrUnknownShowsNothing() {
        assertNull(panoramaQualityLine(snap("audio/opus", kbps = 160)))
        assertNull(panoramaQualityLine(snap(null)))
        assertNull(panoramaQualityLine(null))
    }
}
