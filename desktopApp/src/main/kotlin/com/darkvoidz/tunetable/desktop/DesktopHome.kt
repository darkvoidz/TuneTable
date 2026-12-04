package com.darkvoidz.tunetable.desktop

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.ui.theme.Accent
import java.time.LocalTime

/** What Home's chips narrow the page to. */
private enum class HomeFilter(val label: String) { ALL("All"), SONGS("Songs"), MIXES("Mixes"), PLAYLISTS("Playlists") }

/**
 * Home on the desktop, laid out for a wide window rather than a phone's column: a greeting with
 * the filter chips beside it; a hero for picking up where you left off, with Recently played
 * beside it; eight quick picks in a grid; then the feed's shelves as rows of large covers.
 *
 * In Turntable mode the hero is the record itself, turning while it plays; otherwise it is the
 * cover. (Crate digging and Your shelf join it here once those pages come to the desktop.)
 */
@Composable
internal fun DesktopHome(
    shelves: List<HomeShelf>,
    recent: List<Song>,
    /** What to pick up: the song loaded now, or the last one played. */
    resume: Song?,
    isPlaying: Boolean,
    playingNow: Boolean,
    turntable: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onResume: () -> Unit,
    onPlayRecent: (Song) -> Unit,
    onItemClick: (ShelfItem, String?) -> Unit,
) {
    if (DesktopLook.panorama) {
        PanoramaHome(shelves, recent, resume, isPlaying && playingNow, playingNow, listState, contentPadding, onResume, onPlayRecent, onItemClick)
        return
    }
    var filter by remember { mutableStateOf(HomeFilter.ALL) }
    val quickPicks = remember(shelves) { quickPicksOf(shelves) }
    val rows = remember(shelves, filter, quickPicks) {
        // What the quick picks already show isn't shown again in the shelves under them.
        val picked = if (filter == HomeFilter.ALL) quickPicks.mapNotNull { it.first.browseId }.toSet() else emptySet()
        shelves.mapNotNull { shelf ->
            shelf.copy(items = shelf.items.filterNot { it.browseId != null && it.browseId in picked }).filteredBy(filter)
        }
    }
    val gutter = DesktopPageGutter

    LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item(key = "header") {
            Row(
                Modifier.fillMaxWidth().padding(start = gutter, end = gutter, top = 8.dp, bottom = 16.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(greeting(), color = Accent.Icon, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.labelLarge)
                    Text("Welcome back", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    HomeFilter.entries.forEach { option ->
                        val on = option == filter
                        Box(
                            Modifier
                                .desktopSelected(on)
                                .background(if (on) Color.Transparent else Color.White.copy(alpha = 0.07f))
                                .clickable { filter = option }
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Text(
                                option.label,
                                color = if (on) desktopOnAccentFill() else Color.White,
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
            }
        }
        if (filter == HomeFilter.ALL && (resume != null || recent.isNotEmpty())) item(key = "hero") {
            Row(
                Modifier.fillMaxWidth().height(196.dp).padding(horizontal = gutter),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (resume != null) {
                    ResumeHero(resume, isPlaying = isPlaying && playingNow, playingNow, turntable, onResume, Modifier.weight(1f).fillMaxHeight())
                }
                if (recent.isNotEmpty()) {
                    RecentList(recent, onPlayRecent, Modifier.width(310.dp).fillMaxHeight())
                }
            }
            Spacer(Modifier.height(16.dp))
        }
        if (filter == HomeFilter.ALL && quickPicks.isNotEmpty()) item(key = "picks") {
            QuickPicks(quickPicks, onItemClick, Modifier.padding(horizontal = gutter))
            Spacer(Modifier.height(10.dp))
        }
        items(rows, key = { "shelf:" + it.title }) { shelf ->
            DesktopShelf(shelf, onItemClick)
            Spacer(Modifier.height(6.dp))
        }
    }
}

/** Picking up where you left off: the record turning in Turntable mode, the cover otherwise. */
@Composable
private fun ResumeHero(
    song: Song,
    isPlaying: Boolean,
    playingNow: Boolean,
    turntable: Boolean,
    onResume: () -> Unit,
    modifier: Modifier,
) {
    val shape = RoundedCornerShape(if (DesktopLook.windows11) 8.dp else 16.dp)
    BoxWithConstraints(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.04f))
            .background(Brush.linearGradient(listOf(Accent.Start.copy(alpha = 0.30f * heroWash()), Color.Transparent)))
            .clickable(onClick = onResume),
    ) {
        val height = maxHeight
        if (turntable) {
            // The record, off the right edge, its label the cover; it turns while it plays.
            val record = maxHeight * 1.25f
            val angle = if (isPlaying) {
                rememberInfiniteTransition(label = "record").animateFloat(
                    0f, 360f, infiniteRepeatable(tween(4_000, easing = LinearEasing), RepeatMode.Restart), label = "turn",
                ).value
            } else {
                0f
            }
            Box(
                Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 0.dp)
                    .size(record)
                    .offset(x = record * 0.18f),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    drawCircle(Color(0xFF0E0E0E))
                    val grooves = 22
                    for (i in 1..grooves) {
                        val r = size.minDimension / 2f * (0.36f + 0.62f * i / grooves)
                        drawCircle(Color.White.copy(alpha = 0.035f), radius = r, style = Stroke(1f))
                    }
                }
                DesktopArtwork(
                    song.thumbnailUrl,
                    Modifier.size(record * 0.34f).clip(CircleShape).rotate(angle),
                    px = 256,
                )
            }
        }
        Row(Modifier.fillMaxSize().padding(22.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!turntable) {
                DesktopArtwork(song.thumbnailUrl, Modifier.size(height - 44.dp).clip(RoundedCornerShape(10.dp)), px = 384)
                Spacer(Modifier.width(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    if (turntable) "LAST ON THE TURNTABLE" else "JUMP BACK IN",
                    color = Accent.Icon,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 0.6.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(song.title, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = Color.White.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                Row(
                    Modifier
                        .desktopSelected(true)
                        .clickable(onClick = onResume)
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val ink = desktopOnAccentFill()
                    Icon(if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, tint = ink, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        when {
                            isPlaying -> "Pause"
                            playingNow -> "Play"
                            else -> "Resume"
                        },
                        color = ink,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (turntable) Spacer(Modifier.width(height))
        }
    }
}

/** The last few songs played, one click each. */
@Composable
private fun RecentList(recent: List<Song>, onPlay: (Song) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(if (DesktopLook.windows11) 8.dp else 16.dp)
    Column(
        modifier
            .clip(shape)
            .background(Color.White.copy(alpha = 0.045f))
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Text("Recently played", fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 8.dp, bottom = 6.dp))
        recent.take(4).forEach { song ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .desktopHoverWash()
                    .clickable { onPlay(song) }
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DesktopArtwork(song.thumbnailUrl, Modifier.size(30.dp).clip(RoundedCornerShape(5.dp)), px = 96)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    Text(song.artist, maxLines = 1, overflow = TextOverflow.Ellipsis, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Eight of what you come back to, four across: one click opens it. */
@Composable
private fun QuickPicks(picks: List<Pair<ShelfItem, String?>>, onItemClick: (ShelfItem, String?) -> Unit, modifier: Modifier) {
    val shape = RoundedCornerShape(if (DesktopLook.windows11) 6.dp else 10.dp)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        picks.chunked(4).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (item, shelf) ->
                    Row(
                        Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(shape)
                            .background(Color.White.copy(alpha = 0.055f))
                            .desktopHoverWash()
                            .clickable { onItemClick(item, shelf) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        DesktopArtwork(item.thumbnailUrl, Modifier.size(56.dp), px = 160)
                        Spacer(Modifier.width(12.dp))
                        Text(item.title, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(end = 10.dp))
                    }
                }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** The first eight releases and mixes across the feed, each once. */
private fun quickPicksOf(shelves: List<HomeShelf>): List<Pair<ShelfItem, String?>> =
    shelves.flatMap { shelf -> shelf.items.map { it to shelf.title } }
        .filter { (item, _) -> item.browseId != null && item.videoId == null && !item.browseId!!.startsWith("UC") }
        .distinctBy { it.first.browseId }
        .take(8)

/** A shelf with only what the chip asks for; null when nothing of it is left. */
private fun HomeShelf.filteredBy(filter: HomeFilter): HomeShelf? {
    val kept = when (filter) {
        HomeFilter.ALL -> items
        HomeFilter.SONGS -> items.filter { it.videoId != null && !it.isVideo }
        HomeFilter.MIXES -> items.filter { it.browseId != null && (it.title.contains("mix", ignoreCase = true) || it.browseId!!.startsWith("RD")) }
        HomeFilter.PLAYLISTS -> items.filter { it.browseId?.let { id -> id.startsWith("VL") || id.startsWith("PL") } == true }
    }
    return if (kept.isEmpty()) null else copy(items = kept)
}

private fun greeting(): String = when (LocalTime.now().hour) {
    in 5..11 -> "Good morning"
    in 12..16 -> "Good afternoon"
    else -> "Good evening"
}

/** How strongly the hero takes the accent: a hint in the Windows 11 look. */
private fun heroWash(): Float = if (DesktopLook.windows11) 0.4f else 1f

/**
 * Home in the Panorama style, laid out as the Library is: sections side by side in
 * one row that scrolls sideways, each under a big thin word. First the greeting,
 * over what to pick up and the chips; then Recently played, the quick picks and
 * the feed's shelves. Song shelves are lists, the rest covers.
 */
@Composable
private fun PanoramaHome(
    shelves: List<HomeShelf>,
    recent: List<Song>,
    resume: Song?,
    isPlaying: Boolean,
    playingNow: Boolean,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onResume: () -> Unit,
    onPlayRecent: (Song) -> Unit,
    onItemClick: (ShelfItem, String?) -> Unit,
) {
    var filter by remember { mutableStateOf(HomeFilter.ALL) }
    val quickPicks = remember(shelves) { quickPicksOf(shelves) }
    val rows = remember(shelves, filter, quickPicks) {
        val picked = if (filter == HomeFilter.ALL) quickPicks.mapNotNull { it.first.browseId }.toSet() else emptySet()
        shelves.mapNotNull { shelf ->
            shelf.copy(items = shelf.items.filterNot { it.browseId != null && it.browseId in picked }).filteredBy(filter)
        }
    }
    PanoramaTurnstileStrip()
    Box(
        Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding())
            .panoramaWheel(listState),
        contentAlignment = Alignment.CenterStart,
    ) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(start = 56.dp, end = 140.dp),
            horizontalArrangement = Arrangement.spacedBy(PANORAMA_SECTION_GAP),
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "greeting") {
                PanoramaSection(greeting().lowercase(), onTitleClick = null, turn = 0) {
                    Column(Modifier.panoramaTurnstile(1), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        if (resume != null) PanoramaResume(resume, isPlaying, playingNow, onResume)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HomeFilter.entries.forEach { option ->
                                val on = option == filter
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(if (on) Accent.Solid else Color.Transparent)
                                        .then(if (on) Modifier else Modifier.background(Color.White.copy(alpha = 0.08f)))
                                        .clickable { filter = option }
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(option.label.lowercase(), fontSize = 15.sp, color = if (on) Accent.OnSolid else Color.White)
                                }
                            }
                        }
                    }
                }
            }
            if (filter == HomeFilter.ALL && recent.isNotEmpty()) item(key = "recent") {
                PanoramaSection("recently played", onTitleClick = null, turn = TURN_PER_SECTION) {
                    SongColumns(recent.take(PANORAMA_SONGS), turn = TURN_PER_SECTION) { song ->
                        PanoramaSongRow(song.title, song.artist, song.thumbnailUrl) { onPlayRecent(song) }
                    }
                }
            }
            if (filter == HomeFilter.ALL && quickPicks.isNotEmpty()) item(key = "picks") {
                val shown = quickPicks.take(PANORAMA_ROWS * 3)
                PanoramaSection("quick picks", onTitleClick = null, turn = 2 * TURN_PER_SECTION) {
                    TileGrid(columns = (shown.size + PANORAMA_ROWS - 1) / PANORAMA_ROWS, count = shown.size, turn = 2 * TURN_PER_SECTION) { index ->
                        val (item, shelf) = shown[index]
                        CoverTile(item, onClick = { onItemClick(item, shelf) }, onSecondary = {})
                    }
                }
            }
            itemsIndexed(rows, key = { _, it -> "shelf:" + it.title }) { position, shelf ->
                val turn = (position + 3) * TURN_PER_SECTION
                PanoramaSection(shelf.title.lowercase(), onTitleClick = null, turn = turn) {
                    val songs = shelf.items.count { it.videoId != null } * 2 > shelf.items.size
                    if (songs) {
                        SongColumns(shelf.items.take(PANORAMA_SONGS), turn = turn) { item ->
                            PanoramaSongRow(item.title, item.subtitle, item.thumbnailUrl) { onItemClick(item, shelf.title) }
                        }
                    } else {
                        val shown = shelf.items.take(PANORAMA_ROWS * 3)
                        TileGrid(columns = (shown.size + PANORAMA_ROWS - 1) / PANORAMA_ROWS, count = shown.size, turn = turn) { index ->
                            val item = shown[index]
                            CoverTile(item, onClick = { onItemClick(item, shelf.title) }, onSecondary = {})
                        }
                    }
                }
            }
        }
    }
}

/** What to pick up, as one big cover with its name on it. */
@Composable
private fun PanoramaResume(song: Song, isPlaying: Boolean, playingNow: Boolean, onResume: () -> Unit) {
    Box(
        Modifier
            .size(256.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable(onClick = onResume),
    ) {
        DesktopArtwork(song.thumbnailUrl, Modifier.matchParentSize(), px = 512)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f))))
        Row(
            Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(song.title, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artist, fontSize = 14.sp, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(Accent.Solid),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = when {
                        isPlaying -> "Pause"
                        playingNow -> "Play"
                        else -> "Resume"
                    },
                    tint = Accent.OnSolid,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

/** Up to eight songs, four to a column, read down then across. */
@Composable
private fun <T> SongColumns(items: List<T>, turn: Int = 0, row: @Composable (T) -> Unit) {
    // Below the word rather than over it, as covers are: a word behind text reads as neither.
    Row(Modifier.padding(top = 34.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        items.chunked(PANORAMA_SONGS / 2).forEachIndexed { index, column ->
            Column(Modifier.panoramaTurnstile(turn + 1 + index), verticalArrangement = Arrangement.spacedBy(PANORAMA_TILE_GAP)) {
                column.forEach { row(it) }
            }
        }
    }
}

@Composable
private fun PanoramaSongRow(title: String, subtitle: String, thumbnailUrl: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .width(300.dp)
            .clip(RoundedCornerShape(2.dp))
            .desktopHoverWash()
            .clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopArtwork(thumbnailUrl, Modifier.size(56.dp).clip(RoundedCornerShape(2.dp)), px = 160)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, fontSize = 14.sp, color = DesktopSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private const val PANORAMA_ROWS = 3
private const val PANORAMA_SONGS = 8
