package com.darkvoidz.tunetable.ui.minimal

import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Shuffle
import com.darkvoidz.tunetable.ui.theme.rememberMinimalVisit
import com.darkvoidz.tunetable.ui.theme.LocalMinimalVisit
import com.darkvoidz.tunetable.ui.theme.minimalEntrance
import com.darkvoidz.tunetable.ui.theme.LocalPanorama
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.material.icons.rounded.Pause
import androidx.activity.compose.BackHandler
import kotlinx.coroutines.launch
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import com.darkvoidz.tunetable.sharedui.resources.mixes_yours
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.border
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
enum class MinimalPage { START, MUSIC, LIBRARY, RADIO, AWAY }

/** What the start screen can hand over to the regular app. */
enum class MinimalJump { RADIO, SEARCH, REPLAY, SETTINGS, HISTORY, VISUALISER }

private val INSET = 24.dp

@Composable
fun MinimalLayer(
    /** A release page or a route is on screen, over whatever page this is. */
    covered: Boolean,
    /** Home is the tab underneath: nothing regular is open over it. */
    homeTab: Boolean,
    homeState: UiState<List<HomeShelf>>,
    libraryState: UiState<LibraryPage>,
    signedIn: Boolean,
    song: Song?,
    isPlaying: Boolean,
    onSignIn: () -> Unit,
    onRetryHome: () -> Unit,
    /** Asks for Home's next shelves; YouTube sends the feed a page at a time. */
    onLoadMoreHome: () -> Unit,
    /** Whether a pull on music is reloading Home. */
    refreshingHome: Boolean,
    /** A pull on music: asks YouTube for the whole feed again. */
    onRefreshHome: () -> Unit,
    onHomeItem: (ShelfItem, String) -> Unit,
    /** Your mixes, for radio. */
    mixesState: UiState<List<com.darkvoidz.tunetable.data.model.KeyedMix>>,
    /** Explore's moods and genres, as radio's other tabs. */
    exploreState: UiState<List<com.darkvoidz.tunetable.data.model.MoodGenreSection>>,
    /** Radio is on screen: loads the mixes and moods the first time. */
    onRadioShown: () -> Unit,
    /** Opens a mood or genre's page. */
    onOpenMood: (com.darkvoidz.tunetable.data.model.MoodGenre) -> Unit,
    /** Opens a mix as the playlist it is. */
    onOpenMix: (ShelfItem) -> Unit,
    onLibraryItem: (ShelfItem) -> Unit,
    /** Plays a playlist or album straight away, from its row's play circle. */
    onPlayItem: (ShelfItem) -> Unit,
    onItemLongPress: (ShelfItem) -> Unit,
    onOpenPlayer: () -> Unit,
    onPlayPause: () -> Unit,
    onJump: (MinimalJump) -> Unit,
    /** Drawn behind every page: the cover behind pages and the glow, when they're on. */
    backdrop: @Composable () -> Unit = {},
    /** How far through the song, 0..1, for the now-playing line's accent line. */
    progress: () -> Float = { -1f },
) {
    var page by rememberSaveable { mutableStateOf(MinimalPage.START) }
    // Back walks to the start screen, from any of Minimal's pages and from a
    // regular page opened off it; from the start screen it leaves the app as
    // it always has. A release page or route on top handles its own back.
    // The page a regular page was opened from, to come back to when it closes.
    var returnTo by rememberSaveable { mutableStateOf(MinimalPage.START) }
    // Kept here rather than on the start screen, so the recents panel is still
    // open on coming back from an album opened off it.
    val recentOpenState = rememberSaveable { mutableStateOf(false) }
    // And where it was scrolled to.
    val recentListState = androidx.compose.foundation.lazy.rememberLazyListState()
    // YouTube's recently-played shelf is nearly all songs, so the albums and
    // artists in the recent wall come from TuneTable's own play history:
    // this month's, or all time when the month has none yet. Refreshed when
    // the song changes, so a newly played album shows up.
    val localRecent by androidx.compose.runtime.produceState(emptyList<ShelfItem>(), song?.videoId) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val stats = com.darkvoidz.tunetable.data.stats.ListeningStats
                var summary = stats.summary(com.darkvoidz.tunetable.data.stats.ReplayPeriod.THIS_MONTH)
                if (summary.albums.isEmpty() && summary.artists.isEmpty()) {
                    summary = stats.summary(com.darkvoidz.tunetable.data.stats.ReplayPeriod.ALL_TIME)
                }
                fun List<com.darkvoidz.tunetable.data.stats.RankedEntry>.items() =
                    filter { it.browseId != null && it.artworkUrl != null }.take(12).map {
                        ShelfItem(title = it.title, subtitle = it.subtitle.orEmpty(), thumbnailUrl = it.artworkUrl, videoId = null, browseId = it.browseId)
                    }
                summary.albums.items() + summary.artists.items()
            }.getOrDefault(emptyList())
        }
    }
    val startPins by com.darkvoidz.tunetable.data.settings.AppSettings.startPins.collectAsStateWithLifecycle()
    // New albums and singles, those by artists you play first. Fetched once a visit.
    val newReleases by androidx.compose.runtime.produceState(emptyList<ShelfItem>(), signedIn) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching {
                val all = com.darkvoidz.tunetable.data.YtMusicRepository.homeSupplement("FEmusic_new_releases")
                    .getOrNull().orEmpty().flatMap { it.items }
                    .filter { it.thumbnailUrl != null && it.browseId != null }
                    .distinctBy { it.browseId }
                val played = com.darkvoidz.tunetable.data.stats.ListeningStats
                    .summary(com.darkvoidz.tunetable.data.stats.ReplayPeriod.ALL_TIME)
                    .artists.map { it.title.lowercase() }.toSet()
                val yours = all.filter { item -> played.any { it.isNotBlank() && item.subtitle.lowercase().contains(it) } }
                (yours + all).distinctBy { it.browseId }.take(6)
            }.getOrDefault(emptyList())
        }
    }
    BackHandler(enabled = !covered && page != MinimalPage.START) { page = MinimalPage.START }
    // A regular page opened off the start screen (radio, search, replay,
    // settings, history) leaves Minimal's pages aside. Once it's closed, or
    // back takes the app to Home, return to the start screen rather than
    // showing the page underneath, which is the Panorama Home.
    val backAtHome = !covered && homeTab
    androidx.compose.runtime.LaunchedEffect(backAtHome) {
        if (backAtHome && page == MinimalPage.AWAY) page = returnTo
    }
    // Minimal's pages fade and slide away when a regular page opens over them,
    // and back when it closes; each return plays the pages' entrances again.
    val visible = !covered && page != MinimalPage.AWAY
    val visit = rememberMinimalVisit(visible)
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(280)) + slideInHorizontally(tween(320)) { -it / 10 },
        exit = fadeOut(tween(200)) + slideOutHorizontally(tween(220)) { -it / 10 },
    ) {
    androidx.compose.runtime.CompositionLocalProvider(LocalMinimalVisit provides visit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        backdrop()
        androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxSize()) {
        val sharedScope = this
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                // The other words fade while the tapped one grows into the
                // page's title; the page's own rows then come in under it.
                fadeIn(tween(260, 140)).togetherWith(fadeOut(tween(160)))
            },
            label = "minimal page",
            modifier = Modifier.fillMaxSize(),
        ) { shown ->
            androidx.compose.runtime.CompositionLocalProvider(
                LocalMinimalShared provides sharedScope,
                LocalMinimalPageScope provides this,
            ) {
            when (shown) {
                MinimalPage.MUSIC -> MinimalMusic(homeState, signedIn, onSignIn, onRetryHome, onLoadMoreHome, refreshingHome, onRefreshHome, onHomeItem, onPlayItem, onItemLongPress)
                MinimalPage.LIBRARY -> MinimalLibrary(libraryState, signedIn, onSignIn, onLibraryItem, onPlayItem, onItemLongPress) {
                    returnTo = MinimalPage.LIBRARY
                    page = MinimalPage.AWAY
                    onJump(it)
                }
                MinimalPage.RADIO -> MinimalRadio(
                    mixesState, exploreState, signedIn, onSignIn, onRadioShown, onOpenMix, onPlayItem, onItemLongPress,
                    onMood = { mood ->
                        returnTo = MinimalPage.RADIO
                        page = MinimalPage.AWAY
                        onOpenMood(mood)
                    },
                )
                else -> MinimalStart(
                    recentOpenState = recentOpenState,
                    recentListState = recentListState,
                    playing = song != null,
                    libraryCover = (libraryState as? UiState.Success)?.data?.shelves?.firstOrNull()?.items?.firstOrNull()?.thumbnailUrl,
                    recentTitle = (homeState as? UiState.Success)?.data?.firstOrNull()?.title,
                    recent = ((homeState as? UiState.Success)?.data?.firstOrNull()?.items.orEmpty() + localRecent)
                        .filter { it.thumbnailUrl != null }.distinctBy { it.browseId ?: it.videoId ?: it.thumbnailUrl },
                    onRecentItem = { item -> onHomeItem(item, (homeState as? UiState.Success)?.data?.firstOrNull()?.title.orEmpty()) },
                    onOpenPlayer = onOpenPlayer,
                    onMusic = { page = MinimalPage.MUSIC },
                    onLibrary = { page = MinimalPage.LIBRARY },
                    onJump = { jump ->
                        when (jump) {
                            // Radio is one of Minimal's own pages.
                            MinimalJump.RADIO -> page = MinimalPage.RADIO
                            else -> {
                                if (jump == MinimalJump.SEARCH) {
                                    returnTo = MinimalPage.START
                                    page = MinimalPage.AWAY
                                }
                                onJump(jump)
                            }
                        }
                    },
                    pins = startPins.map { ShelfItem(title = it.title, subtitle = it.subtitle, thumbnailUrl = it.thumbnailUrl, videoId = null, browseId = it.browseId) },
                    newItems = newReleases,
                    onItemLongPress = onItemLongPress,
                )
            }
            }
        }
        }
        MinimalNowPlayingLine(
            song = song,
            isPlaying = isPlaying,
            onClick = onOpenPlayer,
            onPlayPause = onPlayPause,
            modifier = Modifier.align(Alignment.BottomStart),
            progress = progress,
        )
    }
    }
    }
}

