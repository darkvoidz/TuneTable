package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.artworkAt
import com.darkvoidz.tunetable.ui.theme.Accent

/**
 * The Library in the Panorama style: its sections side by side in one row that
 * scrolls sideways, each under a big thin word the covers partly hide.
 *
 * First a "start" block of accent tiles for the places with no cover of their
 * own (Liked music, Downloads, Local Music, Replay, the playlists kept on this
 * computer, a new playlist), then each library shelf as a three-row grid of
 * covers with their names printed on them. A section's word opens the whole
 * shelf, as Show all does elsewhere.
 *
 * Only for a loaded library: signed out, loading and failing keep the shared
 * [com.darkvoidz.tunetable.ui.screens.LibraryScreen], whose messages and
 * skeleton already say the right thing. Desktop only, so the phone's Library
 * and every other style stay as they are.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun DesktopPanoramaLibrary(
    shelves: List<HomeShelf>,
    links: List<ShelfItem>,
    deviceItems: List<ShelfItem>,
    listState: LazyListState,
    onItemClick: (ShelfItem) -> Unit,
    onItemSecondary: (ShelfItem) -> Unit,
    onShowAll: (HomeShelf) -> Unit,
    onNewPlaylist: () -> Unit,
    onReplay: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val loaded = remember(shelves) { shelves.filter { it.items.isNotEmpty() } }
    val playlists = loaded.firstOrNull { it.title == YtMusicRepository.PLAYLISTS_SHELF }
    // Liked music has its own start tile, so the playlists don't show it a
    // second time, here or behind the section's word.
    val sections = remember(loaded) {
        loaded.map { shelf ->
            if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) {
                shelf.copy(items = shelf.items.filterNot { it.browseId == YtMusicRepository.LIKED_MUSIC })
            } else {
                shelf
            }
        }.filter { it.items.isNotEmpty() }
    }
    // Liked music is a playlist like any other in the account's list; the
    // start tile opens that one, or the same page by its id when the list
    // doesn't carry it.
    val liked = playlists?.items?.firstOrNull { it.browseId == YtMusicRepository.LIKED_MUSIC }
        ?: ShelfItem(
            title = DesktopStrings["liked_music", "Liked music"],
            subtitle = "",
            thumbnailUrl = null,
            videoId = null,
            browseId = YtMusicRepository.LIKED_MUSIC,
        )
    PanoramaTurnstileStrip()
    val onDeviceTitle = DesktopStrings["on_device", "On device"]
    val startTiles = buildList {
        add(StartTile(liked.title, Icons.Rounded.Favorite, 1f) { onItemClick(liked) })
        links.forEach { link ->
            val icon = if (link.browseId == links.firstOrNull()?.browseId) Icons.Rounded.Download else Icons.Rounded.Folder
            add(StartTile(link.title, icon, 0.88f) { onItemClick(link) })
        }
        add(StartTile(DesktopStrings["replay", "Replay"], Icons.Rounded.History, 0.76f, onReplay))
        if (deviceItems.isNotEmpty()) {
            add(StartTile(onDeviceTitle, Icons.Rounded.Computer, 0.76f) {
                onShowAll(HomeShelf(title = onDeviceTitle, items = deviceItems))
            })
        }
        add(StartTile(DesktopStrings["new_playlist", "New playlist"], Icons.Rounded.Add, 0.64f, onNewPlaylist))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding())
            .panoramaWheel(listState),
        contentAlignment = Alignment.CenterStart,
    ) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(start = 56.dp, end = 140.dp),
            horizontalArrangement = Arrangement.spacedBy(SECTION_GAP),
            verticalAlignment = Alignment.Top,
            modifier = Modifier.fillMaxWidth(),
        ) {
            item(key = "start") {
                PanoramaSection(DesktopStrings["d_start", "start"], onTitleClick = null, turn = 0) {
                    TileGrid(columns = 2, count = startTiles.size, turn = 0) { index ->
                        val tile = startTiles[index]
                        AccentTile(tile.label, tile.icon, tile.alpha, tile.onClick)
                    }
                }
            }
            itemsIndexed(sections, key = { _, it -> "shelf:${it.title}" }) { position, shelf ->
                val shown = shelf.items.take(ROWS * MAX_COLUMNS)
                val columns = (shown.size + ROWS - 1) / ROWS
                val turn = (position + 1) * TURN_PER_SECTION
                PanoramaSection(shelf.title.lowercase(), onTitleClick = { onShowAll(shelf) }, turn = turn) {
                    TileGrid(columns = columns, count = shown.size, turn = turn) { index ->
                        val item = shown[index]
                        CoverTile(item, onClick = { onItemClick(item) }, onSecondary = { onItemSecondary(item) })
                    }
                }
            }
        }
    }
}

/**
 * The wheel turns a Panorama strip: a mouse has no sideways wheel, and the page
 * has nothing to scroll up or down.
 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun Modifier.panoramaWheel(listState: LazyListState): Modifier =
    onPointerEvent(PointerEventType.Scroll) { event ->
        val change = event.changes.firstOrNull() ?: return@onPointerEvent
        val delta = change.scrollDelta
        val step = if (kotlin.math.abs(delta.x) > kotlin.math.abs(delta.y)) delta.x else delta.y
        if (step != 0f) {
            listState.dispatchRawDelta(step * WHEEL_STEP_PX)
            change.consume()
        }
    }

private class StartTile(val label: String, val icon: ImageVector, val alpha: Float, val onClick: () -> Unit)

/**
 * A section: its word, with the tiles drawn over its lower part. [turn] is where it comes in the
 * page's turnstile: the word swings in at [turn], its columns after it.
 */
