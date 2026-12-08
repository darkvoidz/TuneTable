package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.data.model.MoodGenre
import com.darkvoidz.tunetable.data.model.MoodGenreSection

/**
 * Explore in the TuneTable layout: a huge title with a tab for each of YouTube's groups, the
 * first four of a group as big poster cards, the rest as smaller posters in a grid. Every poster
 * is the category's own colour with its cover tilted into the corner.
 */
@Composable
internal fun TuneTableExplore(
    sections: List<MoodGenreSection>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onCategoryClick: (MoodGenre) -> Unit,
) {
    var tab by remember { mutableStateOf<String?>(null) }
    val shown = remember(sections, tab) {
        if (tab == null) sections else sections.filter { it.title == tab }
    }
    val gutter = DesktopPageGutter
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth > 1100.dp -> 5
            maxWidth > 760.dp -> 4
            else -> 3
        }
        LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
            item(key = "header") {
                Row(
                    Modifier.fillMaxWidth().padding(start = gutter, end = gutter, top = 4.dp, bottom = 20.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text("Explore", fontWeight = FontWeight.Black, fontSize = 60.sp, lineHeight = 60.sp, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 8.dp)) {
                        ExploreTab("All", tab == null) { tab = null }
                        sections.forEach { section -> ExploreTab(section.title, tab == section.title) { tab = section.title } }
                    }
                }
            }
            shown.forEachIndexed { sectionIndex, section ->
                val lead = if (sectionIndex == 0) section.items.take(LEAD_POSTERS) else emptyList()
                val rest = section.items.drop(lead.size)
                if (lead.isNotEmpty()) item(key = "lead:${section.title}") {
                    Row(Modifier.fillMaxWidth().padding(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        lead.forEachIndexed { i, mood ->
                            ExplorePoster(mood, i, height = 210.dp, big = true, modifier = Modifier.weight(1f), enter = i) { onCategoryClick(mood) }
                        }
                        repeat(LEAD_POSTERS - lead.size) { Spacer(Modifier.weight(1f)) }
                    }
                    Spacer(Modifier.height(30.dp))
                }
                if (rest.isNotEmpty()) item(key = "title:${section.title}") {
                    Text(
                        section.title,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        modifier = Modifier.padding(start = gutter, end = gutter, bottom = 14.dp),
                    )
                }
                items(rest.chunked(columns), key = { row -> "row:${section.title}:${row.first().browseId}|${row.first().params}" }) { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = gutter, end = gutter, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        row.forEachIndexed { i, mood ->
                            ExplorePoster(mood, i + 1, height = 118.dp, big = false, modifier = Modifier.weight(1f), enter = LEAD_POSTERS + section.items.indexOf(mood)) { onCategoryClick(mood) }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                item(key = "gap:${section.title}") { Spacer(Modifier.height(18.dp)) }
            }
        }
    }
}

@Composable
private fun ExploreTab(label: String, on: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        Modifier
            .clip(shape)
            .then(if (on) Modifier.desktopSelected(true, shape) else Modifier.background(Color.White.copy(alpha = 0.08f)))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Text(label, color = if (on) desktopOnAccentFill() else Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
    }
}

/** One category as a poster: its colour, its title large, its cover tilted into the corner. */
@Composable
internal fun ExplorePoster(mood: MoodGenre, index: Int, height: Dp, big: Boolean, modifier: Modifier, enter: Int = 0, onClick: () -> Unit) {
    val shape = RoundedCornerShape(if (big) 20.dp else 14.dp)
    val base = mood.stripeColor?.let { Color(it.toInt()) } ?: POSTER_COLOURS[index % POSTER_COLOURS.size]
    Box(
        modifier
            .desktopEnter(enter)
            .desktopHoverLift(shape, scale = if (big) 1.02f else 1.035f)
            .height(height)
            .shadow(if (big) 16.dp else 6.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(base, lerp(base, Color.Black, 0.45f))))
            .desktopHoverWash()
            .clickable(onClick = onClick),
    ) {
        val art = if (big) 150.dp else 84.dp
        DesktopArtwork(
            mood.thumbnailUrl,
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = art * 0.18f, y = art * 0.16f)
                .rotate(20f)
                .size(art)
                .shadow(12.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp)),
            px = if (big) 320 else 200,
        )
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.25f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(start = if (big) 20.dp else 14.dp, bottom = if (big) 18.dp else 12.dp, end = art * 0.6f)) {
            Text(
                mood.title,
                fontWeight = FontWeight.Black,
                fontSize = if (big) 28.sp else 17.sp,
                lineHeight = if (big) 30.sp else 19.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                color = Color.White,
            )
        }
    }
}

private const val LEAD_POSTERS = 4

/** For categories YouTube gives no colour. */
private val POSTER_COLOURS = listOf(
    Color(0xFF43C6AC), Color(0xFFFF6A3D), Color(0xFF6A5BFF), Color(0xFFEF476F), Color(0xFF2F8CFF), Color(0xFFA855F7),
)
