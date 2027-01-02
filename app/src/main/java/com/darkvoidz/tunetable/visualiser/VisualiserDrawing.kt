package com.darkvoidz.tunetable.visualiser

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/** The visualisers, in the order they are listed and swiped through. */
enum class VisualiserStyle(val id: String) {
    NEON_FLOOR("neon_floor"),
    PIXEL_TUNNEL("pixel_tunnel"),
    ORBS("orbs"),
    COVER_MELT("cover_melt"),
    SPECTRUM("spectrum"),
    RING("ring"),
    STARFIELD("starfield"),
    KALEIDOSCOPE("kaleidoscope"),
    PARTICLES("particles"),
    OSCILLOSCOPE("oscilloscope"),
    COVER_SHATTER("cover_shatter"),
    LIQUID("liquid"),
    EQUALISER("equaliser"),
    STROBE_GRID("strobe_grid"),
    LYRIC_PULSE("lyric_pulse"),
    LYRIC_TYPE("lyric_type"),
    /** Not drawn: the cover over a blur of itself, with the song and its controls. */
    COVER_PLAYER("cover_player"),
    SHUFFLE("shuffle"),
    ;

    companion object {
        /** The ones that draw something; [SHUFFLE] only picks among these. */
        val drawn = entries.filter { it != SHUFFLE && it != COVER_PLAYER }
        fun of(id: String?): VisualiserStyle = entries.firstOrNull { it.id == id } ?: NEON_FLOOR
    }
}

/**
 * The music as the visualisers see it, smoothed frame to frame. One per
 * visualiser on screen; [step] is called once per drawn frame.
 *
 * When no audio arrives while something plays (bit-perfect output skips the
 * app's audio chain), a steady made-up pulse stands in so the picture still
 * moves with a beat rather than freezing.
 */
class VisualiserState {
    val bands = FloatArray(VisualiserFeed.BANDS)
    val peaks = FloatArray(VisualiserFeed.BANDS)
    val wave = FloatArray(VisualiserFeed.WAVE)
    var level = 0f
        private set
    var bass = 0f
        private set

    /** 1 on a beat, fading to 0 over about a fifth of a second. */
    var beat = 0f
        private set
    var beats = 0
        private set

    /** The music's tempo once the beats settle, else 0. */
    var bpm = 0f
        private set

    /** 0 on a beat, rising to 1 by the next one (needs [bpm]; else follows [beat]). */
    var beatPhase = 0f
        private set
    private var sinceBeat = 0f

    /** Seconds since the visualiser opened, sped up a little by loud music. */
    var time = 0f
        private set

    private val raw = VisualiserFeed.Frame()
    private var lastBeatCount = -1L
    private var lastNanos = 0L
    private var silentSince = 0L
    private var synthBeat = 0f

