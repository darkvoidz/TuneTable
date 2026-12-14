package com.darkvoidz.tunetable.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.sp

/**
 * Text that never splits a word across lines. Where the longest word is wider
 * than the space (a big font scale on a narrow tile: "Photograp / h"), the
 * size steps down until that word fits on one line, no smaller than [minSize].
 */
@Composable
fun WordSafeText(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    maxLines: Int = 2,
    minSize: TextUnit = 11.sp,
) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer()
        val base = style.copy(fontWeight = fontWeight ?: style.fontWeight)
        val width = constraints.maxWidth
        val size = remember(text, base, width) {
            val longest = text.split(' ', '\n').maxByOrNull { it.length }.orEmpty()
            var current = if (base.fontSize.isSpecified) base.fontSize.value else 14f
            val floor = minSize.value
            if (longest.isNotEmpty() && width > 0) {
                while (current > floor &&
                    measurer.measure(longest, base.copy(fontSize = current.sp), maxLines = 1, softWrap = false).size.width > width
                ) current -= 1f
            }
            current.coerceAtLeast(floor).sp
        }
        Text(
            text,
            style = base.copy(fontSize = size, lineHeight = if (base.lineHeight.isSpecified && base.fontSize.isSpecified)
                (base.lineHeight.value * size.value / base.fontSize.value).sp else base.lineHeight),
            color = color,
            maxLines = maxLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
