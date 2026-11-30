package com.darkvoidz.tunetable.playback

import com.darkvoidz.tunetable.playback.audio.AudioBlock
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Vinyl Sound: what a record, a worn tape or a lo-fi sampler does to a song,
 * laid over it as it plays. In signal order:
 *
 *  - **Wobble** — wow and flutter: the pitch drifting with the platter's turn
 *    (0.55 Hz at 33⅓), a slow random drift on top so it never sounds like a
 *    test tone, and a faint faster flutter.
 *  - **Warmth** — the record's tone: a bass shelf up, a treble shelf down, a
 *    little scoop at the presence peak, a gently asymmetric (tube-like)
 *    saturation, and the bass folded to mono with the stereo narrowed, as a
 *    cut record is.
 *  - **Crackle** — surface noise: a constant fine crackle bed, occasional
 *    pops, hiss and a breath of rumble, the crackle thickening and thinning
 *    once per revolution.
 *  - **Muffle** — bandwidth: a steep low-pass falling from about 16 kHz to
 *    under 3 kHz and a high-pass rising to about 150 Hz, so the song is thin
 *    and dull the way a cassette or a sample off a record is. The surface
 *    noise goes through it too.
 *  - **Grit** — the sampler: a tape-style compressor that glues the song
 *    together, then bit and sample-rate reduction.
 *  - **Reverb** — a Freeverb room, fed through a band-pass so the tail is
 *    neither boomy nor fizzy.
 *
 * Every amount is read from [VinylSound] each block, so a control moves the
 * sound at once. With the effect off it returns before touching a sample,
 * like every other stage in the chain.
 */
class VinylProcessor {

    private var sampleRate = 44_100
    private var channels = 2

    // ---- Wobble ----
    private var wobbleBuf = FloatArray(0)
    private var wobbleFrames = 0
    private var wobbleWrite = 0
    private var wowPhase = 0.0
    private var flutterPhase = 0.0
    private var drift = 0f
    private var driftTarget = 0f
    private var driftCounter = 0

    // ---- Warmth ----
    private val lowShelf = Biquad()
    private val highShelf = Biquad()
    private val presence = Biquad()
    private val sideBassCut = Biquad()
    private val dcBlock = Biquad()

    // ---- Crackle ----
    private val crackleTone = Biquad()
    private val popTone = Biquad()
    private val hissTone = Biquad()
    private val rumbleTone = Biquad()
    private var rotationPhase = 0.0
    private var rng = 0x2545F491

    // ---- Muffle ----
    private val muffleLow1 = Biquad()
    private val muffleLow2 = Biquad()
    private val muffleHigh = Biquad()

    // ---- Grit ----
    private var compEnv = 0f
    private var holdCounter = 0
    private var held = FloatArray(2)

    // ---- Reverb: per channel, eight combs and four all-passes ----
    private val reverbBand1 = Biquad()
    private val reverbBand2 = Biquad()
    private var combs: Array<Array<FloatArray>> = emptyArray()
    private var combIndex: Array<IntArray> = emptyArray()
    private var combFilter: Array<FloatArray> = emptyArray()
    private var allpasses: Array<Array<FloatArray>> = emptyArray()
    private var allpassIndex: Array<IntArray> = emptyArray()
    private var preDelay: Array<FloatArray> = emptyArray()
    private var preIndex = 0

    /** The amounts the coefficients were last worked out for; see [updateFilters]. */
    private var tunedFor = FloatArray(4) { -1f }