// ---- Start ----

@Composable
private fun MinimalStart(
    recentOpenState: androidx.compose.runtime.MutableState<Boolean>,
    recentListState: androidx.compose.foundation.lazy.LazyListState,
    playing: Boolean,
    libraryCover: String?,
    recentTitle: String?,
    recent: List<ShelfItem>,
    onRecentItem: (ShelfItem) -> Unit,
    onOpenPlayer: () -> Unit,
    onMusic: () -> Unit,
    onLibrary: () -> Unit,
    onJump: (MinimalJump) -> Unit,
    pins: List<ShelfItem> = emptyList(),
    newItems: List<ShelfItem> = emptyList(),
    onItemLongPress: (ShelfItem) -> Unit = {},
) {
    // Swipe sideways on the start screen: pins, what you played last, and what's new.
    var recentOpen by recentOpenState
    BackHandler(enabled = recentOpen) { recentOpen = false }
    val swipe = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
    // The start screen steps aside to the right as the panel comes in from the
    // left, and slides back in as the panel leaves, both ways animated.
    val pushed by androidx.compose.animation.core.animateFloatAsState(
        if (recentOpen) 1f else 0f,
        tween(360, easing = FastOutSlowInEasing),
        label = "start pushed",
    )
    val pushedAway = Modifier.graphicsLayer {
        translationX = pushed * size.width * 0.45f
        alpha = 1f - pushed
    }
    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(recent.isNotEmpty() || pins.isNotEmpty()) {
                if (recent.isEmpty() && pins.isEmpty()) return@pointerInput
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (kotlin.math.abs(dragged) > swipe) recentOpen = true },
                ) { _, amount -> dragged += amount }
            },
    ) {
    // What you played last, a column of covers peeking in at the left edge.
    if (recent.isNotEmpty()) {
        Column(
            Modifier
                .align(Alignment.TopStart)
                .then(pushedAway)
                .statusBarsPadding()
                .padding(top = 132.dp)
                .offset(x = (-18).dp)
                .minimalEntrance(0),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            (pins + recent).distinctBy { it.browseId ?: it.videoId ?: it.thumbnailUrl }.take(9).forEach { item ->
                Box(Modifier.clickable { recentOpen = true }) { Cover(item.thumbnailUrl, 46.dp) }
            }
        }
    }
    Column(
        Modifier
            .fillMaxSize()
            .then(pushedAway)
            .statusBarsPadding()
            .padding(start = if (recent.isNotEmpty()) 34.dp else INSET - 6.dp, top = 56.dp, bottom = 120.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        // Beside the words, as on the Zune: a play circle by music while
        // something plays (tap it for the player), and a tiny cover by library.
        StartWord(
            stringResource(R.string.minimal_music),
            modifier = Modifier.minimalEntrance(0),
            mark = { if (playing) PlayCircle(22.dp, onClick = onOpenPlayer) },
            shared = true,
            onClick = onMusic,
        )
        StartWord(
            stringResource(R.string.library),
            modifier = Modifier.minimalEntrance(1),
            mark = { if (libraryCover != null) Cover(libraryCover, 22.dp) },
            shared = true,
            onClick = onLibrary,
        )
        StartWord(stringResource(R.string.radio), modifier = Modifier.minimalEntrance(2), shared = true, onClick = { onJump(MinimalJump.RADIO) })
        StartWord(stringResource(R.string.search), modifier = Modifier.minimalEntrance(3), onClick = { onJump(MinimalJump.SEARCH) })
        StartWord(stringResource(R.string.visualiser), modifier = Modifier.minimalEntrance(4), onClick = { onJump(MinimalJump.VISUALISER) })
        Spacer(Modifier.height(18.dp))
        StartWord(stringResource(R.string.replay), dim = true, size = 34.sp, modifier = Modifier.minimalEntrance(5)) { onJump(MinimalJump.REPLAY) }
        StartWord(stringResource(R.string.settings), dim = true, size = 34.sp, modifier = Modifier.minimalEntrance(6)) { onJump(MinimalJump.SETTINGS) }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = recentOpen,
        enter = androidx.compose.animation.slideInHorizontally(tween(360, easing = FastOutSlowInEasing)) { -it } + fadeIn(tween(240)),
        exit = androidx.compose.animation.slideOutHorizontally(tween(360, easing = FastOutSlowInEasing)) { -it } + fadeOut(tween(300, 60)),
    ) {
        MinimalRecentWall(
            pins = pins,
            recent = recent,
            newItems = newItems,
            onOpen = onRecentItem,
            onLongPress = onItemLongPress,
            onClose = { recentOpen = false },
            listState = recentListState,
        )
    }
    }
}

