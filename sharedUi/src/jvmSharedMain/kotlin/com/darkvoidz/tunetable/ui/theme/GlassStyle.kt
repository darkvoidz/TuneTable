package com.darkvoidz.tunetable.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/*
 * The Glass layout's pieces: frosted surfaces tinted with the accent, covers in a
 * handful of soft shapes, and titles set heavy with their last word in the accent.
 */

/** A frosted surface: the accent faintly over a dark veil when [tinted], plain frost otherwise. */
@Composable
fun Modifier.glassFill(shape: Shape, tinted: Boolean): Modifier {
    val accent = androidx.compose.material3.MaterialTheme.colorScheme.primary
    val fill = if (tinted) accent.copy(alpha = 0.30f).compositeOver(Color.Black.copy(alpha = 0.22f)) else Color.White.copy(alpha = 0.10f)
    return this.clip(shape).background(fill).border(1.dp, Color.White.copy(alpha = if (tinted) 0.16f else 0.10f), shape)
}

/** [text] with its last word in [accent]; a single word has only its last letter in it. */
fun glassTitle(text: String, accent: Color): AnnotatedString = buildAnnotatedString {
    val word = text.trimEnd()
    val cut = word.lastIndexOf(' ')
    if (cut <= 0) {
        val last = if (word.isEmpty()) 0 else Character.offsetByCodePoints(word, word.length, -1)
        append(word.substring(0, last))
        withStyle(SpanStyle(color = accent)) { append(word.substring(last)) }
    } else {
        append(text.substring(0, cut + 1))
        withStyle(SpanStyle(color = accent)) { append(text.substring(cut + 1)) }
    }
}

/** A scalloped "cookie": a circle with [lobes] soft bumps round its edge. */
class CookieShape(private val lobes: Int = 9, private val depth: Float = 0.06f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val path = Path()
        val c = Offset(size.width / 2f, size.height / 2f)
        val r = minOf(size.width, size.height) / 2f
        val steps = 180
        for (i in 0..steps) {
            val a = (i.toFloat() / steps) * 2f * PI.toFloat()
            val rr = r * (1f - depth + depth * cos(lobes * a))
            val p = Offset(c.x + rr * cos(a), c.y + rr * sin(a))
            if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
        }
        path.close()
        return Outline.Generic(path)
    }
}

private val GlassShapes: List<Shape> = listOf(
    RoundedCornerShape(22.dp),
    CookieShape(),
    RoundedCornerShape(topStartPercent = 50, topEndPercent = 50, bottomStartPercent = 12, bottomEndPercent = 12),
    RoundedCornerShape(22.dp),
    RoundedCornerShape(topStart = 40.dp, bottomEnd = 40.dp, topEnd = 10.dp, bottomStart = 10.dp),
)

/**
 * A cover's shape in Glass: artists round, everything else one of a few soft shapes,
 * chosen from [key] so a card keeps its shape from one visit to the next.
 */
fun glassCoverShape(key: String?, artist: Boolean): Shape =
    if (artist) CircleShape else GlassShapes[((key?.hashCode() ?: 0) and 0x7fffffff) % GlassShapes.size]