    fun configure(sampleRate: Int, channelCount: Int) {
        this.sampleRate = sampleRate.coerceAtLeast(8_000)
        this.channels = channelCount.coerceIn(1, 8)
        held = FloatArray(channels)
        listOf(
            lowShelf, highShelf, presence, sideBassCut, dcBlock, crackleTone, popTone, hissTone, rumbleTone,
            muffleLow1, muffleLow2, muffleHigh, reverbBand1, reverbBand2,
        ).forEach { it.resize(channels) }
        // 40 ms of wobble room: far more than the deepest wow needs.
        wobbleFrames = (this.sampleRate * 0.04).toInt()
        wobbleBuf = FloatArray(wobbleFrames * channels)
        // Freeverb's tunings, written for 44.1 kHz and scaled to the rate in use.
        val scale = this.sampleRate / 44_100.0
        combs = Array(channels) { c ->
            Array(COMB_TUNING.size) { i -> FloatArray(((COMB_TUNING[i] + c * STEREO_SPREAD) * scale).toInt().coerceAtLeast(1)) }
        }
        combIndex = Array(channels) { IntArray(COMB_TUNING.size) }
        combFilter = Array(channels) { FloatArray(COMB_TUNING.size) }
        allpasses = Array(channels) { c ->
            Array(ALLPASS_TUNING.size) { i -> FloatArray(((ALLPASS_TUNING[i] + c * STEREO_SPREAD) * scale).toInt().coerceAtLeast(1)) }
        }
        allpassIndex = Array(channels) { IntArray(ALLPASS_TUNING.size) }
        preDelay = Array(channels) { FloatArray((this.sampleRate * 0.02).toInt().coerceAtLeast(1)) }
        // Fixed filters: their shape never depends on an amount.
        val sr = this.sampleRate.toDouble()
        sideBassCut.highPass(sr, 160.0, 0.707)
        dcBlock.highPass(sr, 18.0, 0.707)
        crackleTone.bandPass(sr, 3_200.0, 0.9)
        popTone.bandPass(sr, 1_400.0, 0.6)
        hissTone.highPass(sr, 4_500.0, 0.707)
        rumbleTone.lowPass(sr, 45.0, 0.707)
        reverbBand1.highPass(sr, 220.0, 0.707)
        reverbBand2.lowPass(sr, 6_500.0, 0.707)
        tunedFor.fill(-1f)
        flush()
    }

    fun flush() {
        listOf(
            lowShelf, highShelf, presence, sideBassCut, dcBlock, crackleTone, popTone, hissTone, rumbleTone,
            muffleLow1, muffleLow2, muffleHigh, reverbBand1, reverbBand2,
        ).forEach { it.clear() }
        held.fill(0f)
        wobbleBuf.fill(0f)
        combs.forEach { ch -> ch.forEach { it.fill(0f) } }
        combIndex.forEach { it.fill(0) }
        combFilter.forEach { it.fill(0f) }
        allpasses.forEach { ch -> ch.forEach { it.fill(0f) } }
        allpassIndex.forEach { it.fill(0) }
        preDelay.forEach { it.fill(0f) }
        wobbleWrite = 0; preIndex = 0; holdCounter = 0
        compEnv = 0f; drift = 0f; driftTarget = 0f
    }

    fun reset() = flush()

    /** Whether the last block went through the effect; see [process]. */
    private var wasRunning = false

    /** Works out the filters whose shape follows an amount, when one has moved. */
    private fun updateFilters(warmth: Float, muffle: Float) {
        if (tunedFor[0] == warmth && tunedFor[1] == muffle) return
        tunedFor[0] = warmth; tunedFor[1] = muffle
        val sr = sampleRate.toDouble()
        lowShelf.lowShelf(sr, 110.0, 3.5 * warmth)
        highShelf.highShelf(sr, 8_500.0, -6.5 * warmth)
        presence.peaking(sr, 3_200.0, 0.8, -1.8 * warmth)
        // Muffle's low-pass falls fast at first and then slowly: 0.3 is about
        // 9 kHz, 0.6 about 6 kHz (a lo-fi top), 1 under 3 kHz.
        val cut = 16_000.0 * (1.0 - muffle).pow(1.6) + 2_800.0
        muffleLow1.lowPass(sr, cut, 0.6)
        muffleLow2.lowPass(sr, cut, 0.9)
        muffleHigh.highPass(sr, 20.0 + muffle * 130.0, 0.707)
    }