/**
 * Slid in from the left of the start screen, as on the old players: what you
 * pinned, what you played last, and what's new, each under its big light
 * heading, two covers across with the third column left empty. A song plays;
 * an album, playlist or artist opens; a long press brings up its menu (pin
 * or unpin there).
 */
@Composable
private fun MinimalRecentWall(
    pins: List<ShelfItem>,
    recent: List<ShelfItem>,
    newItems: List<ShelfItem>,
    onOpen: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
    onClose: () -> Unit,
    listState: androidx.compose.foundation.lazy.LazyListState,
) {
    val swipe = with(androidx.compose.ui.platform.LocalDensity.current) { 56.dp.toPx() }
    // Recents keep their songs, albums and artists apart, each under a small label.
    val artists = recent.filter { it.browseId?.startsWith("UC") == true }
    val songs = recent.filter { it.videoId != null && it.browseId == null }
    val albums = recent.filter { it !in artists && it !in songs }
    // "recents" huge over the whole panel, like the other pages' titles; under it
    // pins, songs, albums, artists and new, each under a medium light title.
    val groups = listOf(
        stringResource(R.string.minimal_pins) to pins,
        stringResource(R.string.songs) to songs,
        stringResource(R.string.albums) to albums,
        stringResource(R.string.artists) to artists,
        stringResource(R.string.minimal_new) to newItems,
    ).filter { it.second.isNotEmpty() }
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .pointerInput(Unit) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (kotlin.math.abs(dragged) > swipe) onClose() },
                ) { _, amount -> dragged += amount }
            },
    ) {
        androidx.compose.foundation.lazy.LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(bottom = 130.dp),
        ) {
            item(key = "page-title") { Box(Modifier.minimalEntrance(0)) { PageTitle(stringResource(R.string.minimal_recents)) } }
            var step = 1
            groups.forEachIndexed { at, (name, list) ->
                val titleStep = step++
                item(key = "title:$name") {
                    Text(
                        name.lowercase(),
                        fontSize = 40.sp,
                        lineHeight = 44.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-0.5).sp,
                        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        modifier = Modifier
                            .padding(start = INSET - 2.dp, top = if (at == 0) 4.dp else 30.dp, bottom = 8.dp)
                            .minimalEntrance(titleStep),
                    )
                }
                list.chunked(2).forEachIndexed { row, pair ->
                    val entrance = step++
                    item(key = "row:$name:$row") {
                        Row(
                            Modifier.padding(start = INSET, bottom = 2.dp).minimalEntrance(entrance),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            // Two covers across, almost touching, with no names;
                            // the rest of the width stays empty.
                            pair.forEach { item ->
                                AsyncImage(
                                    model = item.thumbnailUrl?.artworkAt(360),
                                    contentDescription = item.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                                        .itemClicks(onClick = { onOpen(item) }, onLongPress = { onLongPress(item) }),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                            Spacer(Modifier.weight(0.9f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StartWord(
    text: String,
    dim: Boolean = false,
    size: TextUnit = 54.sp,
    mark: @Composable () -> Unit = {},
    modifier: Modifier = Modifier,
    /** The word grows into its page's title when tapped (music, library, radio). */
    shared: Boolean = false,
    onClick: () -> Unit,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(36.dp), contentAlignment = Alignment.CenterStart) { mark() }
        BigWord(text, dim, size, shared, onClick)
    }
}

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
private val LocalMinimalShared = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.animation.SharedTransitionScope?> { null }
private val LocalMinimalPageScope = androidx.compose.runtime.staticCompositionLocalOf<androidx.compose.animation.AnimatedVisibilityScope?> { null }

/**
 * Ties a start word to its page's title: tapped, the word grows and flies up
 * into the title running off the top, and shrinks back down on the way back.
 * Does nothing outside Minimal's own pages.
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.minimalSharedWord(word: String): Modifier {
    val shared = LocalMinimalShared.current ?: return this
    val scope = LocalMinimalPageScope.current ?: return this
    return with(shared) {
        this@minimalSharedWord.sharedBounds(
            rememberSharedContentState("minimal-word:${word.lowercase()}"),
            scope,
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(200)),
            boundsTransform = { _, _ -> tween(420, easing = FastOutSlowInEasing) },
            resizeMode = androidx.compose.animation.SharedTransitionScope.ResizeMode.scaleToBounds(),
        )
    }
}

/** The Zune's play circle: a thin ring with a small play mark in it. */
@Composable
private fun PlayCircle(
    size: Dp,
    onClick: (() -> Unit)? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector = Icons.Rounded.PlayArrow,
) {
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        Modifier
            .size(size)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .border(1.6.dp, ink, androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = ink, modifier = Modifier.size(size * 0.62f))
    }
}

@Composable
private fun BigWord(text: String, dim: Boolean = false, size: TextUnit = 54.sp, shared: Boolean = false, onClick: () -> Unit) {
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
            .padding(end = 32.dp, top = 2.dp, bottom = 2.dp)
            .then(if (shared) Modifier.minimalSharedWord(text) else Modifier),
    )
}

// ---- Music ----

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun MinimalMusic(
    state: UiState<List<HomeShelf>>,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    refreshing: Boolean,
    onRefresh: () -> Unit,
    onItem: (ShelfItem, String) -> Unit,
    onPlay: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
) {
    // Pull down to reload: no spinner, just a thin line in the accent colour
    // along the top while the new feed comes in, then the shelves swap at once.
    androidx.compose.material3.pulltorefresh.PullToRefreshBox(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
        indicator = {
            if (refreshing) {
                androidx.compose.material3.LinearProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(2.dp),
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = androidx.compose.ui.graphics.Color.Transparent,
                )
            }
        },
    ) {
        MinimalMusicList(state, signedIn, onSignIn, onRetry, onLoadMore, onItem, onPlay, onLongPress)
    }
}

@Composable
private fun MinimalMusicList(
    state: UiState<List<HomeShelf>>,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onItem: (ShelfItem, String) -> Unit,
    onPlay: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
) {
    val shelves = (state as? UiState.Success)?.data.orEmpty().filter { it.items.isNotEmpty() }
    // The tab on, kept by its shelf's name: a pull to refresh can reorder the
    // shelves or drop one, and the tab should stay put when its shelf is still there.
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val index = shelves.indexOfFirst { it.title == chosen }.takeIf { it >= 0 } ?: 0
    val shift = rememberMinimalTabShift(index)
    val shelf = shelves.getOrNull(index)
    val more by androidx.compose.runtime.rememberUpdatedState(onLoadMore)
    // Home arrives a page of shelves at a time. Each shelf is a tab, so the
    // next page is asked for while the last few tabs are on, or scrolled to.
    androidx.compose.runtime.LaunchedEffect(index, shelves.size) {
        if (shelves.isNotEmpty() && index >= shelves.size - 3) more()
    }
    val tabsScroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(tabsScroll) {
        androidx.compose.runtime.snapshotFlow { tabsScroll.maxValue > 0 && tabsScroll.value >= tabsScroll.maxValue - 120 }
            .collect { atEnd -> if (atEnd) more() }
    }
    LazyColumn(
        Modifier
            .fillMaxSize()
            // Swipe sideways for the next or previous shelf.
            .minimalTabSwipe(shelves.size, index) { chosen = shelves[it].title },
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item { PageTitle(stringResource(R.string.minimal_music)) }
        if (!signedIn) item { TextAction(stringResource(R.string.sign_in_youtube_music), onSignIn) }
        when {
            state is UiState.Error -> item {
                Quiet(state.message)
                TextAction(stringResource(R.string.retry), onRetry)
            }
            shelf == null -> item { Quiet("…") }
            else -> {
                item {
                    MinimalTabRow(shelves.map { it.title }, index, tabsScroll) { chosen = shelves[it].title }
                }
                item { Spacer(Modifier.height(10.dp)) }
                itemsIndexed(shelf.items, key = { at, _ -> "${shelf.title}:$at" }) { at, item ->
                    PlayRow(
                        item,
                        modifier = Modifier.minimalEntrance(at).minimalTabShift(shift),
                        onOpen = { onItem(item, shelf.title) },
                        // A song plays from its own row; a mix, album, playlist or
                        // artist plays straight away from the circle.
                        onPlay = if (item.videoId != null) ({ onItem(item, shelf.title) }) else ({ onPlay(item) }),
                        onLongPress = { onLongPress(item) },
                    )
                }
            }
        }
    }
}

/**
 * A page's row of tabs. When the tab changes, by a tap or a swipe on the list,
 * the row slides along so the chosen tab sits at its start, as the Zune's did.
 */
@Composable
private fun MinimalTabRow(
    labels: List<String>,
    selected: Int,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(),
    onSelect: (Int) -> Unit,
) {
    val starts = remember { mutableStateMapOf<Int, Int>() }
    val motion = LocalPanorama.current.motion
    androidx.compose.runtime.LaunchedEffect(selected, starts[selected]) {
        val x = starts[selected] ?: return@LaunchedEffect
        if (motion) kotlinx.coroutines.withContext(com.darkvoidz.tunetable.ui.theme.MinimalFullSpeed) { scroll.animateScrollTo(x, tween(380, easing = FastOutSlowInEasing)) } else scroll.scrollTo(x)
    }
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(scroll)
            .padding(horizontal = INSET, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        labels.forEachIndexed { at, label ->
            Box(Modifier.onPlaced { starts[at] = it.positionInParent().x.toInt() }) {
                TabWord(label, on = at == selected) { onSelect(at) }
            }
        }
        // Room after the last tab, so even it can slide to the start.
        Spacer(Modifier.width(300.dp))
    }
}

/** A tab in small bold capitals: white when on, grey when not. */
@Composable
private fun TabWord(label: String, on: Boolean, onClick: () -> Unit) {
    Text(
        label.uppercase(),
        fontSize = 15.sp,
        letterSpacing = 0.5.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
        maxLines = 1,
        color = if (on) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.36f),
        modifier = Modifier.clickable(onClick = onClick).padding(vertical = 4.dp),
    )
}

// ---- Radio ----

/**
 * Radio as one of Minimal's own pages, in the library's style: the mixes
 * YouTube makes for this account, each with a play circle that starts it
 * straight away and a name that opens it.
 */
@Composable
private fun MinimalRadio(
    mixes: UiState<List<com.darkvoidz.tunetable.data.model.KeyedMix>>,
    explore: UiState<List<com.darkvoidz.tunetable.data.model.MoodGenreSection>>,
    signedIn: Boolean,
    onSignIn: () -> Unit,
    onShown: () -> Unit,
    onOpen: (ShelfItem) -> Unit,
    onPlay: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
    onMood: (com.darkvoidz.tunetable.data.model.MoodGenre) -> Unit,
) {
    androidx.compose.runtime.LaunchedEffect(Unit) { onShown() }
    // Tabs: your mixes first (signed in), then each of Explore's sections
    // (moods & moments, genres…), in the order YouTube sends them.
    val mixesTitle = org.jetbrains.compose.resources.stringResource(
        com.darkvoidz.tunetable.sharedui.resources.Res.string.mixes_yours,
    )
    val sections = (explore as? UiState.Success)?.data.orEmpty().filter { it.items.isNotEmpty() }
    val tabs = (if (signedIn) listOf(mixesTitle) else emptyList()) + sections.map { it.title }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    val index = tabs.indexOf(chosen).takeIf { it >= 0 } ?: 0
    val shift = rememberMinimalTabShift(index)
    val tab = tabs.getOrNull(index)
    LazyColumn(
        Modifier
            .fillMaxSize()
            .minimalTabSwipe(tabs.size, index) { chosen = tabs[it] },
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item { PageTitle(stringResource(R.string.radio)) }
        if (!signedIn) item { TextAction(stringResource(R.string.sign_in_youtube_music), onSignIn) }
        if (tabs.size > 1) item {
            MinimalTabRow(tabs, index) { chosen = tabs[it] }
        }
        item { Spacer(Modifier.height(10.dp)) }
        if (signedIn && tab == mixesTitle) {
            when (mixes) {
                is UiState.Loading -> item { Quiet("…") }
                is UiState.Error -> item { Quiet(mixes.message) }
                is UiState.Success -> {
                    if (mixes.data.isEmpty()) item { Quiet("—") }
                    itemsIndexed(mixes.data, key = { at, _ -> "mixes:$at" }) { at, mix ->
                        PlayRow(
                            mix.item,
                            onOpen = { onOpen(mix.item) },
                            onPlay = { onPlay(mix.item) },
                            onLongPress = { onLongPress(mix.item) },
                            modifier = Modifier.minimalEntrance(at).minimalTabShift(shift),
                        )
                    }
                }
            }
        } else {
            val section = sections.firstOrNull { it.title == tab }
            when {
                section != null -> itemsIndexed(section.items, key = { at, _ -> "${section.title}:$at" }) { at, mood ->
                    // A mood or genre opens its page of playlists; nothing to play in one go.
                    TextRow(
                        title = mood.title,
                        subtitle = "",
                        onClick = { onMood(mood) },
                        onLongPress = {},
                        modifier = Modifier.minimalEntrance(at).minimalTabShift(shift),
                    )
                }
                explore is UiState.Error -> item { Quiet(explore.message) }
                else -> item { Quiet("…") }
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
    onPlay: (ShelfItem) -> Unit,
    onLongPress: (ShelfItem) -> Unit,
    onJump: (MinimalJump) -> Unit,
) {
    var word by rememberSaveable { mutableIntStateOf(0) }
    val shift = rememberMinimalTabShift(word)
    val folders = com.darkvoidz.tunetable.ui.screens.libraryLinks().map { it.item }
    val page = (state as? UiState.Success)?.data
    val likedTitle = stringResource(R.string.auto_liked)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var jumpOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = jumpOpen) { jumpOpen = false }
    // Albums and artists run a to z, grouped under a small letter square;
    // where the groups start in the list, for the letter grid to jump to.
    val currentWord = LibraryWord.entries[word]
    val lettered = currentWord == LibraryWord.ALBUMS || currentWord == LibraryWord.ARTISTS
    val pinnedIds by com.darkvoidz.tunetable.data.settings.AppSettings.pinnedPlaylists.collectAsStateWithLifecycle()
    val shelfItems = page?.shelves?.firstOrNull { it.title.equals(shelfTitleFor(currentWord), ignoreCase = true) }?.items.orEmpty()
    // Pinned playlists first, in the order they were pinned, as in the other layouts.
    val rawList = if (currentWord == LibraryWord.PLAYLISTS && pinnedIds.isNotEmpty()) {
        val byId = shelfItems.filter { it.browseId != null }.associateBy { it.browseId }
        val first = pinnedIds.mapNotNull { byId[it] }
        first + shelfItems.filter { it !in first }
    } else {
        shelfItems
    }
    val groups = if (lettered && rawList.size >= MIN_LETTERED) letterGroups(rawList) else emptyList()
    // Rows above the list: title, folders, history, the gap, the tab words.
    val listStart = 4 + folders.size
    val letterIndex = remember(groups, listStart) {
        var at = listStart
        groups.associate { (letter, items) -> letter to at.also { at += 1 + items.size } }
    }
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        Modifier
            .fillMaxSize()
            // Swipe sideways for the next or previous tab, as on music and radio.
            .then(if (signedIn) Modifier.minimalTabSwipe(LibraryWord.entries.size, word) { word = it } else Modifier),
        state = listState,
        contentPadding = PaddingValues(bottom = 120.dp),
    ) {
        item { PageTitle(stringResource(R.string.library)) }
        // The folders on this phone, and history: plain words with a small line icon.
        itemsIndexed(folders) { at, folder ->
            Box(Modifier.minimalEntrance(at)) {
                IconRow(folderIcon(folder.browseId), folder.title) { onItem(folder) }
            }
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
            MinimalTabRow(labels, word) { word = it }
        }
        when {
            page == null && state is UiState.Error -> item { Quiet(state.message) }
            page == null -> item { Quiet("…") }
            LibraryWord.entries[word] == LibraryWord.LIKED -> {
                item {
                    val liked = ShelfItem(likedTitle, page.likedSongs.size.takeIf { it > 0 }?.toString().orEmpty(), null, null, "VLLM")
                    PlayRow(liked, modifier = Modifier.minimalEntrance(0).minimalTabShift(shift), onOpen = { onItem(liked) }, onPlay = { onPlay(liked) }, onLongPress = {})
                }
            }
            groups.isNotEmpty() -> {
                var entrance = 0
                groups.forEach { (letter, items) ->
                    val tileStep = entrance++
                    item(key = "$word:letter:$letter") {
                        LetterTile(letter, Modifier.minimalEntrance(tileStep).minimalTabShift(shift)) { jumpOpen = true }
                    }
                    items.forEachIndexed { at, item ->
                        val step = entrance++
                        item(key = "$word:$letter:$at") {
                            PlayRow(
                                item,
                                modifier = Modifier.minimalEntrance(step).minimalTabShift(shift),
                                onOpen = { onItem(item) },
                                onPlay = { onPlay(item) },
                                onLongPress = { onLongPress(item) },
                            )
                        }
                    }
                }
            }
            else -> {
                val list = rawList
                if (list.isEmpty()) item { Quiet("—") }
                itemsIndexed(list, key = { at, _ -> "$word:$at" }) { at, item ->
                    PlayRow(
                        item,
                        modifier = Modifier.minimalEntrance(at).minimalTabShift(shift),
                        onOpen = { onItem(item) },
                        onPlay = { onPlay(item) },
                        onLongPress = { onLongPress(item) },
                        pinned = currentWord == LibraryWord.PLAYLISTS && item.browseId != null && item.browseId in pinnedIds,
                    )
                }
            }
        }
    }
    androidx.compose.animation.AnimatedVisibility(
        visible = jumpOpen,
        enter = fadeIn(tween(180)) + androidx.compose.animation.scaleIn(tween(240), initialScale = 1.08f),
        exit = fadeOut(tween(160)) + androidx.compose.animation.scaleOut(tween(200), targetScale = 1.08f),
    ) {
        LetterGrid(
            available = letterIndex.keys,
            onPick = { letter ->
                jumpOpen = false
                letterIndex[letter]?.let { scope.launch { listState.scrollToItem(it) } }
            },
            onClose = { jumpOpen = false },
        )
    }
    }
}

/** Below this many, a list is short enough to scroll; no letters. */
private const val MIN_LETTERED = 12

private const val LETTERS = "#abcdefghijklmnopqrstuvwxyz"

/** Sorts [items] a to z by title and groups them by first letter; anything else goes under #. */
internal fun letterGroups(items: List<ShelfItem>): List<Pair<Char, List<ShelfItem>>> {
    fun key(item: ShelfItem): Char {
        val c = item.title.trim().removePrefix("The ").removePrefix("the ").firstOrNull()?.lowercaseChar() ?: '#'
        return if (c in 'a'..'z') c else '#'
    }
    return items.sortedBy { it.title.trim().removePrefix("The ").removePrefix("the ").lowercase() }
        .groupBy(::key)
        .toList()
        .sortedBy { LETTERS.indexOf(it.first) }
}

/** The small letter square that starts a group; tap it for every letter. */
@Composable
private fun LetterTile(letter: Char, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        modifier
            .padding(start = INSET, top = 14.dp, bottom = 6.dp)
            .size(44.dp)
            .border(2.dp, ink, androidx.compose.ui.graphics.RectangleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            letter.toString(),
            fontSize = 20.sp,
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            color = ink,
            modifier = Modifier.padding(start = 6.dp, bottom = 1.dp),
        )
    }
}

/** Every letter as a square; those with nothing under them dimmed. */
@Composable
private fun LetterGrid(available: Set<Char>, onPick: (Char) -> Unit, onClose: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.94f))
            .clickable(interactionSource = null, indication = null, onClick = onClose),
    ) {
        Column(
            Modifier.statusBarsPadding().padding(start = INSET, top = 40.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LETTERS.chunked(4).forEachIndexed { row, chunk ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    chunk.forEachIndexed { col, letter ->
                        val on = letter in available
                        Box(
                            Modifier
                                .minimalEntrance(row + col)
                                .size(64.dp)
                                .border(2.dp, if (on) ink else ink.copy(alpha = 0.18f), androidx.compose.ui.graphics.RectangleShape)
                                .then(if (on) Modifier.clickable { onPick(letter) } else Modifier),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Text(
                                letter.toString(),
                                fontSize = 26.sp,
                                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                                color = if (on) ink else ink.copy(alpha = 0.25f),
                                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                            )
                        }
                    }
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
private fun PageTitle(text: String) = MinimalPageTitle(
    text,
    Modifier.padding(bottom = 12.dp),
    topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding(),
)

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
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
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

/**
 * A library row as the Zune drew one: a play circle that plays it straight
 * away, then the name in bold capitals with its count small and grey under it.
 */
@Composable
private fun PlayRow(
    item: ShelfItem,
    onOpen: () -> Unit,
    onPlay: (() -> Unit)?,
    onLongPress: () -> Unit,
    modifier: Modifier = Modifier,
    /** Pinned to the top of library: a small pin by its line under the name. */
    pinned: Boolean = false,
    /** The song playing now: its name in the accent colour. */
    highlight: Boolean = false,
    /** The song this row is, when it is one: for the AI tag, matched on all its artists. */
    song: Song? = null,
) {
    // Hide AI music: an "AI" tag ahead of the line under the name, as the
    // other layouts' rows wear it; a song row is left out altogether with
    // "Hide in your own music too".
    val aiTagged = if (song != null) {
        com.darkvoidz.tunetable.ui.components.rememberAiTagged(song)
    } else {
        com.darkvoidz.tunetable.ui.components.rememberAiTagged(item)
    }
    val hideAi by com.darkvoidz.tunetable.data.ai.AiMusic.hideInOwnMusic.collectAsStateWithLifecycle()
    if (song != null && aiTagged && hideAi) return
    Row(
        modifier
            .fillMaxWidth()
            .itemClicks(onOpen, onLongPress)
            .padding(horizontal = INSET, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onPlay != null) {
            PlayCircle(28.dp, onClick = onPlay)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                item.title.uppercase(),
                fontSize = 17.sp,
                lineHeight = 20.sp,
                letterSpacing = 0.3.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                color = if (highlight) com.darkvoidz.tunetable.ui.theme.Accent.Start else MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (item.subtitle.isNotBlank() || pinned || aiTagged) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (aiTagged) {
                        com.darkvoidz.tunetable.ui.components.AiTag(
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        )
                        Spacer(Modifier.width(6.dp))
                    }
                    if (pinned) {
                        Icon(
                            com.darkvoidz.tunetable.ui.icons.TuneTableIcons.Pin,
                            contentDescription = stringResource(R.string.pinned),
                            tint = com.darkvoidz.tunetable.ui.theme.Accent.Start,
                            modifier = Modifier.size(12.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        (if (pinned && item.subtitle.isBlank()) stringResource(R.string.pinned) else item.subtitle).uppercase(),
                        fontSize = 11.sp,
                        letterSpacing = 0.6.sp,
                        fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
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

// ---- Artist ----

/**
 * An artist's page in Minimal, laid out like library: the name huge and cut
 * off at the top, play, shuffle and subscribe as plain words with a small
 * line icon, then tab words — songs, each of the page's shelves, about — over
 * rows with a play circle that plays straight away and a name that opens.
 */
@Composable
internal fun MinimalArtistPage(
    page: com.darkvoidz.tunetable.data.model.DetailPage,
    songs: List<com.darkvoidz.tunetable.data.model.Song>,
    currentSong: com.darkvoidz.tunetable.data.model.Song?,
    isPlaying: Boolean,
    onBack: (() -> Unit)?,
    onMenu: (() -> Unit)?,
    onSongClick: (List<com.darkvoidz.tunetable.data.model.Song>, Int) -> Unit,
    onSongLongPress: (com.darkvoidz.tunetable.data.model.Song) -> Unit,
    onPlay: () -> Unit,
    onTogglePause: () -> Unit,
    onShuffle: () -> Unit,
    onToggleSubscription: (() -> Unit)?,
    onItem: (ShelfItem) -> Unit,
    onPlayItem: ((ShelfItem) -> Unit)?,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val coverBehindOn by com.darkvoidz.tunetable.data.settings.AppSettings.panoramaCoverBehind.collectAsStateWithLifecycle()
    val glowOn by com.darkvoidz.tunetable.data.settings.AppSettings.minimalGlow.collectAsStateWithLifecycle()
    val ink = MaterialTheme.colorScheme.onBackground
    val shelves = page.sections.filter { it.items.isNotEmpty() }
    val about = page.description?.takeIf { it.isNotBlank() }
    val labels = buildList {
        add(stringResource(R.string.songs))
        shelves.forEach { add(it.title) }
        if (about != null) add(stringResource(R.string.minimal_about))
    }
    var tab by rememberSaveable(page.browseId) { mutableIntStateOf(0) }
    val selected = tab.coerceIn(0, labels.lastIndex)
    val shift = rememberMinimalTabShift(selected)
    val playingHere = currentSong != null && (
        currentSong.playbackSourceId == page.browseId || songs.any { it.videoId == currentSong.videoId }
        )
    LazyColumn(
        modifier
            .fillMaxSize()
            .background(if (coverBehindOn || glowOn) Color.Transparent else MaterialTheme.colorScheme.background)
            .minimalTabSwipe(labels.size, selected) { tab = it },
        contentPadding = PaddingValues(bottom = bottomPadding + 24.dp),
    ) {
        item(key = "title") { Box(Modifier.minimalEntrance(0)) { PageTitle(page.title) } }
        // Back, the listeners and ⋯ on one line under the name, as on an album.
        item(key = "line") {
            Row(
                Modifier
                    .minimalEntrance(1)
                    .padding(start = INSET - 12.dp, end = 4.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    androidx.compose.material3.IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back), tint = ink)
                    }
                } else {
                    Spacer(Modifier.width(12.dp))
                }
                Text(
                    (page.monthlyListenerCount ?: page.subscriberCountText ?: page.subtitle).uppercase(),
                    fontSize = 13.sp,
                    letterSpacing = 0.6.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    color = ink.copy(alpha = 0.5f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                if (onMenu != null) {
                    androidx.compose.material3.IconButton(onClick = onMenu) {
                        Icon(Icons.Rounded.MoreHoriz, contentDescription = stringResource(R.string.more), tint = ink)
                    }
                }
            }
        }
        // The artist's photo, with play, shuffle and subscribe beside it as
        // plain words, the way an album's page shows its cover.
        item(key = "photo") {
            val subscription = page.subscription
            Row(
                Modifier
                    .minimalEntrance(2)
                    .padding(horizontal = INSET, vertical = 6.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.size(120.dp).background(ink.copy(alpha = 0.08f))) {
                    AsyncImage(
                        model = page.thumbnailUrl.artworkAt(480),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                }
                Spacer(Modifier.width(18.dp))
                Column {
                    if (songs.isNotEmpty()) {
                        ArtistWord(
                            if (playingHere && isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            stringResource(if (playingHere && isPlaying) R.string.pause else R.string.play),
                            MaterialTheme.colorScheme.primary,
                        ) { if (playingHere) onTogglePause() else onPlay() }
                        ArtistWord(Icons.Rounded.Shuffle, stringResource(R.string.shuffle), ink, onShuffle)
                    }
                    if (subscription != null && onToggleSubscription != null) {
                        ArtistWord(
                            if (subscription.subscribed) Icons.Rounded.Check else Icons.Rounded.Add,
                            stringResource(if (subscription.subscribed) R.string.unsubscribe else R.string.subscribe),
                            ink.copy(alpha = 0.5f),
                            onToggleSubscription,
                        )
                    }
                }
            }
        }
        item(key = "gap") { Spacer(Modifier.height(18.dp)) }
        item(key = "tabs") { MinimalTabRow(labels, selected) { tab = it } }
        val shelf = shelves.getOrNull(selected - 1)
        when {
            selected == 0 && songs.isEmpty() -> item(key = "songs-empty") {
                Quiet(if (page.songs is UiState.Error) (page.songs as UiState.Error).message else if (page.songs is UiState.Loading) "…" else "—")
            }
            selected == 0 -> itemsIndexed(songs, key = { at, s -> "song:$at:${s.videoId}" }) { at, song ->
                val row = ShelfItem(song.title, song.albumName?.takeIf { it.isNotBlank() } ?: song.artist, song.thumbnailUrl, song.videoId, null)
                PlayRow(
                    row,
                    modifier = Modifier.minimalEntrance(at).minimalTabShift(shift),
                    onOpen = { onSongClick(songs, at) },
                    onPlay = { onSongClick(songs, at) },
                    onLongPress = { onSongLongPress(song) },
                    highlight = currentSong?.videoId == song.videoId,
                    song = song,
                )
            }
            shelf != null -> itemsIndexed(shelf.items, key = { at, _ -> "shelf:$selected:$at" }) { at, item ->
                PlayRow(
                    item,
                    modifier = Modifier.minimalEntrance(at).minimalTabShift(shift),
                    onOpen = { onItem(item) },
                    // A video has nothing to open: tapping it plays it, as its circle does.
                    onPlay = if (item.browseId != null && onPlayItem != null) {
                        { onPlayItem(item) }
                    } else {
                        { onItem(item) }
                    },
                    onLongPress = { onItemLongPress?.invoke(item) },
                )
            }
            about != null -> item(key = "about") {
                Text(
                    about,
                    fontSize = 16.sp,
                    lineHeight = 24.sp,
                    fontWeight = FontWeight.Light,
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    color = ink.copy(alpha = 0.85f),
                    modifier = Modifier
                        .minimalEntrance(0)
                        .minimalTabShift(shift)
                        .padding(horizontal = INSET, vertical = 8.dp),
                )
            }
        }
    }
}

/** One of an artist's words beside the photo: a small icon and the word. */
@Composable
private fun ArtistWord(icon: ImageVector, text: String, color: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .clickable(onClick = onClick)
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(10.dp))
        Text(
            text.lowercase(),
            fontSize = 19.sp,
            fontWeight = FontWeight.Light,
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            color = color,
            maxLines = 1,
        )
    }
}

// ---- Now playing line ----

/**
 * Minimal's mini player: the cover, "now playing" and the song, with a play
 * and pause circle at the end. It slides up when a song starts and away when
 * the queue ends. Shared by Minimal's own pages and the regular pages under it.
 */
@Composable
fun MinimalNowPlayingLine(
    song: Song?,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
    modifier: Modifier = Modifier,
    /** How far through the song, 0..1, for the thin accent line along its top; below 0 for none. */
    progress: () -> Float = { -1f },
) {
    // Keeps the last song while the line slides away.
    var shown by remember { mutableStateOf(song) }
    if (song != null) shown = song
    androidx.compose.animation.AnimatedVisibility(
        visible = song != null,
        enter = androidx.compose.animation.slideInVertically(tween(320)) { it } + fadeIn(tween(260)),
        exit = androidx.compose.animation.slideOutVertically(tween(240)) { it } + fadeOut(tween(200)),
        modifier = modifier,
    ) {
        shown?.let {
            Box {
                MinimalNowPlayingRow(it, isPlaying, onClick, onPlayPause)
                val accent = MaterialTheme.colorScheme.primary
                androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(2.dp).align(Alignment.TopStart)) {
                    val p = progress()
                    if (p >= 0f) drawRect(accent, size = size.copy(width = size.width * p.coerceIn(0f, 1f)))
                }
            }
        }
    }
}

@Composable
private fun MinimalNowPlayingRow(
    song: Song,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onPlayPause: () -> Unit,
) {
    Row(
        Modifier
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
            // The song crossfades when it changes.
            AnimatedContent(
                targetState = "${song.title} · ${song.artist}",
                transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(180)) },
                label = "minimal now playing",
            ) { line ->
                Text(
                    line,
                    fontSize = 15.sp,
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        PlayCircle(
            34.dp,
            onClick = onPlayPause,
            icon = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
        )
    }
}

/**
 * A Minimal page's name, as the Zune set it: huge, light and cut off by the
 * top of the screen, so only its lower part shows. Shared with release pages.
 */
@Composable
fun MinimalPageTitle(
    text: String,
    modifier: Modifier = Modifier,
    /** The status bar's height: the strip sits under it, and the letters are cut off at its edge. */
    topInset: androidx.compose.ui.unit.Dp = 0.dp,
) {
    // Only the lower part of the letters shows: the word sits on a baseline
    // just above the bottom of a short strip, and the strip's top edge cuts
    // the letters off, the way the old players ran a heading off the screen.
    // A name wider than the screen drifts across after a pause, then comes round again.
    val still by com.darkvoidz.tunetable.data.settings.AppSettings.reduceAnimation.collectAsStateWithLifecycle()
    androidx.compose.ui.layout.Layout(
        content = {
            Text(
                text = text.lowercase(),
                style = TextStyle(
                    fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
                    fontSize = 128.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-3).sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier
                    .then(
                        if (still) {
                            Modifier
                        } else {
                            Modifier.basicMarquee(
                                iterations = Int.MAX_VALUE,
                                initialDelayMillis = 1_800,
                                repeatDelayMillis = 1_800,
                                spacing = androidx.compose.foundation.MarqueeSpacing(64.dp),
                                velocity = 40.dp,
                            )
                        },
                    )
                    .padding(start = 14.dp)
                    .minimalSharedWord(text),
            )
        },
        // The strip starts under the status bar, so the cut-off letters end
        // at its edge instead of running up behind the clock and icons.
        modifier = modifier
            .padding(top = topInset)
            .fillMaxWidth()
            .height(MINIMAL_TITLE_SHOWN)
            .clipToBounds(),
    ) { measurables, constraints ->
        val word = measurables.first().measure(androidx.compose.ui.unit.Constraints(maxWidth = constraints.maxWidth))
        val baseline = word[androidx.compose.ui.layout.FirstBaseline]
            .takeIf { it != androidx.compose.ui.layout.AlignmentLine.Unspecified } ?: word.height
        layout(constraints.maxWidth, constraints.maxHeight) {
            word.place(
                x = 0,
                y = constraints.maxHeight - MINIMAL_TITLE_BASELINE_GAP.roundToPx() - baseline,
            )
        }
    }
}

/** How much of the cut-off title shows; the letters' tops are cut off above it. */
private val MINIMAL_TITLE_SHOWN = 50.dp

/** Room under the title's baseline, so letters sit just above the strip's foot. */
private val MINIMAL_TITLE_BASELINE_GAP = 6.dp


/**
 * How far a page's rows sit to one side while a new tab slides in: from the
 * right for the next tab, from the left for the one before, settling at 0.
 */
@Composable
private fun rememberMinimalTabShift(selected: Int): androidx.compose.runtime.State<Float> {
    val last = androidx.compose.runtime.remember { intArrayOf(selected) }
    val motion = com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.motion
    val shift = androidx.compose.runtime.remember(selected) {
        val from = if (!motion || selected == last[0]) 0f else if (selected > last[0]) 1f else -1f
        last[0] = selected
        androidx.compose.animation.core.Animatable(from)
    }
    androidx.compose.runtime.LaunchedEffect(shift) {
        kotlinx.coroutines.withContext(com.darkvoidz.tunetable.ui.theme.MinimalFullSpeed) { shift.animateTo(0f, tween(360, easing = FastOutSlowInEasing)) }
    }
    return shift.asState()
}

private fun Modifier.minimalTabShift(shift: androidx.compose.runtime.State<Float>): Modifier = graphicsLayer {
    val s = shift.value
    translationX = s * size.width * 0.35f
    alpha = 1f - kotlin.math.abs(s) * 0.9f
}

/** Swipe sideways on a page for its next or previous tab. */
private fun Modifier.minimalTabSwipe(count: Int, index: Int, onSelect: (Int) -> Unit): Modifier =
    pointerInput(count, index) {
        var travel = 0f
        val needed = 72.dp.toPx()
        detectHorizontalDragGestures(
            onDragStart = { travel = 0f },
            onHorizontalDrag = { _, amount -> travel += amount },
            onDragEnd = {
                val next = when {
                    travel < -needed -> index + 1
                    travel > needed -> index - 1
                    else -> index
                }
                if (next != index && next in 0 until count) onSelect(next)
            },
        )
    }

