package com.darkvoidz.tunetable

import com.darkvoidz.tunetable.data.settings.VinylPreset
import com.darkvoidz.tunetable.data.settings.VinylSettings
import com.darkvoidz.tunetable.playback.VinylProcessor
import com.darkvoidz.tunetable.playback.VinylSound
import com.darkvoidz.tunetable.playback.audio.AudioBlock
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10
import kotlin.math.sqrt

/** What the Lo-fi preset's reverb actually does to a click: how loud, and for how long. */
class VinylReverbProbeTest {
    @After fun off() { VinylSound.enabled = false }

    @Test
    fun slowedPresetHasAReverbTail() {
        val a = VinylSettings.presetAmounts(VinylPreset.SLOWED)
        VinylSound.apply {
            enabled = true; crackle = 0f; warmth = a.warmth; wobble = 0f; muffle = a.muffle; echo = a.echo; grit = a.grit
        }
        val sr = 44_100
        val p = VinylProcessor().apply { configure(sr, 2) }
        val seconds = 6
        val total = sr * seconds
        val out = FloatArray(total)
        var written = 0
        var first = true
        while (written < total) {
            val n = minOf(4096, total - written)
            val b = AudioBlock(channelCount = 2, capacityFrames = 4096)
            b.setFrameCount(n)
            if (first) { b.samples[0] = 0.8f; b.samples[1] = 0.8f; first = false }
            p.process(b)
            for (f in 0 until n) out[written + f] = b.samples[f * 2]
            written += n
        }
        fun rmsDb(from: Double, to: Double): Double {
            val s = (from * sr).toInt(); val e = (to * sr).toInt()
            var acc = 0.0
            for (i in s until e) acc += out[i] * out[i]
            return 20 * log10(sqrt(acc / (e - s)) + 1e-12)
        }
        val early = rmsDb(0.03, 0.25)
        val half = rmsDb(0.45, 0.55)
        val one = rmsDb(0.95, 1.05)
        val two = rmsDb(1.95, 2.05)
        val three = rmsDb(2.95, 3.05)
        val five = rmsDb(4.9, 5.0)
        val peak = out.maxOf { kotlin.math.abs(it) }
        // How loud the room is against steady music: white noise through Lo-fi
        // with and without its reverb, a few seconds in.
        fun noiseDb(withReverb: Boolean, dryOnly: Boolean = false): Double {
            VinylSound.echo = if (withReverb) a.echo else 0f
            val q = VinylProcessor().apply { configure(sr, 2) }
            val rnd = java.util.Random(7)
            var acc = 0.0; var count = 0
            repeat(sr * 4 / 4096) { block ->
                val b = AudioBlock(channelCount = 2, capacityFrames = 4096)
                b.setFrameCount(4096)
                for (i in 0 until 8192) b.samples[i] = (rnd.nextGaussian() * 0.1).toFloat()
                q.process(b)
                if (block > 20) for (i in 0 until 8192 step 2) { acc += b.samples[i] * b.samples[i]; count++ }
            }
            return 20 * log10(sqrt(acc / count))
        }
        VinylSound.echo = a.echo
        val dryNoise = noiseDb(false)
        val wetNoise = noiseDb(true)
        println("SLOWED LEVEL dry=%.1f with-reverb=%.1f dB".format(dryNoise, wetNoise))
        // The room stays under the song, and the whole stays near its level.
        assertTrue(wetNoise < dryNoise + 3)
        println("SLOWED REVERB early=%.1f 0.5s=%.1f 1s=%.1f 2s=%.1f 3s=%.1f 5s=%.1f dB peak=%.3f".format(early, half, one, two, three, five, peak))
        // An audible room a second on, gone by five, and never louder than the click.
        assertTrue(one > early - 30)
        assertTrue(five < early - 45)
        assertTrue(peak < 1.2f)
    }
}
