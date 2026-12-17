package com.darkvoidz.tunetable.ui.minimal

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.LibraryPage
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.model.UiState
import com.darkvoidz.tunetable.data.model.artworkAt

// The Minimal layout's own pages: a start screen of big words, then music
// (Home's shelves as text lists) and library (text lists with small covers).
// Everything else — release pages, search, radio, the player — is still
// Panorama's for now; Minimal is drawn over the page area only while one of
// its own pages is showing.

/** Which of Minimal's own pages is up, or AWAY when a regular page has been opened from the start screen. */
enum class MinimalPage { START, MUSIC, LIBRARY, AWAY }

/** What the start screen can hand over to the regular app. */
enum class MinimalJump { RADIO, SEARCH, REPLAY, SETTINGS, HISTORY }

private val INSET = 24.dp

@Composable
fun MinimalLayer(
    /** A release page or a route is on screen, over whatever page this is. */
    covered: Boolean,
    homeState: UiState<List<HomeShelf>>,
    libraryState: UiState<LibraryPage>,
    signedIn: Boolean,
    song: Song?,
    isPlaying: Boolean,
    onSignIn: () -> Unit,
    onRetryHome: () -> Unit,
    onHomeItem: (ShelfItem, String) -> Unit,
    onLibraryItem: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onOpenPlayer: () -> Unit,
    onJump: (MinimalJump) -> Unit,
) {
    var page by rememberSaveable { mutableStateOf(MinimalPage.START) }
    // Back walks to the start screen, from any of Minimal's pages and from a
    // regular page opened off it; from the start screen it leaves the app as
    // it always has. A release page or route on top handles its own back.
    BackHandler(enabled = !covered && page != MinimalPage.START) { page = MinimalPage.START }
    if (covered || page == MinimalPage.AWAY) return

    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState != MinimalPage.START
                (slideInHorizontally(tween(320)) { if (forward) it / 4 else -it / 4 } + fadeIn(tween(260, 60)))
                    .togetherWith(slideOutHorizontally(tween(220)) { if (forward) -it / 5 else it / 5 } + fadeOut(tween(180)))
            },
            label = "minimal page",
            modifier = Modifier.fillMaxSize(),
        ) { shown ->
            when (shown) {
                MinimalPage.MUSIC -> MinimalMusic(homeState, signedIn, onSignIn, onRetryHome, onHomeItem, onItemLongPress)
                MinimalPage.LIBRARY -> MinimalLibrary(libraryState, signedIn, onSignIn, onLibraryItem, onItemLongPress) {
                    page = MinimalPage.AWAY
                    onJump(it)
                }
                else -> MinimalStart(
                    onMusic = { page = MinimalPage.MUSIC },
                    onLibrary = { page = MinimalPage.LIBRARY },
                    onJump = { jump ->
                        if (jump == MinimalJump.RADIO || jump == MinimalJump.SEARCH) page = MinimalPage.AWAY
                        onJump(jump)
                    },
                )
            }
        }
        if (song != null) {
            MinimalNowPlayingLine(
                song = song,
                isPlaying = isPlaying,
                onClick = onOpenPlayer,
                modifier = Modifier.align(Alignment.BottomStart),
            )
        }
    }
}

// ---- Start ----

@Composable
private fun MinimalStart(
    onMusic: () -> Unit,
    onLibrary: () -> Unit,
    onJump: (MinimalJump) -> Unit,
) {
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(start = INSET, top = 56.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        BigWord(stringResource(R.string.minimal_music), onClick = onMusic)
        BigWord(stringResource(R.string.library), onClick = onLibrary)
        BigWord(stringResource(R.string.radio), onClick = { onJump(MinimalJump.RADIO) })
        BigWord(stringResource(R.string.search), onClick = { onJump(MinimalJump.SEARCH) })
        Spacer(Modifier.height(18.dp))
        BigWord(stringResource(R.string.replay), dim = true, size = 34.sp) { onJump(MinimalJump.REPLAY) }
        BigWord(stringResource(R.string.settings), dim = true, size = 34.sp) { onJump(MinimalJump.SETTINGS) }
    }
}