    fun process(block: AudioBlock) {
        if (!VinylSound.enabled) {
            wasRunning = false
            return
        }
        if (block.frameCount == 0) return
        if (block.channelCount != channels || wobbleBuf.isEmpty() || combs.isEmpty()) configure(sampleRate, block.channelCount)
        // Switched back on: start from silence, not from the echo and wobble
        // of whatever was playing the last time it ran.
        if (!wasRunning) {
            flush()
            wasRunning = true
        }

        val warmth = VinylSound.warmth
        val muffle = VinylSound.muffle
        val wobble = VinylSound.wobble
        val echo = VinylSound.echo
        val grit = VinylSound.grit
        val crackle = VinylSound.crackle
        updateFilters(warmth, muffle)

        val sr = sampleRate.toFloat()

        // Wobble: delay modulation in samples. A depth of A samples at f Hz
        // bends the pitch by 2πfA/sr, so these give at full amount about 0.6%
        // of wow (10 cents), 0.08% of flutter and a slow drift on top.
        val wowDepth = wobble * 0.006f * sr / (2f * PI.toFloat() * WOW_HZ)
        val flutterDepth = wobble * 0.0008f * sr / (2f * PI.toFloat() * FLUTTER_HZ)
        val wowStep = 2.0 * PI * WOW_HZ / sr
        val flutterStep = 2.0 * PI * FLUTTER_HZ / sr
        val driftEvery = (sr * 0.35f).toInt().coerceAtLeast(1)
        val driftGlide = 1f - exp(-1f / (sr * 0.4f))
        val centre = wowDepth * 1.6f + flutterDepth + 2f

        // Warmth: drive into the saturation, and how far the bass folds to mono.
        val drive = 1f + warmth * 1.6f
        val bend = warmth * 0.18f
        // Unity gain for quiet signals, so the saturation rounds the loud
        // parts off instead of making the whole song louder.
        val driveNorm = 1f / drive
        val width = 1f - warmth * 0.25f

        // Crackle: events per second, and their sizes. The fine crackle is the
        // record's surface; the pops are the dust on it.
        val fineRate = crackle * crackle * 650f + crackle * 60f
        val popRate = crackle * crackle * 2.5f
        val fineChance = fineRate / sr
        val popChance = popRate / sr
        val hissGain = crackle * 0.0038f
        val rumbleGain = crackle * 0.012f
        val rotationStep = 2.0 * PI / (sr * ROTATION_SECONDS)

        // Grit: a compressor that glues it together, then fewer bits and a
        // lower sample rate.
        val threshold = 0.22f
        val ratio = 1f + grit * 4f
        val attack = 1f - exp(-1f / (sr * 0.008f))
        val release = 1f - exp(-1f / (sr * 0.15f))
        val makeup = 1f + grit * 1.7f
        val holdEvery = 1 + (grit * 3.5f).toInt()
        val levels = 2f.pow(16f - grit * 8f)

        // Reverb: a bigger, longer, darker room as it goes up, the dry song
        // stepping back a little to make room.
        val roomFeedback = 0.80f + echo * 0.17f
        val damp = 0.22f + echo * 0.28f
        val wet = echo * 0.7f
        val dry = 1f - echo * 0.12f

        val s = block.samples
        val frames = block.frameCount
        val stereo = channels == 2

        for (f in 0 until frames) {
            val base = f * channels

            // ---- Wobble: where to read this frame ----
            var readOffset = 0f
            if (wobble > 0f) {
                wowPhase += wowStep; if (wowPhase > 2 * PI) wowPhase -= 2 * PI
                flutterPhase += flutterStep; if (flutterPhase > 2 * PI) flutterPhase -= 2 * PI
                if (++driftCounter >= driftEvery) {
                    driftCounter = 0
                    driftTarget = (nextFloat() * 2f - 1f) * wowDepth * 0.6f
                }
                drift += driftGlide * (driftTarget - drift)
                readOffset = centre + wowDepth * sin(wowPhase).toFloat() + drift +
                    flutterDepth * sin(flutterPhase).toFloat()
            }

            // ---- Crackle: this frame's surface noise, shared by both sides ----
            var crackleL = 0f
            var crackleR = 0f
            var mono = 0f
            if (crackle > 0f) {
                rotationPhase += rotationStep; if (rotationPhase > 2 * PI) rotationPhase -= 2 * PI
                // Busier on one part of the turn than another, as a real record is.
                val turn = 0.65f + 0.35f * sin(rotationPhase).toFloat()
                var fine = 0f
                if (nextFloat() < fineChance * turn) {
                    val r = nextFloat()
                    fine = (0.0075f + 0.06f * r * r * r) * crackle * (if (nextFloat() < 0.5f) -1f else 1f)
                }
                var pop = 0f
                if (nextFloat() < popChance) {
                    pop = (0.09f + nextFloat() * 0.23f) * crackle * (if (nextFloat() < 0.5f) -1f else 1f)
                }
                val hiss = (nextFloat() * 2f - 1f) * hissGain
                val rumble = (nextFloat() * 2f - 1f) * rumbleGain
                // A crackle sits a little to one side; a pop and the hum are central.
                val pan = nextFloat()
                val fineL = crackleTone.run(0, fine * (0.6f + 0.4f * pan))
                val fineR = if (stereo) crackleTone.run(1, fine * (1f - 0.4f * pan)) else fineL
                mono = popTone.run(0, pop * 6f) + hissTone.run(0, hiss) + rumbleTone.run(0, rumble)
                crackleL = fineL * 4f
                crackleR = fineR * 4f
            }

            // ---- Wobble, warmth and noise, per channel ----
            for (c in 0 until channels) {
                var x = s[base + c]
                if (wobble > 0f) {
                    wobbleBuf[wobbleWrite * channels + c] = x
                    var rp = wobbleWrite - readOffset
                    while (rp < 0f) rp += wobbleFrames
                    x = hermite(rp, c)
                }
                if (warmth > 0f) {
                    x = lowShelf.run(c, x)
                    x = highShelf.run(c, x)
                    x = presence.run(c, x)
                    // Asymmetric soft saturation: even harmonics, like a valve stage.
                    x = tanh((x + bend * x * x) * drive) * driveNorm
                    x = dcBlock.run(c, x)
                }
                if (crackle > 0f) x += mono + if (c == 1) crackleR else crackleL
                s[base + c] = x
            }

            // Bass to mono and a narrower stereo image, as a record is cut.
            if (stereo && warmth > 0f) {
                val l = s[base]; val r = s[base + 1]
                val mid = 0.5f * (l + r)
                val side = sideBassCut.run(0, 0.5f * (l - r)) * width
                s[base] = mid + side
                s[base + 1] = mid - side
            }

            // ---- Muffle, grit and reverb ----
            if (grit > 0f) {
                var peak = 0f
                for (c in 0 until channels) peak = maxOf(peak, abs(s[base + c]))
                compEnv += (if (peak > compEnv) attack else release) * (peak - compEnv)
            }
            holdCounter++
            val takeNew = holdCounter >= holdEvery
            if (takeNew) holdCounter = 0

            for (c in 0 until channels) {
                var x = s[base + c]
                if (muffle > 0f) {
                    x = muffleHigh.run(c, x)
                    x = muffleLow1.run(c, x)
                    x = muffleLow2.run(c, x)
                }
                if (grit > 0f) {
                    if (compEnv > threshold) {
                        val over = compEnv / threshold
                        x *= over.pow(1f / ratio - 1f)
                    }
                    x *= makeup
                    if (takeNew) held[c] = floor(x * levels + 0.5f) / levels
                    x = held[c]
                }
                if (echo > 0f) {
                    val pre = preDelay[c]
                    val input = reverbBand2.run(c, reverbBand1.run(c, pre[preIndex])) * REVERB_INPUT_GAIN
                    pre[preIndex] = x
                    var out = 0f
                    val chCombs = combs[c]
                    val chIdx = combIndex[c]
                    val chFilt = combFilter[c]
                    for (i in chCombs.indices) {
                        val buf = chCombs[i]
                        val y = buf[chIdx[i]]
                        chFilt[i] = y * (1f - damp) + chFilt[i] * damp
                        buf[chIdx[i]] = input + chFilt[i] * roomFeedback
                        chIdx[i] = (chIdx[i] + 1) % buf.size
                        out += y
                    }
                    val chAp = allpasses[c]
                    val apIdx = allpassIndex[c]
                    for (i in chAp.indices) {
                        val buf = chAp[i]
                        val b = buf[apIdx[i]]
                        val o = -out + b
                        buf[apIdx[i]] = out + b * 0.5f
                        apIdx[i] = (apIdx[i] + 1) % buf.size
                        out = o
                    }
                    x = x * dry + out * wet
                }
                // A soft ceiling, so nothing this adds can clip on its own.
                if (abs(x) > 0.9f) x = 0.9f * tanh(x / 0.9f)
                s[base + c] = x
            }
            if (wobble > 0f) wobbleWrite = (wobbleWrite + 1) % wobbleFrames
            if (echo > 0f) preIndex = (preIndex + 1) % preDelay[0].size
        }
    }

