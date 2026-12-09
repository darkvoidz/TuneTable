package com.darkvoidz.tunetable.ui.screens

import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.launch
import androidx.compose.material.icons.rounded.Link
import com.darkvoidz.tunetable.ui.theme.LocalPanorama
import com.darkvoidz.tunetable.sharedui.resources.*
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.ScrollableDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import com.darkvoidz.tunetable.ui.components.ShelfRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.LibraryPage
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.UiState
import com.darkvoidz.tunetable.data.settings.LibrarySort
import com.darkvoidz.tunetable.data.settings.LibraryViewType
import androidx.compose.runtime.setValue
import com.darkvoidz.tunetable.ui.AppUi
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons
import com.darkvoidz.tunetable.ui.components.LIBRARY_GRID_SPACING
import com.darkvoidz.tunetable.ui.components.MessageState
import com.darkvoidz.tunetable.ui.components.PAGE_GUTTER
import com.darkvoidz.tunetable.ui.components.PullToRefresh
import com.darkvoidz.tunetable.ui.components.SHELF_CARD_WIDTH
import com.darkvoidz.tunetable.ui.components.libraryGrid
import com.darkvoidz.tunetable.ui.components.librarySkeleton

/**
 * The signed-in library: the saved collections, as shelves of cards.
 *
 * Deliberately only the collections. This page used to end with two runs of
 * track rows — "Liked Music" and "Songs" — which are two overlapping answers
 * to the same question and read as one list that couldn't make up its mind: a
 * track that stopped being liked didn't leave the page, it moved down it, into
 * a section most people had taken for more of the same. Liked Music is a
 * playlist, and it is reached the way every other playlist here is, by opening
 * its card.
 *
 * The liked list is still fetched — it is what the rest of the app reads a
 * track's rating off (see MainViewModel's `likeStatuses`); it just isn't a
 * second place to browse it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    signedIn: Boolean,
    state: UiState<LibraryPage>,
    listState: LazyListState,
    onShelfItemClick: (ShelfItem) -> Unit,
    onShelfItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    /**
     * A shelf's "Show all" — every shelf's row here stops at five cards (see
     * [LibraryGridShelf]), so this is the only way to reach whatever didn't
     * fit.
     */
    onShowAll: (HomeShelf) -> Unit,
    /**
     * The way in to Replay at the head of the page — the row of Replay cards,
     * their placeholders while the history is read, or nothing at all.
     */
    replay: @Composable () -> Unit,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    pullState: PullToRefreshState,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues,
    /**
     * The device's folders — downloads, local files, the remote libraries this
     * build supports — drawn as a list under the Replay cards. Built by the
     * app, since which of those exist is the platform's business.
     */
    links: List<LibraryLink>,
    /**
     * The "On device" shelf under that list: the releases kept on this device
     * whole. Left off the page entirely while there are none.
     */
    deviceItems: List<ShelfItem>,
    /** The big "Library" heading; the desktop's pages carry none. */
    showTitle: Boolean = true,
) {
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    val viewType by AppUi.host.libraryViewType.collectAsStateWithLifecycle()
    var filter by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val shelves = (state as? UiState.Success)?.data?.shelves.orEmpty()
    // The chips: each kind of thing saved that there is any of, and what's
    // kept on this device. Subscriptions are artists too, so they share a chip.
    val filters = buildList {
        add(LibraryFilter(PLAYLISTS, stringResource(Res.string.playlists)))
        if (shelves.any { it.title == ALBUMS }) add(LibraryFilter(ALBUMS, stringResource(Res.string.albums)))
        if (shelves.any { it.title == ARTISTS || it.title == SUBSCRIPTIONS }) {
            add(LibraryFilter(ARTISTS, stringResource(Res.string.artists)))
        }
        shelves.filter { it.title !in KNOWN_SHELVES }.forEach { add(LibraryFilter(it.title, it.title)) }
        if (deviceItems.isNotEmpty()) add(LibraryFilter(ON_DEVICE, stringResource(Res.string.downloaded)))
    }
    PullToRefresh(
        refreshing = refreshing,
        onRefresh = onRefresh,
        state = pullState,
        modifier = modifier,
    ) {
        val panoramaHeader = LocalPanorama.current.headerShown
        val lettered = LocalPanorama.current.on && viewType == LibraryViewType.LIST &&
            librarySort == LibrarySort.TITLE_ASC
        var letterGrid by remember { androidx.compose.runtime.mutableStateOf(false) }
        // Where each letter's square sits from the start of the A–Z stretch, and
        // that stretch's length; filled in as the list is laid out.
        // Plain fields, not state: the list builder writes them and only a tap reads them.
        val letters = remember { LetterIndex() }
        val letterScope = androidx.compose.runtime.rememberCoroutineScope()
        Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = contentPadding,
        ) {
            // Panorama has the page's name up top already, huge.
            if (showTitle && !panoramaHeader) {
                item {
                    Text(
                        text = stringResource(Res.string.library),
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 8.dp),
                    )
                }
            }
            item(key = "replay") { replay() }
            if (links.isNotEmpty()) {
                item(key = "links") { LibraryShortcutTiles(links = links, onClick = onShelfItemClick) }
            }
            item(key = "filters") {
                LibraryFilterChips(filters = filters, selected = filter, onSelect = { filter = it })
            }
            item(key = "sortbar") {
                LibrarySortBar(
                    sort = librarySort,
                    onSort = AppUi.host::setLibrarySort,
                    view = viewType,
                    onView = AppUi.host::setLibraryViewType,
                )
            }
            val showCreate = filter == null || filter == PLAYLISTS
            if (!signedIn) {
                if (showCreate) libraryCreateEntries(viewType, onNewPlaylist, onImportSpotifyPlaylist)
                item {
                    MessageState(
                        message = stringResource(Res.string.library_sign_in_description),
                        actionLabel = stringResource(Res.string.sign_in),
                        onAction = onSignIn,
                    )
                }
                return@LazyColumn
            }
            when (state) {
                is UiState.Loading -> librarySkeleton()
                is UiState.Error -> item {
                    MessageState(state.message, actionLabel = stringResource(Res.string.retry), onAction = onRetry)
                }
                is UiState.Success -> {
                    fun shelf(title: String) = shelves.firstOrNull { it.title == title }?.items.orEmpty()
                    val playlists = shelves.firstOrNull { it.title == PLAYLISTS }
                        ?.pinnedFirst(pinnedPlaylists)?.items.orEmpty()
                    val chosen: List<ShelfItem> = when (filter) {
                        null -> playlists + shelf(ALBUMS) + shelf(ARTISTS) + shelf(SUBSCRIPTIONS) +
                            shelves.filter { it.title !in KNOWN_SHELVES }.flatMap { it.items } + deviceItems
                        PLAYLISTS -> playlists
                        ALBUMS -> shelf(ALBUMS)
                        ARTISTS -> shelf(ARTISTS) + shelf(SUBSCRIPTIONS)
                        ON_DEVICE -> deviceItems
                        else -> shelf(filter!!)
                    }
                    // One entry per thing: an artist can be both followed and in the
                    // songs' artists, and a release both saved and kept on the device.
                    val items = HomeShelf("", chosen.distinctBy { it.browseId ?: it.videoId ?: it.title })
                        .sortedForLibrary(librarySort).items
                    if (showCreate) libraryCreateEntries(viewType, onNewPlaylist, onImportSpotifyPlaylist)
                    if (viewType == LibraryViewType.GRID) {
                        val rows = items.chunked(LIBRARY_COLLECTION_COLUMNS)
                        items(rows.size, key = { "grid:" + (rows[it].first().browseId ?: rows[it].first().title) + it }) { r ->
                            Row(
                                modifier = Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
                            ) {
                                rows[r].forEach { item ->
                                    ShelfCard(
                                        item = item,
                                        onClick = { onShelfItemClick(item) },
                                        onLongPress = { onShelfItemLongPress(item) },
                                        modifier = Modifier.weight(1f),
                                        isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                                    )
                                }
                                repeat(LIBRARY_COLLECTION_COLUMNS - rows[r].size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    } else if (lettered) {
                        // Panorama's A–Z list files the rows under letter squares; it
                        // is the last stretch of the list, so a letter's place is
                        // counted back from the end. Each square opens the grid.
                        val groups = items.groupBy { libraryLetter(it.title) }.toList()
                        val sectionSize = items.size + groups.size
                        var offset = 0
                        val starts = HashMap<Char, Int>()
                        groups.forEach { (letter, group) ->
                            starts[letter] = offset
                            offset += group.size + 1
                            item(key = "letter:$letter") {
                                LibraryLetterHeader(letter = letter, onClick = { letterGrid = true })
                            }
                            items(group.size, key = { "row:" + (group[it].browseId ?: group[it].title) + it }) { i ->
                                val item = group[i]
                                LibraryListRow(
                                    item = item,
                                    onClick = { onShelfItemClick(item) },
                                    onLongPress = { onShelfItemLongPress(item) },
                                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                                )
                            }
                        }
                        letters.starts = starts
                        letters.sectionSize = sectionSize
                    } else {
                        items(items.size, key = { "row:" + (items[it].browseId ?: items[it].title) + it }) { i ->
                            val item = items[i]
                            LibraryListRow(
                                item = item,
                                onClick = { onShelfItemClick(item) },
                                onLongPress = { onShelfItemLongPress(item) },
                                isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                            )
                        }
                    }
                }
            }
        }
        if (letterGrid && lettered) {
            LibraryLetterGrid(
                present = letters.starts.keys,
                onPick = { letter ->
                    letterGrid = false
                    val start = letters.starts[letter] ?: return@LibraryLetterGrid
                    val base = listState.layoutInfo.totalItemsCount - letters.sectionSize
                    letterScope.launch { listState.scrollToItem((base + start).coerceAtLeast(0)) }
                },
                onDismiss = { letterGrid = false },
            )
        }
        }
    }
}

