package com.darkvoidz.tunetable.visualiser

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class VisualiserFeedTest {
    @After
    fun tearDown() {
        while (VisualiserFeed.watching) VisualiserFeed.unwatch()
    }

    private fun tone(hz: Double, rate: Int, frames: Int, channels: Int = 2): FloatArray {
        val out = FloatArray(frames * channels)
        for (f in 0 until frames) {
            val v = (0.6 * sin(2 * PI * hz * f / rate)).toFloat()
            for (c in 0 until channels) out[f * channels + c] = v
        }
        return out
    }

    @Test
    fun `nothing is analysed while no visualiser watches`() {
        val frame = VisualiserFeed.Frame()
        val before = VisualiserFeed.read(Long.MAX_VALUE, frame)
        VisualiserFeed.offer(tone(1000.0, 48_000, 4096), 4096, 2, 48_000, 0L)
        val after = VisualiserFeed.read(Long.MAX_VALUE, frame)
        // Either still nothing, or exactly what was there before.
        assertEquals(before < 0, after < 0)
    }

    @Test
    fun `a tone lights the band it sits in, low notes to the left`() {
        VisualiserFeed.watch()
        val rate = 48_000
        VisualiserFeed.offer(tone(1000.0, rate, 8192), 8192, 2, rate, 0L)
        val frame = VisualiserFeed.Frame()
        assertTrue(VisualiserFeed.read(Long.MAX_VALUE, frame) >= 0)
        val loudest = frame.bands.indices.maxByOrNull { frame.bands[it] }!!
        // 40 Hz..16 kHz in 48 log steps puts 1 kHz about halfway up.
        assertTrue("band $loudest", loudest in 20..32)
        assertTrue(frame.bands[0] < frame.bands[loudest])
        assertTrue(frame.level > 0.3f)
    }

    @Test
    fun `a frame is not handed out before it is heard`() {
        VisualiserFeed.watch()
        val rate = 48_000
        val now = System.nanoTime()
        VisualiserFeed.offer(tone(200.0, rate, 2048), 2048, 2, rate, 1_000_000L)
        val frame = VisualiserFeed.Frame()
        val age = VisualiserFeed.read(now + 500_000_000L, frame)
        // Anything handed out half a second in must be an older frame, due by then.
        if (age >= 0) assertTrue(frame.dueNanos <= now + 500_000_000L)
        assertTrue(VisualiserFeed.read(now + 2_000_000_000L, frame) >= 0)
    }
}
