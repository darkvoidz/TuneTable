package com.darkvoidz.tunetable

import com.darkvoidz.tunetable.data.settings.VinylPreset
import com.darkvoidz.tunetable.data.settings.VinylSettings
import com.darkvoidz.tunetable.playback.VinylProcessor
import com.darkvoidz.tunetable.playback.VinylSound
import com.darkvoidz.tunetable.playback.audio.AudioBlock
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sin

/**
 * Not a check: renders listening samples of every Vinyl Sound preset, so the
 * sound can be judged by ear before a build. Runs only when the
 * VINYL_RENDER_DIR environment variable names a folder to write them to.
 *
 * The music is made here — keys, bass, drums and a melody, a few bars at a
 * lo-fi tempo — then each preset plays it at its own speed (pitch with it,
 * as the player does) through [VinylProcessor].
 */
class VinylPreviewRender {

    private val sr = 44_100

    @Test
    fun renderPresets() {
        val dir = System.getenv("VINYL_RENDER_DIR")
        assumeTrue(dir != null)
        val out = File(dir!!).apply { mkdirs() }
        val music = compose()
        listOf(
            "1-off" to VinylPreset.OFF,
            "2-light" to VinylPreset.LIGHT,
            "3-classic" to VinylPreset.CLASSIC,
            "4-worn" to VinylPreset.WORN,
            "5-lofi" to VinylPreset.LOFI,
            "6-slowed-reverb" to VinylPreset.SLOWED,
        ).forEach { (name, preset) ->
            val a = VinylSettings.presetAmounts(preset)
            writeWav(File(out, "$name.wav"), render(music, if (preset == VinylPreset.OFF) null else a.speed, a, preset != VinylPreset.OFF))
        }
        // The fastest speed, on a Light record.
        val light = VinylSettings.presetAmounts(VinylPreset.LIGHT)
        writeWav(File(out, "7-78rpm-sped-up.wav"), render(music, 1.15f, light, true))
    }

    private fun render(music: FloatArray, speed: Float?, a: com.darkvoidz.tunetable.data.settings.VinylAmounts, on: Boolean): FloatArray {
        // Speed and pitch together: read the music faster or slower.
        val rate = speed ?: 1f
        val frames = ((music.size / 2) / rate).toInt()
        val sped = FloatArray(frames * 2)
        for (f in 0 until frames) {
            val pos = f * rate
            val i = floor(pos).toInt().coerceAtMost(music.size / 2 - 2)
            val t = pos - i
            for (c in 0..1) sped[f * 2 + c] = music[i * 2 + c] * (1 - t) + music[(i + 1) * 2 + c] * t
        }
        VinylSound.apply {
            enabled = on; crackle = a.crackle; warmth = a.warmth; wobble = a.wobble; muffle = a.muffle; echo = a.echo; grit = a.grit
        }
        val p = VinylProcessor().apply { configure(sr, 2) }
        var done = 0
        while (done < frames) {
            val n = minOf(4096, frames - done)
            val b = AudioBlock(channelCount = 2, capacityFrames = 4096)
            b.setFrameCount(n)
            System.arraycopy(sped, done * 2, b.samples, 0, n * 2)
            p.process(b)
            System.arraycopy(b.samples, 0, sped, done * 2, n * 2)
            done += n
        }
        VinylSound.enabled = false
        return sped
    }