/** Where each letter's square sits in the A–Z stretch at the end of the list. */
private class LetterIndex {
    var starts: Map<Char, Int> = emptyMap()
    var sectionSize: Int = 0
}

/** New playlist and Add from link, at the head of the collection, as rows or as cards. */
private fun androidx.compose.foundation.lazy.LazyListScope.libraryCreateEntries(
    viewType: LibraryViewType,
    onNewPlaylist: () -> Unit,
    onAddFromLink: (() -> Unit)?,
) {
    if (viewType == LibraryViewType.GRID) {
        item(key = "create") {
            Row(
                modifier = Modifier.padding(horizontal = PAGE_GUTTER).padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            ) {
                NewShelfCard(
                    icon = NewPlaylistIcon,
                    label = stringResource(Res.string.new_playlist),
                    subtitle = stringResource(Res.string.saved_to_youtube_music),
                    onClick = onNewPlaylist,
                    modifier = Modifier.weight(1f),
                )
                if (onAddFromLink != null) {
                    NewShelfCard(
                        icon = AddFromLinkIcon,
                        label = stringResource(Res.string.import_spotify),
                        subtitle = stringResource(Res.string.import_spotify_subtitle),
                        onClick = onAddFromLink,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                Spacer(Modifier.weight(1f))
            }
        }
    } else {
        item(key = "create:new") {
            LibraryActionRow(
                icon = NewPlaylistIcon,
                label = stringResource(Res.string.new_playlist),
                subtitle = stringResource(Res.string.saved_to_youtube_music),
                onClick = onNewPlaylist,
            )
        }
        if (onAddFromLink != null) {
            item(key = "create:link") {
                LibraryActionRow(
                    icon = AddFromLinkIcon,
                    label = stringResource(Res.string.import_spotify),
                    subtitle = stringResource(Res.string.import_spotify_subtitle),
                    onClick = onAddFromLink,
                )
            }
        }
    }
}

/** One of the Library's folder rows: the page [item] opens, behind [icon]. */
/** [logo], when set, is drawn in place of [icon] — a service's own mark. */
data class LibraryLink(val item: ShelfItem, val icon: ImageVector, val logo: DrawableResource? = null)

/**
 * The folders as a plain list — icon, name, chevron, hairlines between — the
 * way a music app's library has always opened, rather than as cards that all
 * look alike because none of them has artwork.
 */
@Composable
private fun LibraryLinkList(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    Column(Modifier.padding(top = 4.dp, bottom = 22.dp)) {
        links.forEachIndexed { index, link ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .clickable { onClick(link.item) }
                    .padding(horizontal = PAGE_GUTTER),
            ) {
                if (link.logo != null) {
                    // A mark, not a glyph: white on dark, black on light, with
                    // its cut-outs left clear.
                    Icon(
                        painter = painterResource(link.logo),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                } else {
                    Icon(
                        imageVector = link.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(LINK_ICON_SIZE),
                    )
                }
                Spacer(Modifier.width(LINK_ICON_GAP))
                Text(
                    text = link.item.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = TuneTableIcons.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .6f),
                    modifier = Modifier.size(20.dp),
                )
            }
            if (index < links.lastIndex) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = PAGE_GUTTER + LINK_ICON_SIZE + LINK_ICON_GAP),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
        }
    }
}

