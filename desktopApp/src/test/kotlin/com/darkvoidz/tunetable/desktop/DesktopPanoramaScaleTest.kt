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
}
