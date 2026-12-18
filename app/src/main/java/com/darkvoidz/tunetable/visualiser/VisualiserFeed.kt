package com.darkvoidz.tunetable.visualiser

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the visualisers draw from: the music as it leaves TuneTable's own
 * audio chain, after the equaliser, so no microphone permission is needed.
 *
 * The audio thread hands every block of the audible deck to [offer]; while
 * nothing is watching ([watchers] is zero) that is a single volatile read and
 * nothing else. While a visualiser shows, the block is folded to mono, cut
 * into 1,024-sample windows and turned into [BANDS] spectrum bands, a
 * [WAVE]-point waveform, a level and a beat flag.
 *
 * The audio is analysed before it is heard (the output buffer sits between),
 * so each frame carries the moment it will actually play, and [read] hands
 * the UI the newest frame that is due. Frames are kept in a small ring; a
 * reader may see one half-written, which only ever shows as one odd frame.
 */
object VisualiserFeed {
    const val BANDS = 48
    const val WAVE = 256
    private const val N = 1024
    private const val HOP = 512
    private const val RING = 48
    private const val MAX_LEAD_US = 1_500_000L
    private const val DISPLAY_LAG_US = 50_000L

    /** How many visualisers are on screen; analysis only runs above zero. */
    @Volatile
    private var watchers = 0

    fun watch() = synchronized(this) { watchers++ }
    fun unwatch() = synchronized(this) { watchers = max(0, watchers - 1) }
    val watching: Boolean get() = watchers > 0

    class Frame {
        val bands = FloatArray(BANDS)
        val wave = FloatArray(WAVE)
        var level = 0f
        var beat = false
        var dueNanos = 0L
    }

    private val ring = Array(RING) { Frame() }
    @Volatile
    private var written = -1L

    // Audio-thread state.
    private val window = FloatArray(N)
    private var filled = 0
    private val re = FloatArray(N)
    private val im = FloatArray(N)
    private val hann = FloatArray(N) { (0.5 - 0.5 * cos(2 * PI * it / (N - 1))).toFloat() }
    private var bandEdges = IntArray(BANDS + 1)
    private var edgesRate = 0
    private var bassAverage = 0f
    private var lastBeatNanos = 0L

    /**
     * Called on the audio thread with interleaved Float32 [samples] of the deck
     * the listener hears. [leadUs] is how far ahead of the speaker this block is.
     */
    fun offer(samples: FloatArray, frames: Int, channels: Int, sampleRate: Int, leadUs: Long) {
        if (watchers == 0 || frames <= 0 || channels <= 0 || sampleRate <= 0) return
        if (edgesRate != sampleRate) buildEdges(sampleRate)
        // The screen shows a frame a little after it is drawn; start that much sooner.
        val lead = (leadUs - DISPLAY_LAG_US).coerceIn(0L, MAX_LEAD_US)
        val now = System.nanoTime()
        var f = 0
        while (f < frames) {
            var mono = 0f
            val base = f * channels
            for (c in 0 until channels) mono += samples[base + c]
            window[filled++] = mono / channels
            if (filled == N) {
                val offsetUs = (f.toLong() * 1_000_000L) / sampleRate
                analyse(now + (lead + offsetUs) * 1_000L)
                // Half the window again: a fresh picture every ~11 ms, not every ~21.
                System.arraycopy(window, HOP, window, 0, N - HOP)
                filled = N - HOP
            }
            f++
        }
    }

    /** Called when playback stops or the stream is reset; drops half-filled windows. */
    fun clear() {
        filled = 0
    }

    private fun buildEdges(rate: Int) {
        val low = 40.0
        val high = min(16_000.0, rate / 2.0 - 1)
        val binHz = rate.toDouble() / N
        val edges = IntArray(BANDS + 1)
        var prev = 0
        for (i in 0..BANDS) {
            val hz = low * (high / low).pow(i.toDouble() / BANDS)
            var bin = (hz / binHz).toInt().coerceIn(1, N / 2 - 1)
            if (i > 0 && bin <= prev) bin = min(prev + 1, N / 2 - 1)
            edges[i] = bin
            prev = bin
        }
        bandEdges = edges
        edgesRate = rate
    }

    private fun analyse(dueNanos: Long) {
        val slot = ((written + 1) % RING).toInt()
        val frame = ring[slot]
        var sum = 0f
        for (i in 0 until N) {
            val s = window[i]
            sum += s * s
            re[i] = s * hann[i]
            im[i] = 0f
        }
        for (i in 0 until WAVE) frame.wave[i] = window[i * (N / WAVE)].coerceIn(-1f, 1f)
        frame.level = min(1f, sqrt(sum / N) * 2.2f)
        fft(re, im)
        val edges = bandEdges
        var bass = 0f
        for (b in 0 until BANDS) {
            var peak = 0f
            for (k in edges[b] until max(edges[b] + 1, edges[b + 1])) {
                val m = re[k] * re[k] + im[k] * im[k]
                if (m > peak) peak = m
            }
            val mag = sqrt(peak) / (N / 4f)
            val db = if (mag > 1e-7f) 20f * log10(mag) else -140f
            val v = ((db + 62f) / 56f).coerceIn(0f, 1f)
            frame.bands[b] = v
            if (b < 6) bass += v
        }
        bass /= 6f
        bassAverage = if (bassAverage == 0f) bass else bassAverage * 0.92f + bass * 0.08f
        val beat = bass > 0.25f && bass > bassAverage * 1.18f && dueNanos - lastBeatNanos > 230_000_000L
        if (beat) lastBeatNanos = dueNanos
        frame.beat = beat
        frame.dueNanos = dueNanos
        written++
    }

    /**
     * Copies the newest frame due by [nowNanos] into [into]. Returns how many
     * nanoseconds old it is, or -1 when no frame is due (nothing playing, or
     * the music bypasses the app's audio chain).
     */
    fun read(nowNanos: Long, into: Frame): Long {
        val top = written
        if (top < 0) return -1
        var n = top
        val oldest = max(0L, top - RING + 1)
        while (n >= oldest) {
            val f = ring[(n % RING).toInt()]
            if (f.dueNanos <= nowNanos) {
                System.arraycopy(f.bands, 0, into.bands, 0, BANDS)
                System.arraycopy(f.wave, 0, into.wave, 0, WAVE)
                into.level = f.level
                into.beat = f.beat
                into.dueNanos = f.dueNanos
                return nowNanos - f.dueNanos
            }
            n--
        }
        return -1
    }

    /** In-place iterative radix-2 FFT; [re] and [im] are length [N]. */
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
            val ang = -2.0 * PI / len
            val wr = cos(ang).toFloat()
            val wi = sin(ang).toFloat()
            var i = 0
            while (i < n) {
                var cr = 1f
                var ci = 0f
                for (k in 0 until len / 2) {
                    val a = i + k
                    val b = a + len / 2
                    val xr = re[b] * cr - im[b] * ci
                    val xi = re[b] * ci + im[b] * cr
                    re[b] = re[a] - xr
                    im[b] = im[a] - xi
                    re[a] += xr
                    im[a] += xi
                    val ncr = cr * wr - ci * wi
                    ci = cr * wi + ci * wr
                    cr = ncr
                }
                i += len
            }
            len = len shl 1
        }
    }
}