@Composable
internal fun PanoramaSection(title: String, onTitleClick: (() -> Unit)?, turn: Int = 0, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(-TITLE_OVERLAP)) {
        Text(
            text = title,
            fontSize = 64.sp,
            fontWeight = FontWeight.Light,
            lineHeight = 64.sp,
            letterSpacing = (-1).sp,
            color = Color.White.copy(alpha = 0.62f),
            maxLines = 1,
            modifier = Modifier.panoramaTurnstile(turn)
                .then(if (onTitleClick != null) Modifier.clip(RoundedCornerShape(4.dp)).clickable(onClick = onTitleClick) else Modifier),
        )
        content()
    }
}

/** [count] tiles in [columns] columns, filled down each column first, as the strip reads left to right. */
@Composable
internal fun TileGrid(columns: Int, count: Int, turn: Int = 0, tile: @Composable (Int) -> Unit) {
    val rows = if (columns == 0) 0 else (count + columns - 1) / columns
    Row(horizontalArrangement = Arrangement.spacedBy(TILE_GAP)) {
        repeat(columns) { column ->
            Column(Modifier.panoramaTurnstile(turn + 1 + column), verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                repeat(rows) { row ->
                    val index = column * rows + row
                    if (index < count) tile(index)
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CoverTile(item: ShelfItem, onClick: () -> Unit, onSecondary: () -> Unit) {
    Box(
        Modifier
            .size(TILE)
            .clip(RoundedCornerShape(2.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .combinedClickable(onClick = onClick, onLongClick = onSecondary),
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(TILE_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        // Darkens only the foot, so the name reads on any cover.
        Box(
            Modifier
                .matchParentSize()
                .background(Brush.verticalGradient(0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.66f))),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 7.dp)) {
            Text(
                text = item.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 17.sp,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun AccentTile(label: String, icon: ImageVector, alpha: Float, onClick: () -> Unit) {
    Box(
        Modifier
            .size(TILE)
            .clip(RoundedCornerShape(2.dp))
            .background(Accent.Solid.copy(alpha = alpha))
            .clickable(onClick = onClick),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = Accent.OnSolid,
            modifier = Modifier.align(Alignment.Center).padding(bottom = 14.dp).size(34.dp),
        )
        Text(
            text = label,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = Accent.OnSolid,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 7.dp),
        )
    }
}

internal val PANORAMA_TILE = 124.dp
internal val PANORAMA_TILE_GAP = 8.dp
internal val PANORAMA_SECTION_GAP = 72.dp
private val TILE = PANORAMA_TILE
private val TILE_GAP = PANORAMA_TILE_GAP
private val SECTION_GAP = PANORAMA_SECTION_GAP

/** How far the covers ride up over their section's word. */
private val TITLE_OVERLAP = 26.dp
private const val TILE_ART_PX = 256
private const val ROWS = 3

/** Turnstile steps a section takes: its word and up to three columns. */
internal const val TURN_PER_SECTION = 4
private const val MAX_COLUMNS = 3

/** Pixels the strip moves per wheel notch. */
private const val WHEEL_STEP_PX = 64f
