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
        VisualiserFeed.onBeat = null
        VisualiserFeed.clear()
    }

    /** A kick every [periodMs] over a quiet pad, mono-in-stereo. */
    private fun kicks(rate: Int, seconds: Int, periodMs: Int, from: Int = 0, to: Int = Int.MAX_VALUE): FloatArray {
        val frames = rate * seconds
        val out = FloatArray(frames * 2)
        val period = rate * periodMs / 1000
        for (f in 0 until frames) {
            var v = 0.05 * sin(2 * PI * 330.0 * f / rate)
            val k = f % period
            val n = f / period
            if (n in from until to && k < rate * 0.12) {
                val t = k.toDouble() / rate
                v += 0.8 * Math.exp(-t * 30) * sin(2 * PI * (55.0 + 90 * Math.exp(-t * 40)) * t)
            }
            out[f * 2] = v.toFloat(); out[f * 2 + 1] = v.toFloat()
        }
        return out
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

    @Test
    fun `beats land on the kicks, within a few milliseconds`() {
        VisualiserFeed.watch()
        VisualiserFeed.clear()
        val rate = 48_000
        val beats = mutableListOf<Long>()
        VisualiserFeed.onBeat = { due, predicted -> if (!predicted) beats += due }
        val audio = kicks(rate, 8, 500)
        val start = System.nanoTime()
        // One call, so each due time is the call's moment plus that sample's place.
        VisualiserFeed.offer(audio, audio.size / 2, 2, rate, 0L)
        // The first ~0.15 s only fills the history the threshold needs.
        val ms = beats.map { (it - start) / 1e6 }.filter { it > 300 }
        assertTrue("found $ms", ms.size in 14..15)
        for (m in ms) {
            val off = m - Math.round(m / 500.0) * 500.0
            // Found no later than 25 ms after the kick starts, and never before it.
            assertTrue("beat at $m ms: $ms", off > -2 && off < 25)
        }
        val frame = VisualiserFeed.Frame()
        VisualiserFeed.read(Long.MAX_VALUE, frame)
        assertEquals(120f, frame.bpm, 3f)
    }

    @Test
    fun `a settled tempo carries the beat through a quiet bar`() {
        VisualiserFeed.watch()
        VisualiserFeed.clear()
        val rate = 48_000
        var predicted = 0
        VisualiserFeed.onBeat = { _, p -> if (p) predicted++ }
        // Kicks for 12 beats, then 4 beats of pad only.
        val audio = kicks(rate, 8, 500, to = 12)
        VisualiserFeed.offer(audio, audio.size / 2, 2, rate, 0L)
        assertTrue("predicted $predicted", predicted in 3..4)
    }

    @Test
    fun `gaps between beats fold into one beat at 60 to 180 a minute`() {
        assertEquals(500_000_000L, VisualiserFeed.foldPeriod(250_000_000L))
        assertEquals(1_000_000_000L, VisualiserFeed.foldPeriod(2_000_000_000L))
        assertEquals(750_000_000L, VisualiserFeed.foldPeriod(1_500_000_000L))
    }
}