    /** About eleven seconds: Am7 – Dm7 – G7 – Cmaj7 at 85 bpm, twice through the last bar. */
    private fun compose(): FloatArray {
        val bpm = 85.0
        val beat = 60.0 / bpm
        val bars = 4
        val total = (bars * 4 * beat * sr).toInt() + sr
        val l = FloatArray(total); val r = FloatArray(total)
        val chords = listOf(
            listOf(57, 60, 64, 67), listOf(50, 57, 60, 65), listOf(55, 59, 62, 65), listOf(48, 55, 59, 64),
        )
        fun hz(n: Int) = 440.0 * Math.pow(2.0, (n - 69) / 12.0)
        fun add(start: Double, len: Double, gainL: Float, gainR: Float, voice: (Double) -> Double) {
            val s = (start * sr).toInt(); val e = minOf(total, s + (len * sr).toInt())
            for (i in s until e) {
                val v = voice((i - s).toDouble() / sr).toFloat()
                l[i] += v * gainL; r[i] += v * gainR
            }
        }
        // Electric piano: a sine and its octave, with a soft bell and a decay.
        fun keys(n: Int) = { t: Double ->
            val f = hz(n)
            (sin(2 * PI * f * t) + 0.35 * sin(4 * PI * f * t) + 0.12 * sin(6 * PI * f * t) * exp(-t * 6)) * exp(-t * 1.1) * 0.09
        }
        val rnd = java.util.Random(3)
        val noise = DoubleArray(sr) { rnd.nextGaussian() }
        for (bar in 0 until bars) {
            val t0 = bar * 4 * beat
            chords[bar].forEachIndexed { k, n ->
                add(t0 + k * 0.025, 4 * beat, if (k % 2 == 0) 1f else 0.7f, if (k % 2 == 0) 0.7f else 1f, keys(n))
            }
            // Bass on the root.
            val root = chords[bar][0] - 12
            for (q in listOf(0.0, 2.5)) add(t0 + q * beat, beat * 1.3, 1f, 1f) { t ->
                (sin(2 * PI * hz(root) * t) + 0.25 * sin(4 * PI * hz(root) * t)) * exp(-t * 2.5) * 0.22
            }
            for (q in 0 until 4) {
                val tb = t0 + q * beat
                // Kick on 1 and 3, snare on 2 and 4, hats on the eighths.
                if (q % 2 == 0) add(tb, 0.3, 1f, 1f) { t -> sin(2 * PI * (50 + 90 * exp(-t * 30)) * t) * exp(-t * 9) * 0.5 }
                else add(tb, 0.25, 1f, 1f) { t -> noise[(t * sr).toInt() % sr] * exp(-t * 18) * 0.12 + sin(2 * PI * 190 * t) * exp(-t * 25) * 0.15 }
                for (h in 0..1) add(tb + h * beat / 2, 0.06, 0.8f, 1f) { t ->
                    val x = noise[((t * sr).toInt() * 7) % sr] - noise[((t * sr).toInt() * 7 + 1) % sr]
                    x * exp(-t * 60) * 0.03
                }
            }
            // A slow melody over the top.
            val tune = listOf(76, 74, 72, 71)
            add(t0 + 1.5 * beat, 2 * beat, 0.8f, 1f) { t -> sin(2 * PI * hz(tune[bar]) * t) * (1 - exp(-t * 20)) * exp(-t * 0.8) * 0.07 }
        }
        val music = FloatArray(total * 2)
        var peak = 0f
        for (i in 0 until total) { peak = maxOf(peak, kotlin.math.abs(l[i]), kotlin.math.abs(r[i])) }
        val g = 0.5f / peak
        for (i in 0 until total) { music[i * 2] = l[i] * g; music[i * 2 + 1] = r[i] * g }
        return music
    }

    private fun writeWav(file: File, data: FloatArray) {
        DataOutputStream(FileOutputStream(file).buffered()).use { o ->
            fun le32(v: Int) { o.writeByte(v); o.writeByte(v shr 8); o.writeByte(v shr 16); o.writeByte(v shr 24) }
            fun le16(v: Int) { o.writeByte(v); o.writeByte(v shr 8) }
            val bytes = data.size * 2
            o.writeBytes("RIFF"); le32(36 + bytes); o.writeBytes("WAVE")
            o.writeBytes("fmt "); le32(16); le16(1); le16(2); le32(sr); le32(sr * 4); le16(4); le16(16)
            o.writeBytes("data"); le32(bytes)
            for (x in data) le16((x.coerceIn(-1f, 1f) * 32767).toInt())
        }
    }
}
