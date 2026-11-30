package com.darkvoidz.tunetable.playback

import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test
import java.lang.reflect.Proxy

class SleepTimerTest {

    @Test
    fun customSliderSpansOneStepToTwelveHours() {
        assertEquals(SleepTimer.STEP_MINUTES, SleepTimer.minutesAt(0f))
        assertEquals(SleepTimer.MAX_MINUTES, SleepTimer.minutesAt(1f))
        // Dragged past either end, it stays inside the range.
        assertEquals(SleepTimer.STEP_MINUTES, SleepTimer.minutesAt(-0.5f))
        assertEquals(SleepTimer.MAX_MINUTES, SleepTimer.minutesAt(1.5f))
    }

    @Test
    fun customSliderLandsOnWholeSteps() {
        for (i in 0..100) {
            assertEquals(0, SleepTimer.minutesAt(i / 100f) % SleepTimer.STEP_MINUTES)
        }
    }

    @Test
    fun fractionOfIsTheInverseOfMinutesAt() {
        for (minutes in SleepTimer.STEP_MINUTES..SleepTimer.MAX_MINUTES step SleepTimer.STEP_MINUTES) {
            assertEquals(minutes, SleepTimer.minutesAt(SleepTimer.fractionOf(minutes)))
        }
    }

    @Test
    fun calculateFadeVolumeKeepsFullVolumeWhenDisabledOrOutsideWindow() {
        assertEquals(1.0f, SleepTimer.calculateFadeVolume(45_000L, fadeOutEnabled = true), 0.001f)
        assertEquals(1.0f, SleepTimer.calculateFadeVolume(30_000L, fadeOutEnabled = true), 0.001f)
        assertEquals(1.0f, SleepTimer.calculateFadeVolume(15_000L, fadeOutEnabled = false), 0.001f)
    }

    @Test
    fun calculateFadeVolumeFadesLinearlyDuringLastThirtySeconds() {
        assertEquals(0.5f, SleepTimer.calculateFadeVolume(15_000L, fadeOutEnabled = true), 0.001f)
        assertEquals(0.25f, SleepTimer.calculateFadeVolume(7_500L, fadeOutEnabled = true), 0.001f)
        assertEquals(0.0f, SleepTimer.calculateFadeVolume(0L, fadeOutEnabled = true), 0.001f)
        assertEquals(0.0f, SleepTimer.calculateFadeVolume(-100L, fadeOutEnabled = true), 0.001f)
    }

    private fun fakePlayer(): Player = Proxy.newProxyInstance(
        Player::class.java.classLoader,
        arrayOf(Player::class.java),
    ) { _, _, _ -> null } as Player

    @Test
    fun `sleep pause uses the session wrapper when one exists`() {
        val session = fakePlayer()
        val local = fakePlayer()
        assertSame(session, sleepPauseTarget(session, local))
    }

    @Test
    fun `sleep pause falls back to the local player without a session`() {
        val local = fakePlayer()
        assertSame(local, sleepPauseTarget(null, local))
    }

    @Test
    fun `sleep pause tolerates a torn-down service`() {
        assertEquals(null, sleepPauseTarget(null, null))
    }

    @Test
    fun spinDownStartsAtFullSpeedAndWindsDownToTheFloor() {
        assertEquals(1f, SleepTimer.spinDownRate(0f), 1e-6f)
        val end = SleepTimer.spinDownRate(1f)
        assert(end >= SleepTimer.SPIN_DOWN_FLOOR) { "never below the floor: $end" }
        assert(end < 0.3f) { "close to the floor by the end: $end" }
        // Out-of-range progress stays on the curve's ends.
        assertEquals(1f, SleepTimer.spinDownRate(-1f), 1e-6f)
        assertEquals(end, SleepTimer.spinDownRate(2f), 1e-6f)
    }

    @Test
    fun spinDownOnlyEverSlows() {
        var last = Float.MAX_VALUE
        for (i in 0..100) {
            val rate = SleepTimer.spinDownRate(i / 100f)
            assert(rate < last) { "rate rose at $i%" }
            last = rate
        }
    }

    @Test
    fun spinDownHoldsTheVolumeUntilTheTailThenEndsSilent() {
        assertEquals(1f, SleepTimer.spinDownGain(0f), 0f)
        assertEquals(1f, SleepTimer.spinDownGain(0.6f), 0f)
        val mid = SleepTimer.spinDownGain(0.85f)
        assert(mid > 0f && mid < 1f) { "falling in the tail: $mid" }
        assertEquals(0f, SleepTimer.spinDownGain(1f), 0f)
    }
}