@Composable
private fun BigWord(text: String, dim: Boolean = false, size: TextUnit = 54.sp, onClick: () -> Unit) {
    Text(
        text = text.lowercase(),
        style = TextStyle(
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            fontSize = size,
            lineHeight = size * 1.12f,
            fontWeight = FontWeight.Light,
        ),
        color = if (dim) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.42f) else MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(end = 32.dp, top = 2.dp, bottom = 2.dp),
    )
}

// ---- Music ----

@Composable
private fun MinimalMusic(
    state: UiState<List<HomeShelf>>,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onItem: (ShelfItem, String) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
) {
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item { PageTitle(stringResource(R.string.minimal_music)) }
        if (!signedIn) item { TextAction(stringResource(R.string.sign_in_youtube_music), onSignIn) }
        when (state) {
            is UiState.Loading -> item { Quiet("…") }
            is UiState.Error -> item {
                Quiet(state.message)
                TextAction(stringResource(R.string.retry), onRetry)
            }
            is UiState.Success -> {
                val shelves = state.data.filter { it.items.isNotEmpty() }
                shelves.firstOrNull()?.let { first ->
                    item { SectionLabel(first.title) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = INSET),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(first.items.take(12)) { item ->
                                Cover(
                                    url = item.thumbnailUrl,
                                    size = 72.dp,
                                    modifier = Modifier.itemClicks({ onItem(item, first.title) }, { onLongPress(item) }),
                                )
                            }
                        }
                    }
                }
                shelves.drop(1).forEach { shelf ->
                    item { SectionLabel(shelf.title) }
                    items(shelf.items.take(6)) { item ->
                        TextRow(
                            title = item.title,
                            subtitle = item.subtitle,
                            onClick = { onItem(item, shelf.title) },
                            onLongPress = { onLongPress(item) },
                        )
                    }
                }
            }
        }
    }
}

// ---- Library ----

private enum class LibraryWord { PLAYLISTS, ALBUMS, ARTISTS, LIKED }

@Composable
private fun MinimalLibrary(
    state: UiState<LibraryPage>,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onItem: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
    onJump: (MinimalJump) -> Unit,
) {
    var word by rememberSaveable { mutableIntStateOf(0) }
    val folders = com.darkvoidz.tunetable.ui.screens.libraryLinks().map { it.item }
    val page = (state as? UiState.Success)?.data
    val likedTitle = stringResource(R.string.auto_liked)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item { PageTitle(stringResource(R.string.library)) }
        // The folders on this phone, and history: plain words with a small line icon.
        items(folders) { folder ->
            IconRow(folderIcon(folder.browseId), folder.title) { onItem(folder) }
        }
        item { IconRow(Icons.Rounded.History, stringResource(R.string.history)) { onJump(MinimalJump.HISTORY) } }
        item { Spacer(Modifier.height(18.dp)) }
        if (!signedIn) {
            item { TextAction(stringResource(R.string.sign_in_youtube_music), onSignIn) }
            return@LazyColumn
        }
        item {
            val labels = listOf(
                stringResource(R.string.playlists),
                stringResource(R.string.albums),
                stringResource(R.string.artists),
                stringResource(R.string.panorama_liked),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = INSET, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                labels.forEachIndexed { index, label ->
                    val on = index == word
                    Column(Modifier.clickable { word = index }) {
                        Text(
                            label.lowercase(),
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Light,
                            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                            color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.42f),
                        )
                        Box(
                            Modifier
                                .padding(top = 4.dp)
                                .height(2.dp)
                                .width(if (on) 22.dp else 0.dp)
                                .background(MaterialTheme.colorScheme.primary),
                        )
                    }
                }
            }
        }
        when {
            page == null && state is UiState.Error -> item { Quiet(state.message) }
            page == null -> item { Quiet("…") }
            LibraryWord.entries[word] == LibraryWord.LIKED -> {
                item {
                    TextRow(
                        title = likedTitle,
                        subtitle = page.likedSongs.size.takeIf { it > 0 }?.toString().orEmpty(),
                        onClick = { onItem(ShelfItem(likedTitle, "", null, null, "VLLM")) },
                        onLongPress = {},
                        accent = true,
                    )
                }
            }
            else -> {
                val wanted = shelfTitleFor(LibraryWord.entries[word])
                val shelf = page.shelves.firstOrNull { it.title.equals(wanted, ignoreCase = true) }
                val list = shelf?.items.orEmpty()
                if (list.isEmpty()) item { Quiet("—") }
                items(list) { item ->
                    TextRow(
                        title = item.title,
                        subtitle = item.subtitle,
                        coverUrl = item.thumbnailUrl,
                        onClick = { onItem(item) },
                        onLongPress = { onLongPress(item) },
                    )
                }
            }
        }
    }
}