    /** The wobble line read at a fractional position, by four-point Hermite. */
    private fun hermite(pos: Float, c: Int): Float {
        val i = floor(pos).toInt()
        val t = pos - i
        fun at(k: Int): Float = wobbleBuf[(((i + k) % wobbleFrames + wobbleFrames) % wobbleFrames) * channels + c]
        val xm1 = at(-1); val x0 = at(0); val x1 = at(1); val x2 = at(2)
        val c1 = 0.5f * (x1 - xm1)
        val c2 = xm1 - 2.5f * x0 + 2f * x1 - 0.5f * x2
        val c3 = 0.5f * (x2 - xm1) + 1.5f * (x0 - x1)
        return ((c3 * t + c2) * t + c1) * t + x0
    }

    private companion object {
        /** A 33⅓ rpm platter goes round once every 1.8 seconds. */
        const val ROTATION_SECONDS = 1.8f
        const val WOW_HZ = 1f / ROTATION_SECONDS
        const val FLUTTER_HZ = 7f
        // Freeverb's comb and all-pass lengths at 44.1 kHz, and its stereo spread.
        val COMB_TUNING = intArrayOf(1116, 1188, 1277, 1356, 1422, 1491, 1557, 1617)
        val ALLPASS_TUNING = intArrayOf(556, 441, 341, 225)
        const val STEREO_SPREAD = 23
        // Eight combs summed: scaled in so the room sits level with the song.
        const val REVERB_INPUT_GAIN = 0.03f
    }