private val LINK_ICON_SIZE = 24.dp
private val LINK_ICON_GAP = 16.dp

/**
 * The one shelf on this page that can be written to: it leads with the tile
 * that creates a playlist, and holding a card gets rename and delete on top of
 * the queue actions every other shelf's menu offers.
 */
@Composable
private fun PlaylistShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onNewPlaylist: () -> Unit,
    onImportSpotifyPlaylist: (() -> Unit)? = null,
    onShowAll: () -> Unit,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val creationCards: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING)) {
            NewShelfCard(
                icon = TuneTableIcons.Plus,
                label = stringResource(Res.string.new_playlist),
                subtitle = stringResource(Res.string.saved_to_youtube_music),
                onClick = onNewPlaylist,
            )
            if (onImportSpotifyPlaylist != null) {
                // Any playlist link: Spotify's, matched song by song, or
                // YouTube Music's and YouTube's, opened or saved as they are.
                NewShelfCard(
                    icon = androidx.compose.material.icons.Icons.Rounded.Link,
                    label = stringResource(Res.string.import_spotify),
                    subtitle = stringResource(Res.string.import_spotify_subtitle),
                    onClick = onImportSpotifyPlaylist,
                )
            }
        }
    }

    val hasPlaylists = shelf.items.isNotEmpty()

    LibraryGridShelf(
        shelf = shelf,
        onItemClick = onItemClick,
        onItemLongPress = onItemLongPress,
        onShowAll = onShowAll,
        pinnedPlaylists = pinnedPlaylists,
        leadingCard = if (!hasPlaylists) creationCards else null,
        trailingCard = if (hasPlaylists) creationCards else null,
    )
}