    fun step(nanos: Long, playing: Boolean) {
        val dt = if (lastNanos == 0L) 1f / 60f else ((nanos - lastNanos) / 1e9f).coerceIn(0f, 0.1f)
        lastNanos = nanos
        val age = VisualiserFeed.read(nanos, raw)
        val live = age in 0L..300_000_000L
        if (live) silentSince = 0L else if (silentSince == 0L) silentSince = nanos
        val synth = !live && playing && nanos - silentSince > 900_000_000L
        val fall = exp(-dt * 22f)
        when {
            live -> {
                for (i in bands.indices) {
                    val t = raw.bands[i]
                    bands[i] = if (t > bands[i]) t else bands[i] * fall + t * (1 - fall)
                }
                System.arraycopy(raw.wave, 0, wave, 0, wave.size)
                level = if (raw.level > level) raw.level else level * 0.6f + raw.level * 0.4f
                // Counted, not flagged: frames between two drawn ones still bring their beat.
                if (lastBeatCount >= 0 && raw.beatCount > lastBeatCount) {
                    beat = max(beat, raw.beatStrength.coerceAtLeast(0.5f))
                    beats++
                    sinceBeat = 0f
                }
                lastBeatCount = raw.beatCount
                bpm = raw.bpm
            }
            synth -> {
                // About 118 beats a minute, the bass leading.
                val phase = (time * 118f / 60f)
                val pulse = (1f - (phase - phase.toInt())).pow(3)
                if (phase.toInt() != synthBeat.toInt()) {
                    beat = 1f
                    beats++
                    sinceBeat = 0f
                }
                bpm = 118f
                synthBeat = phase
                for (i in bands.indices) {
                    val shape = 0.55f - i / (bands.size * 2.4f)
                    val wobble = 0.12f * sin(time * (1.3f + i * 0.21f) + i)
                    val t = (shape + wobble + pulse * (0.35f - i * 0.006f)).coerceIn(0f, 1f) * 0.8f
                    bands[i] = bands[i] + (t - bands[i]) * 0.3f
                }
                for (i in wave.indices) wave[i] = 0.35f * pulse * sin(i * 0.19f + time * 9f) * sin(i * 0.031f)
                level = 0.35f + pulse * 0.3f
            }
            else -> {
                for (i in bands.indices) bands[i] *= fall
                for (i in wave.indices) wave[i] *= fall
                level *= fall
            }
        }
        for (i in peaks.indices) peaks[i] = max(bands[i], peaks[i] - dt * 0.45f)
        var b = 0f
        for (i in 0 until 6) b += bands[i]
        bass = b / 6f
        beat *= exp(-dt * 10f)
        sinceBeat += dt
        beatPhase = if (bpm > 0f) (sinceBeat * bpm / 60f).coerceIn(0f, 1f) else 1f - beat
        time += dt * (0.7f + level * 0.9f)
    }

    /** The average of bands [from] until [to], 0..1. */
    fun range(from: Int, to: Int): Float {
        var s = 0f
        for (i in from until to) s += bands[i]
        return s / (to - from)
    }

    // Starfield's stars, made on first use.
    internal var stars: FloatArray? = null

    // Particles: x, y, dx, dy, life for each spark.
    internal val sparks = FloatArray(SPARKS * 5)
    internal var sparkNext = 0
    internal var sparkBeats = -1

    // Strobe grid: which pattern the last beat lit, and the kaleidoscope's turn.
    internal var pattern = 0
    internal var patternBeats = -1
    internal var turn = 0f
    internal var turnTarget = 0f
    internal var turnBeats = -1

    // Equaliser's falling caps, in its own coarser bars.
    internal val caps = FloatArray(16)

    companion object {
        const val SPARKS = 360
    }
}

/** Draws [style] for one frame. [a] and [b] are the two colours it is lit with. */
fun DrawScope.drawVisualiser(
    style: VisualiserStyle,
    s: VisualiserState,
    a: Color,
    b: Color,
    cover: ImageBitmap?,
) {
    when (style) {
        VisualiserStyle.NEON_FLOOR -> drawNeonFloor(s, a, b)
        VisualiserStyle.PIXEL_TUNNEL -> drawPixelTunnel(s, a, b)
        VisualiserStyle.ORBS -> drawOrbs(s, a, b)
        VisualiserStyle.COVER_MELT -> if (cover != null) drawCoverMelt(s, cover, a) else drawSpectrum(s, a, b)
        VisualiserStyle.SPECTRUM, VisualiserStyle.SHUFFLE, VisualiserStyle.COVER_PLAYER -> drawSpectrum(s, a, b)
        VisualiserStyle.RING -> drawRing(s, a, b)
        VisualiserStyle.STARFIELD -> drawStarfield(s, a, b)
        VisualiserStyle.KALEIDOSCOPE -> drawKaleidoscope(s, a, b)
        VisualiserStyle.PARTICLES -> drawParticles(s, a, b)
        VisualiserStyle.OSCILLOSCOPE -> drawOscilloscope(s, a, b)
        VisualiserStyle.COVER_SHATTER -> if (cover != null) drawCoverShatter(s, cover, a) else drawKaleidoscope(s, a, b)
        VisualiserStyle.LIQUID -> drawLiquid(s, a, b)
        VisualiserStyle.EQUALISER -> drawEqualiser(s, a, b)
        VisualiserStyle.STROBE_GRID -> drawStrobeGrid(s, a, b)
        // Its words are drawn by the canvas, which can measure text; this is the glow behind.
        VisualiserStyle.LYRIC_PULSE -> drawLyricGlow(s, a, b)
        VisualiserStyle.LYRIC_TYPE -> drawLyricBars(s, a)
    }
}

