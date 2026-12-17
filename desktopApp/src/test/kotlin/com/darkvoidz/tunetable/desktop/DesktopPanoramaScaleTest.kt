package com.darkvoidz.tunetable.desktop

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopPanoramaScaleTest {
    @Test
    fun normalWindowKeepsNormalSize() {
        assertEquals(1f, panoramaScale(1280.dp, 720.dp))
    }

    @Test
    fun fullHdWindowGrows() {
        assertEquals(1040f / 760f, panoramaScale(1920.dp, 1040.dp), 0.001f)
    }

    @Test
    fun cappedOnVeryTallScreens() {
        assertEquals(1.6f, panoramaScale(3840.dp, 2100.dp))
    }

    @Test
    fun narrowTallWindowStaysWideEnough() {
        assertEquals(1.1f, panoramaScale(1100.dp, 1400.dp), 0.001f)
    }

    @Test
    fun stripHeightIsTheTallestSection() {
        assertEquals(426f, PANORAMA_STRIP_HEIGHT.value)
    }

    @Test
    fun shortStripStaysAsIs() {
        assertEquals(1f, panoramaStripFit(1200.dp, 400.dp))
    }

    @Test
    fun stripGrowsToFillTheHeight() {
        // A maximised 1920x1080 window, after the page scale: about 1450 by 610.
        assertEquals(610f * PANORAMA_STRIP_FILL / 426f, panoramaStripFit(1450.dp, 610.dp), 0.001f)
    }

    @Test
    fun stripGrowthIsCapped() {
        assertEquals(PANORAMA_STRIP_MAX_FIT, panoramaStripFit(4000.dp, 2000.dp))
    }

    @Test
    fun narrowStripStaysWideEnough() {
        assertEquals(1000f / 900f, panoramaStripFit(1000.dp, 900.dp), 0.001f)
    }
}
