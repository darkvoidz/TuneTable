package com.darkvoidz.tunetable.desktop

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DesktopUpdateCheckerTest {

    @Test
    fun betasCountUp() {
        assertTrue(DesktopUpdateChecker.isNewer("2.0-beta2", "2.0-beta1"))
        assertFalse(DesktopUpdateChecker.isNewer("2.0-beta1", "2.0-beta1"))
        assertFalse(DesktopUpdateChecker.isNewer("2.0-beta1", "2.0-beta2"))
    }

    @Test
    fun aReleaseBeatsItsBetas() {
        assertTrue(DesktopUpdateChecker.isNewer("2.0", "2.0-beta3"))
        assertFalse(DesktopUpdateChecker.isNewer("2.0-beta3", "2.0"))
        assertTrue(DesktopUpdateChecker.isNewer("2.1-beta1", "2.0"))
    }
}