/** A second colour to light a visualiser with: [base] turned round the colour wheel. */
fun companionColour(base: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.argb(255, (base.red * 255).roundToInt(), (base.green * 255).roundToInt(), (base.blue * 255).roundToInt()),
        hsv,
    )
    hsv[0] = (hsv[0] + 150f) % 360f
    hsv[1] = max(0.55f, hsv[1])
    hsv[2] = max(0.85f, hsv[2])
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Brightens [c] enough to glow on black. */
fun glowing(c: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.argb(255, (c.red * 255).roundToInt(), (c.green * 255).roundToInt(), (c.blue * 255).roundToInt()),
        hsv,
    )
    hsv[1] = max(0.5f, hsv[1])
    hsv[2] = max(0.9f, hsv[2])
    return Color(android.graphics.Color.HSVToColor(hsv))
}

// ---- neon floor -------------------------------------------------------------

private fun DrawScope.drawNeonFloor(s: VisualiserState, a: Color, b: Color) {
    val w = size.width
    val h = size.height
    val horizon = h * 0.46f
    drawRect(Brush.verticalGradient(0f to Color.Black, 0.46f to lerp(Color.Black, b, 0.28f + s.bass * 0.2f), 1f to Color.Black))
    // The sun, striped, swelling with the level.
    val sunR = min(w, h) * (0.2f + s.level * 0.06f + s.beat * 0.025f)
    val sunC = Offset(w / 2f, horizon - sunR * 0.35f)
    drawCircle(Brush.verticalGradient(listOf(a, b), sunC.y - sunR, sunC.y + sunR), sunR, sunC)
    var stripe = 0
    var y = sunC.y + sunR * 0.05f
    while (y < sunC.y + sunR) {
        val t = 2f + stripe * 1.6f
        drawRect(lerp(Color.Black, b, 0.28f), Offset(sunC.x - sunR, y), Size(sunR * 2, t))
        y += 10f + stripe * 2f
        stripe++
    }
    // Hills from the spectrum, mirrored about the middle.
    val hills = Path()
    hills.moveTo(0f, horizon)
    val n = VisualiserFeed.BANDS
    for (i in 0..n * 2) {
        val band = if (i < n) n - 1 - i else (i - n).coerceAtMost(n - 1)
        val x = w * i / (n * 2f)
        hills.lineTo(x, horizon - (8f + s.bands[band] * h * 0.16f) * (0.6f + 0.4f * abs(i - n) / n.toFloat()))
    }
    hills.lineTo(w, horizon)
    hills.close()
    drawPath(hills, Color.Black)
    drawPath(hills, a.copy(alpha = 0.85f), style = Stroke(3f))
    // The floor: lines that roll toward you, faster with the bass.
    drawRect(Color.Black, Offset(0f, horizon), Size(w, h - horizon))
    val lineColour = lerp(b, a, s.beat).copy(alpha = 0.55f + s.bass * 0.45f)
    val roll = (s.time * 1.4f) % 1f
    for (k in 0 until 14) {
        val z = k + 1f - roll
        val py = horizon + (h - horizon) * (1.2f / z).coerceAtMost(1.2f) - (h - horizon) * 0.08f
        if (py in horizon..h) drawLine(lineColour, Offset(0f, py), Offset(w, py), 2f + 2f / z)
    }
    for (k in -12..12) {
        val bottomX = w / 2f + k * w * 0.16f
        drawLine(lineColour, Offset(w / 2f + k * w * 0.012f, horizon), Offset(bottomX, h), 2f)
    }
    drawLine(a, Offset(0f, horizon), Offset(w, horizon), 3f)
}

