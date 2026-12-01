package com.darkvoidz.tunetable.ui.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.core.graphics.ColorUtils
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.ui.replay.Fonts
import com.darkvoidz.tunetable.ui.replay.drawArtwork
import com.darkvoidz.tunetable.ui.replay.drawLogo
import com.darkvoidz.tunetable.ui.replay.ellipsised
import com.darkvoidz.tunetable.ui.replay.loadBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the "Now spinning" card shows: the song, and the accent to set it in. */
data class NowSpinningRequest(
    val title: String,
    val artist: String,
    val artworkUrl: String?,
    /** The accent's two ends, as ARGB: the backdrop runs from one into the other. */
    val accentStart: Int,
    val accentEnd: Int,
    /** Whether the song has a link to go with the picture: then the card says where to listen. */
    val listenable: Boolean = false,
)

/**
 * "Now spinning": what's playing, as one picture for a story.
 *
 * The sleeve stands on the left with the record half slid out of it to the
 * right, its label the cover itself, on a wash of the listener's accent; the
 * song and artist sit underneath. 1080×1920, the shape a story expects.
 *
 * Drawn on a software canvas, like the Replay and lyrics cards and for the
 * same reasons (see [com.darkvoidz.tunetable.ui.replay.ReplayPoster]), and
 * built from their pieces — the type, the mark, the cover — so the three cards
 * look like they come from the same app.
 */
internal suspend fun renderNowSpinningCard(context: Context, card: NowSpinningRequest): Bitmap {
    val art = card.artworkUrl?.takeIf { it.isNotBlank() }?.let { loadBitmap(context, it) }
    return withContext(Dispatchers.Default) {
        val bitmap = Bitmap.createBitmap(CARD_W, CARD_H, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val type = Fonts(context)

        drawBackdrop(canvas, card)

        // The mark, top right, as the other cards carry it.
        val brand = type.heading(46f, 0xE6FFFFFF.toInt()).apply { textAlign = Paint.Align.RIGHT }
        canvas.drawText("TuneTable", CARD_W - MARGIN, 150f, brand)
        drawLogo(canvas, context, CARD_W - MARGIN - brand.measureText("TuneTable") - 20f, 150f)

        // The record first, so the sleeve covers the part still inside it.
        val coverX = MARGIN
        val coverY = COVER_TOP
        val recordCx = coverX + COVER / 2f + RECORD_SLIDE
        val recordCy = coverY + COVER / 2f
        drawRecord(canvas, art, card.title, recordCx, recordCy, RECORD / 2f)
        drawSleeve(canvas, art, card.title, coverX, coverY)

        // The words, under the pair.
        var y = coverY + COVER + 210f
        canvas.drawText(
            context.getString(R.string.now_spinning),
            MARGIN,
            y,
            type.body(44f, 0xCCFFFFFF.toInt(), bold = true),
        )
        val titlePaint = type.heading(TITLE_SIZE, Color.WHITE)
        val lines = wrap(card.title, titlePaint, CONTENT_W, maxLines = 2)
        lines.forEach { line ->
            y += TITLE_LEADING
            canvas.drawText(line, MARGIN, y, titlePaint)
        }
        if (card.artist.isNotBlank()) {
            val artistPaint = type.body(58f, 0xD9FFFFFF.toInt())
            y += 84f
            canvas.drawText(ellipsised(card.artist, artistPaint, CONTENT_W), MARGIN, y, artistPaint)
        }
        // Where to hear it: the link goes with the picture as text, and this
        // says what it opens.
        if (card.listenable) drawListenPill(canvas, type, context.getString(R.string.share_listen_on))
        bitmap
    }
}

/** The accent, top left into its deeper end, and darker still at the foot where the words are. */
private fun drawBackdrop(canvas: Canvas, card: NowSpinningRequest) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val deep = ColorUtils.blendARGB(card.accentEnd, Color.BLACK, 0.55f)
    paint.shader = LinearGradient(
        0f, 0f, CARD_W * 0.45f, CARD_H.toFloat(),
        intArrayOf(card.accentStart, ColorUtils.blendARGB(card.accentStart, card.accentEnd, 0.6f), deep),
        floatArrayOf(0f, 0.5f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), paint)
    // A soft pool of light behind the record, so it lifts off the colour.
    paint.shader = RadialGradient(
        CARD_W * 0.62f, COVER_TOP + COVER / 2f, CARD_W * 0.7f,
        intArrayOf(0x30FFFFFF, 0x00FFFFFF),
        null,
        Shader.TileMode.CLAMP,
    )
    canvas.drawRect(0f, 0f, CARD_W.toFloat(), CARD_H.toFloat(), paint)
}