    /** A fast pseudo-random number in [0, 1). */
    private fun nextFloat(): Float {
        var x = rng
        x = x xor (x shl 13); x = x xor (x ushr 17); x = x xor (x shl 5)
        rng = x
        return (x ushr 8) * (1f / (1 shl 24))
    }
}

/**
 * One second-order filter section (the RBJ cookbook's), run per channel in
 * transposed direct form II. Its coefficients are shared by every channel;
 * each channel keeps its own two state values.
 */
internal class Biquad {
    private var b0 = 1f; private var b1 = 0f; private var b2 = 0f
    private var a1 = 0f; private var a2 = 0f
    private var z1 = FloatArray(2)
    private var z2 = FloatArray(2)

    fun resize(channels: Int) {
        z1 = FloatArray(channels); z2 = FloatArray(channels)
    }

    fun clear() {
        z1.fill(0f); z2.fill(0f)
    }

    fun run(c: Int, x: Float): Float {
        val y = b0 * x + z1[c]
        z1[c] = b1 * x - a1 * y + z2[c]
        z2[c] = b2 * x - a2 * y
        return y
    }

    private fun set(nb0: Double, nb1: Double, nb2: Double, na0: Double, na1: Double, na2: Double) {
        b0 = (nb0 / na0).toFloat(); b1 = (nb1 / na0).toFloat(); b2 = (nb2 / na0).toFloat()
        a1 = (na1 / na0).toFloat(); a2 = (na2 / na0).toFloat()
    }