/** The repository's own name for each library shelf; see YtMusicRepository.LIBRARY_FEEDS. */
private fun shelfTitleFor(word: LibraryWord): String = when (word) {
    LibraryWord.PLAYLISTS -> "Playlists"
    LibraryWord.ALBUMS -> "Albums"
    LibraryWord.ARTISTS -> "Artists"
    LibraryWord.LIKED -> ""
}

private fun folderIcon(browseId: String?): ImageVector =
    com.darkvoidz.tunetable.ui.screens.deviceFolderIcon(browseId.orEmpty())
        ?: if (browseId == "local:downloads") Icons.Rounded.Download else Icons.Rounded.Folder

// ---- Pieces ----

@Composable
private fun PageTitle(text: String) {
    Text(
        text = text.lowercase(),
        style = TextStyle(
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            fontSize = 44.sp,
            lineHeight = 50.sp,
            fontWeight = FontWeight.Light,
        ),
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
        modifier = Modifier
            .statusBarsPadding()
            .padding(start = INSET, top = 28.dp, bottom = 14.dp),
    )
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text.lowercase(),
        fontSize = 13.sp,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(start = INSET, end = INSET, top = 22.dp, bottom = 8.dp),
    )
}

@Composable
private fun Quiet(text: String) {
    Text(
        text = text,
        fontSize = 14.sp,
        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
        modifier = Modifier.padding(horizontal = INSET, vertical = 10.dp),
    )
}

@Composable
private fun TextAction(text: String, onClick: () -> Unit) {
    Text(
        text = text.lowercase(),
        fontSize = 17.sp,
        color = MaterialTheme.colorScheme.primary,
        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = INSET, vertical = 10.dp),
    )
}

@Composable
private fun IconRow(icon: ImageVector, title: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = INSET, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f), modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            title.lowercase(),
            fontSize = 19.sp,
            fontWeight = FontWeight.Light,
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun TextRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    coverUrl: String? = null,
    accent: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .itemClicks(onClick, onLongPress)
            .padding(horizontal = INSET, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (coverUrl != null) {
            Cover(coverUrl, 36.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                fontSize = 19.sp,
                lineHeight = 23.sp,
                fontWeight = FontWeight.Light,
                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                color = if (accent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun Cover(url: String?, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)),
    ) {
        AsyncImage(
            model = url.artworkAt(240),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
private fun Modifier.itemClicks(onClick: () -> Unit, onLongPress: () -> Unit): Modifier =
    combinedClickable(onClick = onClick, onLongClick = onLongPress)

// ---- Now playing line ----

@Composable
private fun MinimalNowPlayingLine(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onClick)
            .navigationBarsPadding()
            .padding(horizontal = INSET, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp)) {
            AsyncImage(
                model = song.artworkAt(240),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(R.string.now_playing).lowercase(),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.primary,
                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                modifier = Modifier.alpha(if (isPlaying) 1f else 0.6f),
            )
            Text(
                "${song.title} · ${song.artist}",
                fontSize = 15.sp,
                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