/** A Library shelf's preview row never swipes past this many cards. */
private const val LIBRARY_ROW_MAX_ITEMS = 5

/**
 * A Library shelf: a sideways-scrolling row of [SHELF_CARD_WIDTH] cards, the
 * same as every other shelf, but stopped at [LIBRARY_ROW_MAX_ITEMS] rather
 * than left to run the shelf's whole length — with a "Show all" beside the
 * title whenever there's more than that, opening the rest as a
 * vertically-scrolling grid instead. See [LibraryGridPage].
 *
 * [leadingCard], if given, occupies the first slot and counts against that
 * cap — see [PlaylistShelf].
 */
@Composable
internal fun LibraryGridShelf(
    shelf: HomeShelf,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onShowAll: () -> Unit,
    leadingCard: (@Composable () -> Unit)? = null,
    trailingCard: (@Composable () -> Unit)? = null,
    pinnedPlaylists: List<String> = emptyList(),
) {
    val extraCount = (if (leadingCard != null) 1 else 0) + (if (trailingCard != null) 1 else 0)
    val visibleItems = shelf.items.take((LIBRARY_ROW_MAX_ITEMS - extraCount).coerceAtLeast(0))
    val cardKeys = remember(visibleItems) { shelfCardKeys(visibleItems) }
    Column(Modifier.padding(bottom = 26.dp)) {
        SectionHeader(
            title = shelf.title,
            subtitle = shelf.subtitle,
            onShowAll = onShowAll.takeIf { shelf.items.size + extraCount > LIBRARY_ROW_MAX_ITEMS },
        )
        ShelfRow(
            contentPadding = PaddingValues(horizontal = PAGE_GUTTER),
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            flingBehavior = ScrollableDefaults.flingBehavior(),
        ) {
            leadingCard?.let { card -> item(key = "leading") { card() } }
            items(visibleItems.size, key = { cardKeys[it] }) { index ->
                val item = visibleItems[index]
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
            trailingCard?.let { card -> item(key = "trailing") { card() } }
        }
    }
}

/**
 * One key per card in a shelf row, unique however the cards repeat. A lazy row
 * throws on a key it has seen twice, and two cards can share a browse id (a
 * shelf that lists one twice) or, with none, a title. Prefixed so no card's
 * key can be the row's "leading" or "trailing" card's.
 */
internal fun shelfCardKeys(items: List<ShelfItem>): List<String> {
    val seen = HashMap<String, Int>()
    return items.map { item ->
        val base = "card:" + (item.browseId ?: item.videoId ?: item.title)
        val count = (seen[base] ?: 0) + 1
        seen[base] = count
        if (count == 1) base else "$base#$count"
    }
}

/**
 * Everything a Library shelf's "Show all" opens onto — the same cards, at the
 * same [libraryGrid] width, run down the screen instead of stopping at one row.
 */
@Composable
fun LibraryGridPage(
    shelf: HomeShelf,
    gridState: LazyGridState,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onNewPlaylist: (() -> Unit)? = null,
    /** Add from link, beside New playlist — see [PlaylistShelf]. */
    onAddFromLink: (() -> Unit)? = null,
) {
    // Re-read live rather than trusting [shelf] to already be sorted: this page
    // is opened from a snapshot (see `AppRoute.LibraryShowAll`), and a
    // pin toggled from this page's own long-press menu must move the card
    // immediately rather than waiting for the row underneath to be revisited.
    val pinnedPlaylists by AppUi.host.pinnedPlaylists.collectAsStateWithLifecycle()
    val librarySort by AppUi.host.librarySort.collectAsStateWithLifecycle()
    // Pinning wins over the default order, but an explicit sort is a stronger,
    // more deliberate signal than a pin and is left to reorder the whole grid,
    // pinned cards included.
    val sortedShelf = shelf.pinnedFirst(pinnedPlaylists).sortedForLibrary(librarySort)
    BoxWithConstraints(modifier.fillMaxSize()) {
        val grid = libraryGrid(maxWidth - PAGE_GUTTER * 2)
        LazyVerticalGrid(
            columns = GridCells.Fixed(grid.columns),
            state = gridState,
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(LIBRARY_GRID_SPACING),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
        ) {
            if (onNewPlaylist != null) {
                item(key = "leading") {
                    NewShelfCard(
                        icon = TuneTableIcons.Plus,
                        label = stringResource(Res.string.new_playlist),
                        subtitle = stringResource(Res.string.saved_to_youtube_music),
                        onClick = onNewPlaylist,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            if (onAddFromLink != null) {
                item(key = "add-from-link") {
                    NewShelfCard(
                        icon = androidx.compose.material.icons.Icons.Rounded.Link,
                        label = stringResource(Res.string.import_spotify),
                        subtitle = stringResource(Res.string.import_spotify_subtitle),
                        onClick = onAddFromLink,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            items(sortedShelf.items, key = { it.browseId ?: it.title }) { item ->
                ShelfCard(
                    item = item,
                    onClick = { onItemClick(item) },
                    onLongPress = { onItemLongPress(item) },
                    modifier = Modifier.fillMaxWidth(),
                    isPinned = item.browseId != null && item.browseId in pinnedPlaylists,
                )
            }
        }
    }
}

/**
 * Moves whichever of this shelf's cards are in [pinned] to the front, in the
 * order they were pinned, leaving everything else in its existing order behind
 * them.
 *
 * A no-op on any shelf that isn't Playlists: [pinned] only ever holds playlist
 * browse ids, so an album or artist shelf never has a card that matches.
 */
private fun HomeShelf.pinnedFirst(pinned: List<String>): HomeShelf {
    if (pinned.isEmpty()) return this
    val byId = items.filter { it.browseId != null }.associateBy { it.browseId }
    val pinnedItems = pinned.mapNotNull { byId[it] }
    if (pinnedItems.isEmpty()) return this
    val pinnedSet = pinnedItems.toSet()
    return copy(items = pinnedItems + items.filter { it !in pinnedSet })
}

/**
 * A card's title is all a Library shelf carries, so [LibrarySort.DEFAULT] is
 * the only option that isn't alphabetical — everything else sorts on it.
 */
private fun HomeShelf.sortedForLibrary(sort: LibrarySort): HomeShelf = when (sort) {
    LibrarySort.DEFAULT -> this
    LibrarySort.TITLE_ASC -> copy(items = items.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title }))
    LibrarySort.TITLE_DESC -> copy(
        items = items.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title }),
    )
}

/** The library feed whose cards are the account's own — see [PlaylistShelf]. */
private const val PLAYLISTS = YtMusicRepository.PLAYLISTS_SHELF
private const val ALBUMS = "Albums"
private const val ARTISTS = "Artists"
private const val SUBSCRIPTIONS = "Subscriptions"
private const val ON_DEVICE = "local:on-device"
private val KNOWN_SHELVES = setOf(PLAYLISTS, ALBUMS, ARTISTS, SUBSCRIPTIONS)