/** A black record with its grooves, a sheen, and the cover as its label. */
private fun drawRecord(canvas: Canvas, art: Bitmap?, fallback: String, cx: Float, cy: Float, r: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    // Its shadow on the backdrop.
    paint.color = 0x66000000
    paint.maskFilter = BlurMaskFilter(40f, BlurMaskFilter.Blur.NORMAL)
    canvas.drawCircle(cx + 10f, cy + 26f, r, paint)
    paint.maskFilter = null

    paint.shader = RadialGradient(
        cx, cy, r,
        intArrayOf(0xFF2A2A2A.toInt(), 0xFF111111.toInt(), 0xFF0A0A0A.toInt()),
        floatArrayOf(0f, 0.7f, 1f),
        Shader.TileMode.CLAMP,
    )
    canvas.drawCircle(cx, cy, r, paint)
    paint.shader = null

    // Grooves: fine rings, every third a touch brighter, between the lead-in and the label.
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 1.6f
    var ring = r * 0.40f
    var i = 0
    while (ring < r * 0.96f) {
        paint.color = if (i % 3 == 0) 0x1FFFFFFF else 0x0DFFFFFF
        canvas.drawCircle(cx, cy, ring, paint)
        ring += r * 0.018f
        i++
    }
    paint.style = Paint.Style.FILL

    // The light catching it: two opposite wedges, as on a real record.
    val sheen = RectF(cx - r, cy - r, cx + r, cy + r)
    paint.color = 0x14FFFFFF
    canvas.drawArc(sheen, -60f, 26f, true, paint)
    canvas.drawArc(sheen, 120f, 26f, true, paint)

    // The label: the cover, cut round.
    val label = r * 0.36f
    drawArtwork(canvas, art, fallback, cx - label, cy - label, label * 2f, circular = true)
    paint.style = Paint.Style.STROKE
    paint.strokeWidth = 5f
    paint.color = 0x55000000
    canvas.drawCircle(cx, cy, label, paint)
    paint.style = Paint.Style.FILL
    paint.color = 0xFFE6E2DC.toInt()
    canvas.drawCircle(cx, cy, r * 0.028f, paint)
}

/** The cover as a sleeve: a square with a drop shadow and a faint worn edge. */
private fun drawSleeve(canvas: Canvas, art: Bitmap?, fallback: String, x: Float, y: Float) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    paint.color = 0x80000000.toInt()
    paint.maskFilter = BlurMaskFilter(48f, BlurMaskFilter.Blur.NORMAL)
    val radius = COVER * 0.02f
    canvas.drawRoundRect(RectF(x + 6f, y + 30f, x + COVER + 6f, y + COVER + 30f), radius, radius, paint)
    paint.maskFilter = null

    val bounds = RectF(x, y, x + COVER, y + COVER)
    if (art != null) {
        // drawArtwork rounds its corners as a list's tile; a sleeve is nearly square.
        val scale = COVER / minOf(art.width, art.height).toFloat()
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(x - (art.width * scale - COVER) / 2f, y - (art.height * scale - COVER) / 2f)
        }
        // Solid: the shadow above left the paint at half alpha, which drew
        // the cover see-through, the record showing behind it.
        paint.color = Color.BLACK
        paint.shader = BitmapShader(art, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply { setLocalMatrix(matrix) }
        canvas.drawRoundRect(bounds, radius, radius, paint)
        paint.shader = null
    } else {
        drawArtwork(canvas, null, fallback, x, y, COVER, circular = false)
    }
    // The open edge, where the record comes out: a thin shadow line.
    paint.shader = LinearGradient(
        x + COVER - 18f, 0f, x + COVER, 0f,
        0x00000000, 0x40000000, Shader.TileMode.CLAMP,
    )
    canvas.drawRect(x + COVER - 18f, y, x + COVER, y + COVER, paint)
    paint.shader = null
}

/** A soft pill along the foot of the card: ▶ and [label]. */
private fun drawListenPill(canvas: Canvas, type: Fonts, label: String) {
    val text = type.body(40f, 0xF2FFFFFF.toInt(), bold = true)
    val shown = ellipsised(label, text, CONTENT_W - PILL_PAD * 2 - 60f)
    val height = 104f
    val top = CARD_H - 150f - height
    val width = PILL_PAD * 2 + 60f + text.measureText(shown)
    val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x2EFFFFFF }
    canvas.drawRoundRect(RectF(MARGIN, top, MARGIN + width, top + height), height / 2f, height / 2f, fill)
    // The play triangle.
    val cy = top + height / 2f
    val x = MARGIN + PILL_PAD
    val path = android.graphics.Path().apply {
        moveTo(x, cy - 18f)
        lineTo(x + 30f, cy)
        lineTo(x, cy + 18f)
        close()
    }
    fill.color = 0xF2FFFFFF.toInt()
    canvas.drawPath(path, fill)
    canvas.drawText(shown, x + 60f, cy + text.textSize * 0.36f, text)
}

private const val PILL_PAD = 44f

/** [text] broken into at most [maxLines] lines of [width], the last one ellipsised if it runs over. */
internal fun wrap(text: String, paint: Paint, width: Float, maxLines: Int): List<String> {
    val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return emptyList()
    val lines = ArrayList<String>()
    var current = ""
    var index = 0
    while (index < words.size) {
        val word = words[index]
        val candidate = if (current.isEmpty()) word else "$current $word"
        if (paint.measureText(candidate) <= width || current.isEmpty()) {
            current = candidate
            index++
        } else {
            lines += current
            current = ""
            if (lines.size == maxLines - 1) break
        }
    }
    if (lines.size < maxLines) {
        // Whatever is left goes on the last line, cut to fit.
        val rest = (listOf(current) + words.drop(index)).filter { it.isNotEmpty() }.joinToString(" ")
        if (rest.isNotEmpty()) lines += ellipsised(rest, paint, width)
    }
    return lines.map { ellipsised(it, paint, width) }
}

private const val CARD_W = 1080
private const val CARD_H = 1920
private const val MARGIN = 96f
private const val CONTENT_W = CARD_W - MARGIN * 2

/** The sleeve's side, and where it stands. */
private const val COVER = 660f
private const val COVER_TOP = 420f

/** The record, a little smaller than its sleeve, and how far it has slid out. */
private const val RECORD = 620f
private const val RECORD_SLIDE = 300f

private const val TITLE_SIZE = 104f
private const val TITLE_LEADING = 118f
