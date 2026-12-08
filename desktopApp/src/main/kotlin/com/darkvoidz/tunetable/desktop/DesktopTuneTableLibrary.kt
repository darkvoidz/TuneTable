package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.ui.theme.Accent

/**
 * Library in the TuneTable layout: a big title with New playlist beside it, a chip for each of
 * the library's shelves, and the chosen shelf as a grid of covers six across. Playlists lead with
 * a large Liked Music card that names its first songs; Spotify's playlists wear a green badge.
 */
@Composable
internal fun TuneTableLibrary(
    shelves: List<HomeShelf>,
    likedSongs: List<Song>,
    links: List<ShelfItem>,
    deviceItems: List<ShelfItem>,
    listState: LazyListState,
    contentPadding: PaddingValues,
    onItemClick: (ShelfItem) -> Unit,
    onItemSecondary: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
) {
    val onDeviceTitle = DesktopStrings["on_device", "On device"]
    val loaded = remember(shelves, deviceItems) {
        buildList {
            shelves.filter { it.items.isNotEmpty() }.forEach { shelf ->
                add(
                    if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) {
                        shelf.copy(items = shelf.items.filterNot { it.browseId == YtMusicRepository.LIKED_MUSIC })
                    } else {
                        shelf
                    },
                )
            }
            if (deviceItems.isNotEmpty()) add(HomeShelf(title = onDeviceTitle, items = deviceItems))
        }
    }
    var chosen by rememberSaveable { mutableStateOf(YtMusicRepository.PLAYLISTS_SHELF) }
    val shelf = loaded.firstOrNull { it.title == chosen } ?: loaded.firstOrNull()
    val liked = shelves.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
        ?.items?.firstOrNull { it.browseId == YtMusicRepository.LIKED_MUSIC }
        ?: ShelfItem(DesktopStrings["liked_music", "Liked music"], "", null, null, YtMusicRepository.LIKED_MUSIC)
    val withLiked = shelf?.title == YtMusicRepository.PLAYLISTS_SHELF
    val round = shelf?.items?.all { it.browseId?.startsWith("UC") == true } == true
    val gutter = DesktopPageGutter
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth > 1100.dp -> 6
            maxWidth > 820.dp -> 5
            else -> 4
        }
        val gap = 18.dp
        val tile = (maxWidth - gutter * 2 - gap * (columns - 1)) / columns
        LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
            item(key = "header") {
                Row(
                    Modifier.fillMaxWidth().padding(start = gutter, end = gutter, top = 4.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text("Library", fontWeight = FontWeight.Black, fontSize = 46.sp, lineHeight = 48.sp, modifier = Modifier.weight(1f))
                    Row(
                        Modifier
                            .padding(bottom = 6.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .desktopSelected(true, RoundedCornerShape(20.dp))
                            .clickable(onClick = onNewPlaylist)
                            .padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Add, null, tint = desktopOnAccentFill(), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(DesktopStrings["new_playlist", "New playlist"], color = desktopOnAccentFill(), fontWeight = FontWeight.Bold)
                    }
                }
            }
            item(key = "chips") {
                Row(
                    Modifier.fillMaxWidth().padding(start = gutter, end = gutter, bottom = 22.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    loaded.forEach { option -> LibraryChip(option.title, option.title == shelf?.title) { chosen = option.title } }
                    links.forEach { link -> LibraryChip(link.title, false) { onItemClick(link) } }
                }
            }
            if (shelf == null) return@LazyColumn
            val items = shelf.items
            val leadCount = if (withLiked) (columns - 2) * 2 else 0
            if (withLiked) item(key = "lead") {
                val lead = items.take(leadCount)
                Row(Modifier.fillMaxWidth().padding(horizontal = gutter), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    LikedMusicCard(liked, likedSongs, Modifier.width(tile * 2 + gap).height((tile + TILE_TEXT) * 2 + gap)) { onItemClick(liked) }
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        lead.chunked(columns - 2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                                row.forEach { LibraryTile(it, tile, round = false, enter = 1 + lead.indexOf(it), onClick = { onItemClick(it) }, onSecondary = { onItemSecondary(it) }) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(gap))
            }
            items(items.drop(leadCount).chunked(columns), key = { row -> "row:${shelf.title}:${row.first().browseId ?: row.first().videoId}" }) { row ->
                Row(Modifier.fillMaxWidth().padding(start = gutter, end = gutter, bottom = gap), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEachIndexed { i, it -> LibraryTile(it, tile, round = round, enter = leadCount + 1 + items.indexOf(row.first()) - leadCount + i, onClick = { onItemClick(it) }, onSecondary = { onItemSecondary(it) }) }
                }
            }
        }
    }
}

@Composable
private fun LibraryChip(label: String, on: Boolean, onClick: () -> Unit) {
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

/** Liked Music, two covers wide and two tall: the accent's colours and its first songs named. */
@Composable
private fun LikedMusicCard(item: ShelfItem, likedSongs: List<Song>, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    val plain = DesktopLook.none || DesktopLook.graphite
    val start = if (plain) Color(0xFF3A3A3D) else Accent.End
    val end = if (plain) Color(0xFF26262A) else Accent.Start
    Column(
        modifier
            .desktopEnter(0)
            .desktopHoverLift(shape, scale = 1.015f)
            .shadow(16.dp, shape)
            .clip(shape)
            .background(Brush.linearGradient(listOf(start, lerp(start, end, 0.55f), end)))
            .then(DesktopLook.outline?.let { Modifier.border(1.dp, it, shape) } ?: Modifier)
            .clickable(onClick = onClick)
            .padding(24.dp),
        verticalArrangement = Arrangement.Bottom,
    ) {
        if (likedSongs.isNotEmpty()) {
            Text(
                likedSongs.take(8).joinToString(" · ") { it.title } + " …",
                color = Color.White.copy(alpha = 0.85f),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(10.dp))
        }
        Text(item.title, fontWeight = FontWeight.Black, fontSize = 32.sp, lineHeight = 34.sp)
        Text(
            if (likedSongs.isEmpty()) item.subtitle else "${likedSongs.size}+ songs",
            color = Color.White.copy(alpha = 0.85f),
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(12.dp))
        Box(
            Modifier.size(48.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(Color.White).clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF111111), modifier = Modifier.size(26.dp))
        }
    }
}

/** A cover in the grid, its name and line under it; Spotify's carry a small green badge. */
@Composable
private fun LibraryTile(item: ShelfItem, size: Dp, round: Boolean, enter: Int = 0, onClick: () -> Unit, onSecondary: () -> Unit) {
    val shape = if (round) CircleShape else RoundedCornerShape(14.dp)
    Column(
        Modifier
            .width(size)
            .desktopEnter(enter)
            .desktopHoverLift(RoundedCornerShape(14.dp), elevation = 0.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        Box {
            DesktopArtwork(item.thumbnailUrl, Modifier.size(size).shadow(8.dp, shape).clip(shape), px = 320)
            if (item.browseId?.let(DesktopSpotifyLibrary::isSpotifyPage) == true) {
                Text(
                    "SPOTIFY",
                    color = Color.Black,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 10.sp,
                    modifier = Modifier
                        .padding(10.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(Color(0xFF1DB954))
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(item.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        if (item.subtitle.isNotBlank()) {
            Text(item.subtitle, color = DesktopSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** The room a tile's name and line take under its cover. */
private val TILE_TEXT = 46.dp