// ---- pixel tunnel -----------------------------------------------------------

private fun DrawScope.drawPixelTunnel(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val c = center
    val block = (min(size.width, size.height) / 40f).coerceAtLeast(6f)
    val rings = 22
    val phase = (s.time * 1.6f) % 1f
    for (r in rings downTo 0) {
        val depth = r + phase
        val scale = 1.18f.pow(depth)
        val half = (block * 1.5f * scale)
        if (half > size.maxDimension) continue
        val band = s.bands[(r * 2).coerceAtMost(VisualiserFeed.BANDS - 1)]
        val colour = lerp(a, b, (r % 6) / 5f).copy(alpha = (0.15f + band * 0.85f).coerceAtMost(1f))
        val q = (half / block).roundToInt() * block
        val stroke = block * (0.6f + band * 1.4f + if (r < 3) s.beat else 0f)
        drawRect(
            colour,
            Offset(c.x - q, c.y - q),
            Size(q * 2, q * 2),
            style = Stroke(stroke.coerceAtLeast(2f)),
        )
    }
    // A bright core that kicks on the beat.
    val core = block * (1f + s.beat * 2f + s.bass * 2f)
    drawRect(a, Offset(c.x - core, c.y - core), Size(core * 2, core * 2))
}

// ---- bouncing orbs ----------------------------------------------------------

private fun DrawScope.drawOrbs(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val w = size.width
    val h = size.height
    val count = 7
    for (i in 0 until count) {
        val band = s.range(i * 6, min(VisualiserFeed.BANDS, i * 6 + 8))
        val t = s.time * (0.25f + i * 0.04f) + i * 1.7f
        val x = w * (0.5f + 0.38f * sin(t * 1.3f + i))
        val bounce = abs(sin(t * 2.1f + i * 0.9f)) * (0.5f + band) + s.beat * 0.18f
        val y = h * (0.86f - 0.55f * bounce.coerceAtMost(1.3f))
        val r = min(w, h) * (0.05f + band * 0.11f)
        val colour = lerp(a, b, i / (count - 1f))
        drawCircle(
            Brush.radialGradient(listOf(colour.copy(alpha = 0.9f), colour.copy(alpha = 0.25f), Color.Transparent), Offset(x, y), r * 2.4f),
            r * 2.4f,
            Offset(x, y),
            blendMode = BlendMode.Plus,
        )
        drawCircle(Color.White.copy(alpha = 0.7f), r * 0.32f, Offset(x - r * 0.25f, y - r * 0.25f), blendMode = BlendMode.Plus)
    }
    // The floor they land on.
    drawLine(lerp(a, b, 0.5f).copy(alpha = 0.4f + s.beat * 0.5f), Offset(0f, h * 0.9f), Offset(w, h * 0.9f), 3f)
}

// ---- cover melt -------------------------------------------------------------

private fun DrawScope.drawCoverMelt(s: VisualiserState, cover: ImageBitmap, a: Color) {
    drawRect(Color.Black)
    val side = min(size.width, size.height) * (0.92f + s.beat * 0.04f)
    val left = (size.width - side) / 2f
    val top = (size.height - side) / 2f
    val strips = 64
    val stripH = side / strips
    val srcH = cover.height.toFloat() / strips
    for (i in 0 until strips) {
        val band = s.bands[(i * VisualiserFeed.BANDS / strips).coerceAtMost(VisualiserFeed.BANDS - 1)]
        val shift = sin(i * 0.33f + s.time * 3.2f) * side * (0.012f + s.bass * 0.06f) + (band - 0.4f) * side * 0.03f
        drawImage(
            cover,
            srcOffset = IntOffset(0, (i * srcH).toInt()),
            srcSize = IntSize(cover.width, max(1, srcH.toInt())),
            dstOffset = IntOffset((left + shift).roundToInt(), (top + i * stripH).roundToInt()),
            dstSize = IntSize(side.roundToInt(), stripH.roundToInt() + 1),
        )
    }
    // A wash of the colour on every beat.
    drawRect(a.copy(alpha = s.beat * 0.22f), blendMode = BlendMode.Plus)
}