    fun lowPass(sr: Double, f: Double, q: Double) {
        val w = 2 * PI * f.coerceIn(10.0, sr * 0.45) / sr; val cs = cos(w); val al = sin(w) / (2 * q)
        set((1 - cs) / 2, 1 - cs, (1 - cs) / 2, 1 + al, -2 * cs, 1 - al)
    }

    fun highPass(sr: Double, f: Double, q: Double) {
        val w = 2 * PI * f.coerceIn(10.0, sr * 0.45) / sr; val cs = cos(w); val al = sin(w) / (2 * q)
        set((1 + cs) / 2, -(1 + cs), (1 + cs) / 2, 1 + al, -2 * cs, 1 - al)
    }

    fun bandPass(sr: Double, f: Double, q: Double) {
        val w = 2 * PI * f.coerceIn(10.0, sr * 0.45) / sr; val cs = cos(w); val al = sin(w) / (2 * q)
        set(al, 0.0, -al, 1 + al, -2 * cs, 1 - al)
    }

    fun peaking(sr: Double, f: Double, q: Double, db: Double) {
        val a = 10.0.pow(db / 40); val w = 2 * PI * f / sr; val cs = cos(w); val al = sin(w) / (2 * q)
        set(1 + al * a, -2 * cs, 1 - al * a, 1 + al / a, -2 * cs, 1 - al / a)
    }

    fun lowShelf(sr: Double, f: Double, db: Double) {
        val a = 10.0.pow(db / 40); val w = 2 * PI * f / sr; val cs = cos(w); val sn = sin(w)
        val al = sn / 2 * sqrt(2.0); val k = 2 * sqrt(a) * al
        set(
            a * ((a + 1) - (a - 1) * cs + k), 2 * a * ((a - 1) - (a + 1) * cs), a * ((a + 1) - (a - 1) * cs - k),
            (a + 1) + (a - 1) * cs + k, -2 * ((a - 1) + (a + 1) * cs), (a + 1) + (a - 1) * cs - k,
        )
    }

    fun highShelf(sr: Double, f: Double, db: Double) {
        val a = 10.0.pow(db / 40); val w = 2 * PI * f.coerceAtMost(sr * 0.45) / sr; val cs = cos(w); val sn = sin(w)
        val al = sn / 2 * sqrt(2.0); val k = 2 * sqrt(a) * al
        set(
            a * ((a + 1) + (a - 1) * cs + k), -2 * a * ((a - 1) + (a + 1) * cs), a * ((a + 1) + (a - 1) * cs - k),
            (a + 1) - (a - 1) * cs + k, 2 * ((a - 1) - (a + 1) * cs), (a + 1) - (a - 1) * cs - k,
        )
    }
}

/**
 * What [VinylProcessor] plays with, written by the settings and read on the
 * audio thread. Amounts are 0 to 1.
 */
object VinylSound {
    @Volatile var enabled = false
    @Volatile var crackle = 0f
    @Volatile var warmth = 0f
    @Volatile var wobble = 0f
    @Volatile var muffle = 0f
    @Volatile var echo = 0f
    @Volatile var grit = 0f
}
