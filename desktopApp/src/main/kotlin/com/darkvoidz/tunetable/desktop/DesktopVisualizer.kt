package com.darkvoidz.tunetable.desktop

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The Now Playing visualizer's levels: the audio about to be heard, as [BANDS] bars from the
 * bass up, each 0..1.
 *
 * Fed by the audio engine with every block it hands the speakers, but only while a visualizer
 * is on screen ([active]); otherwise [feed] returns at once, so it costs nothing. The work is a
 * 2048-point FFT about 30 times a second, on the audio thread.
 */
internal object DesktopVisualizer {

    /** Set while a visualizer is drawn. */
    @Volatile
    var active: Boolean = false

    private val _levels = MutableStateFlow(FloatArray(BANDS))

    /** The latest bars, rising fast and falling slowly. */
    val levels: StateFlow<FloatArray> = _levels

    private val ring = FloatArray(SIZE)
    private var ringPos = 0
    private var lastNanos = 0L
    private val smoothed = FloatArray(BANDS)
    private val re = FloatArray(SIZE)
    private val im = FloatArray(SIZE)
    private val window = FloatArray(SIZE) { i -> (0.5 - 0.5 * cos(2 * PI * i / (SIZE - 1))).toFloat() }

    /** [count] interleaved samples of [channels] channels at [sampleRate], on their way out. */
    fun feed(samples: FloatArray, count: Int, channels: Int, sampleRate: Int) {
        if (!active || channels <= 0 || sampleRate <= 0) return
        var i = 0
        while (i + channels <= count) {
            var sum = 0f
            for (c in 0 until channels) sum += samples[i + c]
            ring[ringPos] = sum / channels
            ringPos = (ringPos + 1) % SIZE
            i += channels
        }
        val now = System.nanoTime()
        if (now - lastNanos < FRAME_NANOS) return
        lastNanos = now
        analyse(sampleRate)
    }

    /** Clears the bars, so a visualizer shown again doesn't start from the last song's. */
    fun reset() {
        smoothed.fill(0f)
        _levels.value = FloatArray(BANDS)
    }

    private fun analyse(sampleRate: Int) {
        for (k in 0 until SIZE) {
            re[k] = ring[(ringPos + k) % SIZE] * window[k]
            im[k] = 0f
        }
        fft(re, im)
        val binHz = sampleRate.toFloat() / SIZE
        val out = FloatArray(BANDS)
        for (b in 0 until BANDS) {
            // Spaced evenly in pitch, not in Hz, so the bass gets as many bars as the treble.
            val lo = LOW_HZ * (HIGH_HZ / LOW_HZ).pow(b / BANDS.toFloat())
            val hi = LOW_HZ * (HIGH_HZ / LOW_HZ).pow((b + 1) / BANDS.toFloat())
            val from = (lo / binHz).toInt().coerceIn(1, SIZE / 2 - 1)
            val to = (hi / binHz).toInt().coerceIn(from + 1, SIZE / 2)
            var peak = 0f
            for (k in from until to) {
                val m = sqrt(re[k] * re[k] + im[k] * im[k])
                if (m > peak) peak = m
            }
            val db = 20f * log10((peak / (SIZE / 4f)).coerceAtLeast(1e-6f))
            val level = ((db - FLOOR_DB) / -FLOOR_DB).coerceIn(0f, 1f)
            smoothed[b] = if (level > smoothed[b]) {
                smoothed[b] + (level - smoothed[b]) * RISE
            } else {
                smoothed[b] + (level - smoothed[b]) * FALL
            }
            out[b] = smoothed[b]
        }
        _levels.value = out
    }

    /** In-place radix-2 FFT. */
    private fun fft(re: FloatArray, im: FloatArray) {
        val n = re.size
        var j = 0
        for (i in 1 until n) {
            var bit = n shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                var t = re[i]; re[i] = re[j]; re[j] = t
                t = im[i]; im[i] = im[j]; im[j] = t
            }
        }
        var len = 2
        while (len <= n) {
            val angle = -2 * PI / len
            val wRe = cos(angle).toFloat()
            val wIm = sin(angle).toFloat()
            var start = 0
            while (start < n) {
                var curRe = 1f
                var curIm = 0f
                for (k in 0 until len / 2) {
                    val a = start + k
                    val b = a + len / 2
                    val tRe = re[b] * curRe - im[b] * curIm
                    val tIm = re[b] * curIm + im[b] * curRe
                    re[b] = re[a] - tRe
                    im[b] = im[a] - tIm
                    re[a] += tRe
                    im[a] += tIm
                    val nextRe = curRe * wRe - curIm * wIm
                    curIm = curRe * wIm + curIm * wRe
                    curRe = nextRe
                }
                start += len
            }
            len = len shl 1
        }
    }

    const val BANDS = 56
    private const val SIZE = 2048
    private const val FRAME_NANOS = 33_000_000L
    private const val LOW_HZ = 40f
    private const val HIGH_HZ = 16_000f
    private const val FLOOR_DB = -62f
    private const val RISE = 0.65f
    private const val FALL = 0.18f
}