// ---- spectrum ---------------------------------------------------------------

private fun DrawScope.drawSpectrum(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val n = VisualiserFeed.BANDS
    val w = size.width
    val floor = size.height * 0.68f
    val gap = w / n * 0.22f
    val bw = w / n - gap
    for (i in 0 until n) {
        val v = s.bands[i]
        val bh = (6f + v * size.height * 0.5f)
        val x = i * (bw + gap) + gap / 2f
        val colour = lerp(a, b, i / (n - 1f))
        drawRect(Brush.verticalGradient(listOf(colour, colour.copy(alpha = 0.55f)), floor - bh, floor), Offset(x, floor - bh), Size(bw, bh))
        // The reflection under the floor.
        drawRect(
            Brush.verticalGradient(listOf(colour.copy(alpha = 0.3f), Color.Transparent), floor + 4f, floor + 4f + bh * 0.5f),
            Offset(x, floor + 4f),
            Size(bw, bh * 0.5f),
        )
        val py = floor - 6f - s.peaks[i] * size.height * 0.5f - 8f
        drawRect(Color.White.copy(alpha = 0.85f), Offset(x, py), Size(bw, 4f))
    }
}

// ---- ring -------------------------------------------------------------------

private fun DrawScope.drawRing(s: VisualiserState, a: Color, b: Color) {
    drawRect(Brush.radialGradient(listOf(lerp(Color.Black, a, 0.12f + s.beat * 0.1f), Color.Black), center, size.maxDimension * 0.7f))
    val c = center
    val base = min(size.width, size.height) * (0.26f + s.beat * 0.02f)
    val n = VisualiserFeed.BANDS
    val spokes = n * 2
    for (i in 0 until spokes) {
        val band = if (i < n) i else spokes - 1 - i
        val v = s.bands[band]
        val ang = (i / spokes.toFloat()) * 2f * PI.toFloat() - PI.toFloat() / 2f + s.time * 0.15f
        val inner = base * 1.08f
        val outer = inner + 6f + v * base * 0.9f
        val colour = lerp(a, b, band / (n - 1f))
        drawLine(colour, Offset(c.x + cos(ang) * inner, c.y + sin(ang) * inner), Offset(c.x + cos(ang) * outer, c.y + sin(ang) * outer), 6f, cap = StrokeCap.Round)
    }
    // The waveform, bent into the circle.
    val wave = Path()
    val m = VisualiserFeed.WAVE
    for (i in 0..m) {
        val ang = (i / m.toFloat()) * 2f * PI.toFloat() - PI.toFloat() / 2f
        val r = base * (0.92f + s.wave[i % m] * 0.35f)
        val p = Offset(c.x + cos(ang) * r, c.y + sin(ang) * r)
        if (i == 0) wave.moveTo(p.x, p.y) else wave.lineTo(p.x, p.y)
    }
    drawPath(wave, Color.White.copy(alpha = 0.9f), style = Stroke(3f))
}

// ---- starfield --------------------------------------------------------------

private fun DrawScope.drawStarfield(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val count = 260
    val stars = s.stars ?: FloatArray(count * 3).also { arr ->
        val rnd = Random(7)
        for (i in 0 until count) {
            arr[i * 3] = rnd.nextFloat() * 2f - 1f
            arr[i * 3 + 1] = rnd.nextFloat() * 2f - 1f
            arr[i * 3 + 2] = rnd.nextFloat()
        }
        s.stars = arr
    }
    val speed = 0.004f + s.level * 0.03f + s.beat * 0.02f
    val c = center
    val reach = size.maxDimension * 0.6f
    for (i in 0 until count) {
        val x = stars[i * 3]
        val y = stars[i * 3 + 1]
        var z = stars[i * 3 + 2]
        val prevZ = z
        z -= speed
        if (z <= 0.02f) {
            z = 1f
            stars[i * 3] = (Random.nextFloat() * 2f - 1f)
            stars[i * 3 + 1] = (Random.nextFloat() * 2f - 1f)
            stars[i * 3 + 2] = z
            continue
        }
        stars[i * 3 + 2] = z
        val p = Offset(c.x + x / z * reach * 0.25f, c.y + y / z * reach * 0.25f)
        val q = Offset(c.x + x / prevZ * reach * 0.25f, c.y + y / prevZ * reach * 0.25f)
        val near = 1f - z
        val colour = lerp(Color.White, if (i % 2 == 0) a else b, 0.35f + s.beat * 0.5f).copy(alpha = near.coerceIn(0.15f, 1f))
        drawLine(colour, q, p, 1.5f + near * 4f, cap = StrokeCap.Round)
    }
}


