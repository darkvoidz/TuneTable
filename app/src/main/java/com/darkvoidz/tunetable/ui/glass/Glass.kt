package com.darkvoidz.tunetable.ui.glass

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.model.artworkAt

/**
 * The Glass layout's floor: the playing song's cover, blown up and blurred
 * until only its colours are left, behind every page and the player. A veil
 * in [veil] keeps words on top readable; with nothing playing it is just the
 * veil's colour.
 */
@Composable
fun GlassBackdrop(
    song: Song?,
    modifier: Modifier = Modifier,
    /** Laid over the colours; the page background by default, the player passes black. */
    veil: Color = MaterialTheme.colorScheme.background.copy(alpha = 0.55f),
) {
    val url = song?.thumbnailUrl
    Box(modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = url,
            transitionSpec = { fadeIn(tween(700)) togetherWith fadeOut(tween(700)) },
            label = "glassBackdrop",
        ) { art ->
            if (art != null) {
                AsyncImage(
                    model = art.artworkAt(240),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    // A little more colour than the cover has, as the blur washes it out.
                    colorFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.5f) }),
                    modifier = Modifier
                        .fillMaxSize()
                        // Blur needs Android 12; before that the veil does more of the work.
                        .then(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) Modifier.blur(80.dp) else Modifier),
                )
            }
        }
        val extra = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) 0f else 0.25f
        Box(Modifier.fillMaxSize().background(veil.copy(alpha = (veil.alpha + extra).coerceAtMost(0.95f))))
    }
}

/**
 * A Glass surface: frosted and tinted with the accent, with a faint light edge.
 * The backdrop under it is already blurred, so a tint reads as frosted glass
 * without sampling and blurring again.
 */
fun Modifier.glassSurface(accent: Color, shape: Shape, tinted: Boolean = true): Modifier {
    val base = Color.Black.copy(alpha = 0.28f)
    val fill = if (tinted) accent.copy(alpha = 0.24f).compositeOver(base) else Color.White.copy(alpha = 0.12f)
    return this
        .clip(shape)
        .background(fill)
        .border(1.dp, Color.White.copy(alpha = 0.13f), shape)
}
