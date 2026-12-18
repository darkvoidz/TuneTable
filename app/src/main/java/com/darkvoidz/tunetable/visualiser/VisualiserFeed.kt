package com.darkvoidz.tunetable.visualiser

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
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
    private const val HOP = 256
    private const val RING = 96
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
        /** Counts every beat so far; a reader that skips frames still sees each one. */
        var beatCount = 0L
        /** How hard the newest beat hit, 0..1 (a predicted beat is softer). */
        var beatStrength = 0f
        /** The tempo the beats settled into, or 0 while unsure. */
        var bpm = 0f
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
    private var lastBeatNanos = 0L

    // Onset detection: how much the low end (and, less, everything) grew since
    // the last window, against a threshold that follows the last second.
    private val prevMag = FloatArray(N / 2)
    private var havePrev = false
    private const val FLUX_HISTORY = 180
    private val flux = FloatArray(FLUX_HISTORY)
    private var fluxCount = 0
    private var armed = true
    private var beatCount = 0L
    private var predictedRun = 0

    // Tempo: the gaps between recent real beats, folded into 60..180 a minute.
    private val beatTimes = LongArray(16)
    private var beatTimesCount = 0
    private var periodNanos = 0L
    private var tempoSure = false

    /** For tests: told of every beat as (when it plays, predicted). */
    internal var onBeat: ((Long, Boolean) -> Unit)? = null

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
                // A quarter window on: a fresh picture about every 5 ms.
                System.arraycopy(window, HOP, window, 0, N - HOP)
                filled = N - HOP
            }
            f++
        }
    }

    /** Called when playback stops or the stream is reset; drops half-filled windows. */
    fun clear() {
        filled = 0
        havePrev = false
        fluxCount = 0
        beatTimesCount = 0
        periodNanos = 0L
        tempoSure = false
        lastBeatNanos = 0L
        armed = true
        predictedRun = 0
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
        // Spectral flux on log-squashed magnitudes: the low end (kick) counts
        // most, the rest (snare, hats) a little.
        val binHz = edgesRate.toFloat() / N
        val lowTop = max(2, (220f / binHz).toInt())
        val highTop = min(N / 2 - 1, (8000f / binHz).toInt())
        var low = 0f
        var all = 0f
        for (k in 1..highTop) {
            val m = sqrt(re[k] * re[k] + im[k] * im[k]) / (N / 4f)
            val c = ln(1f + 200f * m)
            if (havePrev) {
                val d = c - prevMag[k]
                if (d > 0f) {
                    if (k <= lowTop) low += d
                    all += d
                }
            }
            prevMag[k] = c
        }
        val onset = if (havePrev) low / lowTop + 0.35f * all / highTop else 0f
        havePrev = true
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
        // Threshold from the last second of flux: its mean plus 1.6 spreads.
        var mean = 0f
        var spread = 0f
        val n = min(fluxCount, FLUX_HISTORY)
        if (n > 0) {
            for (i in 0 until n) mean += flux[i]
            mean /= n
            for (i in 0 until n) spread += (flux[i] - mean) * (flux[i] - mean)
            spread = sqrt(spread / n)
        }
        flux[fluxCount % FLUX_HISTORY] = onset
        fluxCount++
        val threshold = mean + 1.6f * spread
        val gap = dueNanos - lastBeatNanos
        var beat = false
        var strength = 0f
        if (onset < mean + 0.4f * spread) armed = true
        if (n >= 20 && armed && frame.level > 0.02f && onset > threshold && onset > 0.004f && gap > 170_000_000L) {
            beat = true
            armed = false
            strength = ((onset - mean) / (3.5f * spread + 1e-6f)).coerceIn(0.55f, 1f)
            noteBeat(dueNanos)
            predictedRun = 0
        } else if (tempoSure && periodNanos > 0 && frame.level > 0.04f && predictedRun < 4 &&
            gap >= periodNanos + 35_000_000L
        ) {
            // The beat the tempo says is due here, when the music went quiet on it.
            beat = true
            strength = 0.5f
            predictedRun++
        }
        if (beat) {
            lastBeatNanos = dueNanos
            beatCount++
            onBeat?.invoke(dueNanos, strength == 0.5f && predictedRun > 0)
        }
        frame.beat = beat
        frame.beatCount = beatCount
        frame.beatStrength = if (beat) strength else ring[((written + RING) % RING).toInt()].beatStrength
        frame.bpm = if (tempoSure && periodNanos > 0) 60e9f / periodNanos else 0f
        frame.dueNanos = dueNanos
        written++
    }

    /** Remembers a real beat and re-estimates the tempo from the gaps between them. */
    private fun noteBeat(at: Long) {
        if (beatTimesCount > 0 && at - beatTimes[(beatTimesCount - 1) % beatTimes.size] > 2_000_000_000L) {
            beatTimesCount = 0
            tempoSure = false
        }
        beatTimes[beatTimesCount % beatTimes.size] = at
        beatTimesCount++
        val count = min(beatTimesCount, beatTimes.size)
        if (count < 6) return
        val gaps = LongArray(count - 1)
        val start = beatTimesCount - count
        for (i in 0 until count - 1) {
            val a = beatTimes[(start + i) % beatTimes.size]
            val b = beatTimes[(start + i + 1) % beatTimes.size]
            gaps[i] = foldPeriod(b - a)
        }
        // The gap most others agree with, within 6 %.
        var best = 0L
        var bestVotes = 0
        for (g in gaps) {
            var votes = 0
            var sum = 0L
            for (h in gaps) if (kotlin.math.abs(h - g) <= g * 6 / 100) { votes++; sum += h }
            if (votes > bestVotes) { bestVotes = votes; best = sum / votes }
        }
        tempoSure = bestVotes * 2 >= gaps.size
        if (tempoSure) periodNanos = best
    }

    /** Folds a gap between beats into one beat at 60..180 a minute. */
    internal fun foldPeriod(gap: Long): Long {
        var g = gap
        while (g > 1_000_000_000L) g /= 2
        while (g in 1 until 333_333_333L) g *= 2
        return g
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
                into.beatCount = f.beatCount
                into.beatStrength = f.beatStrength
                into.bpm = f.bpm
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