// ---- kaleidoscope -----------------------------------------------------------

private fun DrawScope.drawKaleidoscope(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    // A sixth of a turn on every beat, eased in.
    if (s.turnBeats != s.beats) {
        if (s.turnBeats >= 0) s.turnTarget += (PI / 6.0).toFloat()
        s.turnBeats = s.beats
    }
    s.turn += (s.turnTarget - s.turn) * 0.18f
    val c = center
    val reach = min(size.width, size.height) * 0.5f
    val slices = 12
    val bars = 16
    for (k in 0 until slices) {
        val base = s.turn + k * (2f * PI.toFloat() / slices)
        val mirror = if (k % 2 == 0) 1f else -1f
        for (j in 0 until bars) {
            val v = s.bands[(j * 3).coerceAtMost(VisualiserFeed.BANDS - 1)]
            val r0 = reach * (0.12f + j * 0.05f)
            val len = reach * (0.02f + v * 0.16f) * (1f + s.beat * 0.4f)
            val ang = base + mirror * j * 0.035f
            val colour = (if (j % 3 == 0) b else a).copy(alpha = 0.45f + v * 0.5f)
            drawLine(
                colour,
                Offset(c.x + cos(ang) * r0, c.y + sin(ang) * r0),
                Offset(c.x + cos(ang) * (r0 + len), c.y + sin(ang) * (r0 + len)),
                reach * 0.03f,
                cap = StrokeCap.Round,
                blendMode = BlendMode.Plus,
            )
        }
    }
    drawCircle(Color.White.copy(alpha = 0.6f + s.beat * 0.4f), reach * (0.05f + s.bass * 0.05f), c)
}

// ---- particles --------------------------------------------------------------

private fun DrawScope.drawParticles(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val p = s.sparks
    val n = VisualiserState.SPARKS
    val c = center
    // A burst on every beat, bigger the harder it hit.
    if (s.sparkBeats != s.beats) {
        if (s.sparkBeats >= 0) {
            val count = (40 + s.beat * 60).toInt()
            repeat(count) {
                val i = s.sparkNext
                s.sparkNext = (s.sparkNext + 1) % n
                val ang = Random.nextFloat() * 2f * PI.toFloat()
                val speed = (0.004f + Random.nextFloat() * 0.018f) * (0.6f + s.beat)
                p[i * 5] = 0f; p[i * 5 + 1] = 0f
                p[i * 5 + 2] = cos(ang) * speed; p[i * 5 + 3] = sin(ang) * speed
                p[i * 5 + 4] = 1f
            }
        }
        s.sparkBeats = s.beats
    }
    val scale = size.maxDimension * 0.6f
    val drift = 0.96f + s.bass * 0.035f
    for (i in 0 until n) {
        val life = p[i * 5 + 4]
        if (life <= 0f) continue
        p[i * 5] += p[i * 5 + 2]
        p[i * 5 + 1] += p[i * 5 + 3]
        p[i * 5 + 2] *= drift
        p[i * 5 + 3] *= drift
        p[i * 5 + 4] = life - 0.012f
        val pos = Offset(c.x + p[i * 5] * scale, c.y + p[i * 5 + 1] * scale)
        drawCircle(
            (if (i % 2 == 0) a else b).copy(alpha = life.coerceIn(0f, 1f)),
            2f + life * 7f,
            pos,
            blendMode = BlendMode.Plus,
        )
    }
    drawCircle(lerp(a, Color.White, 0.5f).copy(alpha = 0.25f + s.beat * 0.5f), 10f + s.level * 30f, c, blendMode = BlendMode.Plus)
}

