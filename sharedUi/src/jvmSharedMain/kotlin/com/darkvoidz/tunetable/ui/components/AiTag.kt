package com.darkvoidz.tunetable.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.data.ai.AiMusic
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Whether [song]'s row wears the AI tag: Hide AI music is on and the song
 * counts as AI (see [AiMusic]). Redraws when the list, a label or the
 * listener's own word changes.
 */
@Composable
fun rememberAiTagged(song: Song): Boolean {
    val enabled by AiMusic.enabled.collectAsStateWithLifecycle()
    if (!enabled) return false
    val version by AiMusic.version.collectAsStateWithLifecycle()
    val kept by AiMusic.keptArtists.collectAsStateWithLifecycle()
    val marked by AiMusic.markedArtists.collectAsStateWithLifecycle()
    return remember(song, version, kept, marked) { AiMusic.tagged(song) }
}

/** As [rememberAiTagged], for a card or list row that isn't a song: see [AiMusic.isAi]. */
@Composable
fun rememberAiTagged(item: com.darkvoidz.tunetable.data.model.ShelfItem): Boolean {
    val enabled by AiMusic.enabled.collectAsStateWithLifecycle()
    if (!enabled) return false
    val version by AiMusic.version.collectAsStateWithLifecycle()
    val kept by AiMusic.keptArtists.collectAsStateWithLifecycle()
    val marked by AiMusic.markedArtists.collectAsStateWithLifecycle()
    return remember(item, version, kept, marked) { AiMusic.isAi(item) }
}

/** The small outlined "AI" ahead of a row's artist line. */
@Composable
fun AiTag(color: Color, modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.ai_generated)
    Text(
        text = "AI",
        style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.4.sp),
        color = color,
        maxLines = 1,
        softWrap = false,
        modifier = modifier
            .semantics { contentDescription = description }
            .border(1.dp, color.copy(alpha = 0.7f), RoundedCornerShape(5.dp))
            .padding(horizontal = 5.dp, vertical = 1.dp),
    )
}