// ---- oscilloscope -----------------------------------------------------------

private fun DrawScope.drawOscilloscope(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val w = size.width
    val mid = size.height / 2f
    val amp = size.height * 0.28f
    val path = Path()
    val m = VisualiserFeed.WAVE
    for (i in 0 until m) {
        val x = i * w / (m - 1)
        val y = mid - s.wave[i] * amp
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    val thick = 3f + s.beat * 6f + s.level * 3f
    // A wide soft line under a thin bright one reads as glow.
    drawPath(path, a.copy(alpha = 0.18f), style = Stroke(thick * 6f, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
    drawPath(path, a.copy(alpha = 0.4f), style = Stroke(thick * 2.5f, cap = StrokeCap.Round), blendMode = BlendMode.Plus)
    drawPath(path, lerp(a, Color.White, 0.6f), style = Stroke(thick, cap = StrokeCap.Round))
    drawLine(b.copy(alpha = 0.15f), Offset(0f, mid), Offset(w, mid), 1.5f)
}

// ---- cover shatter ----------------------------------------------------------

private fun DrawScope.drawCoverShatter(s: VisualiserState, cover: ImageBitmap, a: Color) {
    drawRect(Color.Black)
    val side = min(size.width, size.height) * 0.86f
    val left = (size.width - side) / 2f
    val top = (size.height - side) / 2f
    val grid = 6
    val tile = side / grid
    val src = cover.width.toFloat() / grid
    val srcH = cover.height.toFloat() / grid
    // Apart on the beat, back together as it fades.
    val spread = s.beat * 0.9f + s.bass * 0.15f
    for (y in 0 until grid) for (x in 0 until grid) {
        val seed = (x * 7 + y * 13) * 0.61f
        val dx = (x - (grid - 1) / 2f) * tile * spread * 0.35f + sin(seed + s.time) * tile * spread * 0.2f
        val dy = (y - (grid - 1) / 2f) * tile * spread * 0.35f + cos(seed + s.time) * tile * spread * 0.2f
        val gap = tile * 0.04f
        drawImage(
            cover,
            srcOffset = IntOffset((x * src).toInt(), (y * srcH).toInt()),
            srcSize = IntSize(max(1, src.toInt()), max(1, srcH.toInt())),
            dstOffset = IntOffset((left + x * tile + dx + gap).roundToInt(), (top + y * tile + dy + gap).roundToInt()),
            dstSize = IntSize((tile - gap * 2).roundToInt(), (tile - gap * 2).roundToInt()),
        )
    }
    drawRect(a.copy(alpha = s.beat * 0.15f), blendMode = BlendMode.Plus)
}

// ---- liquid -----------------------------------------------------------------

private fun DrawScope.drawLiquid(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val w = size.width
    val h = size.height
    val r = min(w, h)
    val t = s.time
    val blobs = 5
    for (i in 0 until blobs) {
        val band = s.range(i * 4, i * 4 + 6)
        val x = w * (0.5f + 0.28f * sin(t * (0.31f + i * 0.07f) + i * 1.7f))
        val y = h * (0.5f + 0.22f * cos(t * (0.27f + i * 0.05f) + i * 2.3f))
        val radius = r * (0.16f + band * 0.18f + (if (i == 0) s.beat * 0.08f else 0f))
        val colour = if (i % 2 == 0) a else b
        drawCircle(
            Brush.radialGradient(listOf(colour.copy(alpha = 0.9f), colour.copy(alpha = 0.35f), Color.Transparent), Offset(x, y), radius),
            radius,
            Offset(x, y),
            blendMode = BlendMode.Plus,
        )
    }
}

// ---- equaliser --------------------------------------------------------------

private fun DrawScope.drawEqualiser(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    val bars = s.caps.size
    val blocks = 18
    val w = size.width * 0.9f
    val left = size.width * 0.05f
    val bottom = size.height * 0.85f
    val height = size.height * 0.62f
    val pitch = w / bars
    val bw = pitch * 0.78f
    val bh = height / blocks
    for (i in 0 until bars) {
        val v = s.range(i * 3, i * 3 + 3)
        val lit = (v * blocks).toInt().coerceIn(0, blocks)
        val x = left + i * pitch + (pitch - bw) / 2f
        for (k in 0 until blocks) {
            val on = k < lit
            val colour = if (k >= blocks * 2 / 3) b else a
            drawRect(colour.copy(alpha = if (on) 0.9f else 0.08f), Offset(x, bottom - (k + 1) * bh), Size(bw, bh * 0.72f))
        }
        s.caps[i] = max(lit.toFloat(), s.caps[i] - 0.18f)
        drawRect(Color.White.copy(alpha = 0.9f), Offset(x, bottom - (s.caps[i] + 1.4f) * bh), Size(bw, bh * 0.22f))
    }
}

// ---- strobe grid ------------------------------------------------------------

private fun DrawScope.drawStrobeGrid(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    if (s.patternBeats != s.beats) {
        s.pattern = (s.pattern + 1 + Random.nextInt(3)) % 6
        s.patternBeats = s.beats
    }
    val cols = 8
    val cell = size.width / cols
    val rows = (size.height / cell).toInt() + 1
    val gap = cell * 0.12f
    for (y in 0 until rows) for (x in 0 until cols) {
        val hit = when (s.pattern) {
            0 -> (x + y) % 3 == 0
            1 -> x % 2 == y % 2
            2 -> (abs(x - cols / 2) + abs(y - rows / 2)) % 5 < 2
            3 -> y % 4 == 0 || x % 4 == 0
            4 -> (x * 5 + y * 3) % 7 < 2
            else -> (x + y * 2) % 4 == 1
        }
        val band = s.bands[((y * cols + x) * 7 % VisualiserFeed.BANDS)]
        val glow = if (hit) 0.25f + s.beat * 0.75f else band * 0.18f
        val colour = if ((x + y) % 2 == 0) a else b
        drawRect(
            lerp(Color(0xFF121212), colour, glow.coerceIn(0f, 1f)),
            Offset(x * cell + gap / 2f, y * cell + gap / 2f),
            Size(cell - gap, cell - gap),
        )
    }
}

// ---- lyric pulse (the glow; the words are drawn by the canvas) ---------------

private fun DrawScope.drawLyricGlow(s: VisualiserState, a: Color, b: Color) {
    drawRect(Color.Black)
    // A glow that swells with the bass and flares on the kick.
    val r = size.maxDimension * (0.42f + s.bass * 0.2f + s.beat * 0.14f)
    drawCircle(
        Brush.radialGradient(listOf(lerp(Color.Black, lerp(b, a, s.beat), 0.4f + s.beat * 0.4f), Color.Transparent), center, r),
        r,
        center,
    )
    // On every kick a ring bursts out from behind the words and fades.
    if (s.beat > 0.02f) {
        val grow = 1f - s.beat
        drawCircle(
            a.copy(alpha = s.beat * 0.55f),
            radius = size.minDimension * (0.22f + grow * 0.6f),
            center = center,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f + s.beat * 10f),
        )
    }
}

/** Lyric type: black, with thin bars at the foot moving with the music. */
private fun DrawScope.drawLyricBars(s: VisualiserState, a: Color) {
    drawRect(Color.Black)
    val n = 12
    val gap = 6f
    val side = size.width * 0.05f
    val bw = (size.width - side * 2 - gap * (n - 1)) / n
    val floor = size.height * 0.93f
    val tall = size.height * 0.12f
    for (i in 0 until n) {
        val band = s.bands[(i * VisualiserFeed.BANDS / n).coerceAtMost(VisualiserFeed.BANDS - 1)]
        val h = 4f + band * tall
        drawRect(a.copy(alpha = 1f - i * 0.06f), Offset(side + i * (bw + gap), floor - h), Size(bw, h))
    }
}
