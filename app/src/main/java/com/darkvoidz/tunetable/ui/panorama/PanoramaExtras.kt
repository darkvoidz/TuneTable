package com.darkvoidz.tunetable.ui.panorama

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.model.artworkAt
import com.darkvoidz.tunetable.ui.theme.PanoramaEase
import kotlinx.coroutines.delay
import androidx.lifecycle.repeatOnLifecycle
import java.text.DateFormat
import java.util.Date

/**
 * The playing song's cover, faint and wider than the screen, behind every page.
 * It sits a little further along for each main page and follows a swipe at a
 * fraction of its speed, so the pages read as lying in front of it. Still: it
 * only moves when the page changes or a finger drags.
 */
@Composable
fun PanoramaCoverBackdrop(
    song: Song?,
    page: Int,
    pages: Int,
    drag: PanoramaDragState,
    motion: Boolean,
    modifier: Modifier = Modifier,
) {
    val url = song?.thumbnailUrl ?: return
    val along by animateFloatAsState(
        targetValue = if (pages > 1) page / (pages - 1f) else 0f,
        animationSpec = if (motion) tween(700, easing = PanoramaEase) else tween(0),
        label = "coverBackdropAlong",
    )
    val background = MaterialTheme.colorScheme.background
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val extra = maxWidth * 0.45f
        val extraPx = with(LocalDensity.current) { extra.toPx() }
        AnimatedContent(
            targetState = url,
            transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(600)) },
            label = "coverBackdrop",
        ) { art ->
            AsyncImage(
                model = art.artworkAt(720),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .requiredWidth(maxWidth + extra)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = extraPx / 2f - along * extraPx + drag.offset * 0.12f
                        alpha = 0.32f
                    },
            )
        }
        // Settles into the page colour lower down, so lists stay easy to read.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to background.copy(alpha = 0.15f),
                        0.45f to background.copy(alpha = 0.7f),
                        1f to background.copy(alpha = 0.92f),
                    ),
                ),
        )
    }
}

/**
 * The playing song's name, enormous and faint, sliding slowly right to left
 * behind Home. Moved a step at a time, twenty times a second, rather than
 * every frame: at this speed nobody sees the difference, and it is a third of
 * the redraws.
 */
@Composable
fun PanoramaDriftingTitle(song: Song?, modifier: Modifier = Modifier) {
    song ?: return
    val ink = MaterialTheme.colorScheme.onBackground
    var x by remember(song.videoId) { mutableFloatStateOf(0f) }
    var textWidth by remember { mutableFloatStateOf(0f) }
    val step = with(LocalDensity.current) { 1.2.dp.toPx() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(song.videoId, lifecycle) {
        // Only while the app is on screen: in the background nothing is drawn,
        // so waking twenty times a second there would be battery for nothing.
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) {
                delay(50)
                x -= step
                if (textWidth > 0f && x < -textWidth) x = 0f
            }
        }
    }
    Box(modifier.fillMaxSize().clipToBounds()) {
        Column(
            Modifier
                .padding(top = 150.dp)
                .wrapContentWidth(Alignment.Start, unbounded = true)
                .onSizeChanged { textWidth = it.width.toFloat() * 0.5f }
                .graphicsLayer { translationX = x },
        ) {
            Text(
                (song.title + "   " + song.title).lowercase(),
                fontSize = 150.sp,
                lineHeight = 150.sp,
                fontWeight = FontWeight.W200,
                color = ink.copy(alpha = 0.06f),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                (song.artist + "   " + song.artist).lowercase(),
                fontSize = 110.sp,
                lineHeight = 110.sp,
                fontWeight = FontWeight.W200,
                color = ink.copy(alpha = 0.045f),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.offset(x = (-120).dp),
            )
        }
    }
}

/**
 * Every page's name, huge, over a dark veil: tap one to go straight there
 * instead of swiping through the rest. Opened by tapping the big word at the top.
 */
@Composable
fun PanoramaJumpList(
    words: List<String>,
    selected: Int,
    onPick: (Int) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    Box(
        Modifier
            .fillMaxSize()
            .background(Color(0xE6080510))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 22.dp, top = 56.dp),
        ) {
            words.forEachIndexed { index, word ->
                Text(
                    word.lowercase(),
                    fontSize = 52.sp,
                    lineHeight = 64.sp,
                    fontWeight = FontWeight.W200,
                    letterSpacing = (-1).sp,
                    color = Color.White.copy(alpha = if (index == selected) 1f else 0.6f),
                    maxLines = 1,
                    modifier = Modifier
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            onPick(index)
                        }
                        .padding(vertical = 2.dp),
                )
            }
        }
    }
}

/**
 * After a minute untouched while music plays: the cover fills the screen with
 * the time and the song's name in huge thin type. Any tap brings the app back.
 * The clock moves once a minute; nothing else does.
 */
@Composable
fun PanoramaIdleScreen(song: Song, progress: () -> Float, onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            val untilNextMinute = 60_000L - (System.currentTimeMillis() % 60_000L)
            delay(untilNextMinute)
            now = System.currentTimeMillis()
        }
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val time = remember(now) { android.text.format.DateFormat.getTimeFormat(context).format(Date(now)) }
    val date = remember(now) { DateFormat.getDateInstance(DateFormat.FULL).format(Date(now)) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        AsyncImage(
            model = song.thumbnailUrl.artworkAt(1080),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = 0.25f),
                        0.4f to Color.Black.copy(alpha = 0.05f),
                        0.8f to Color.Black.copy(alpha = 0.82f),
                    ),
                ),
        )
        Column(Modifier.statusBarsPadding().padding(start = 24.dp, top = 40.dp)) {
            Text(time, fontSize = 72.sp, lineHeight = 76.sp, fontWeight = FontWeight.W200, color = Color.White)
            Text(date.lowercase(), fontSize = 16.sp, fontWeight = FontWeight.W300, color = Color.White.copy(alpha = 0.75f))
        }
        Column(
            Modifier
                .align(Alignment.BottomStart)
                .navigationBarsPadding()
                .padding(start = 22.dp, end = 22.dp, bottom = 34.dp),
        ) {
            Text(
                song.title.lowercase(),
                fontSize = 64.sp,
                lineHeight = 62.sp,
                fontWeight = FontWeight.W200,
                letterSpacing = (-1.6).sp,
                color = Color.White,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Text(song.artist.lowercase(), fontSize = 18.sp, fontWeight = FontWeight.W300, color = Color.White.copy(alpha = 0.8f))
            Spacer(Modifier.height(18.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(Color.White.copy(alpha = 0.2f)),
            ) {
                Box(
                    Modifier
                        .fillMaxHeight()
                        .fillMaxWidth(progress().coerceIn(0f, 1f))
                        .background(Color.White),
                )
            }
        }
    }
}

/** How long without a touch, while playing, before [PanoramaIdleScreen] comes up. */
const val PANORAMA_IDLE_MS = 60_000L

/**
 * Home's shelves with Panorama's "top artists" row put in second: the artists
 * you play most, from the play counts kept on this phone, since YouTube's feed
 * sends no row of them. Read each time Home comes up ([active]), off the main
 * thread; left out under three artists, and outside Panorama ([on]).
 */
@androidx.compose.runtime.Composable
fun rememberPanoramaHomeState(
    state: com.darkvoidz.tunetable.data.model.UiState<List<com.darkvoidz.tunetable.data.model.HomeShelf>>,
    active: Boolean,
    on: Boolean,
): com.darkvoidz.tunetable.data.model.UiState<List<com.darkvoidz.tunetable.data.model.HomeShelf>> {
    val title = androidx.compose.ui.res.stringResource(com.darkvoidz.tunetable.R.string.top_artists)
    var artists by androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableStateOf<List<com.darkvoidz.tunetable.data.model.ShelfItem>>(emptyList())
    }
    androidx.compose.runtime.LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        artists = runCatching {
            com.darkvoidz.tunetable.data.stats.ListeningStats
                .summary(com.darkvoidz.tunetable.data.stats.ReplayPeriod.ALL_TIME).artists
        }.getOrDefault(emptyList())
            .filter { it.browseId != null }
            .take(PANORAMA_TOP_ARTISTS)
            .map {
                com.darkvoidz.tunetable.data.model.ShelfItem(
                    title = it.title,
                    subtitle = "",
                    thumbnailUrl = it.artworkUrl,
                    videoId = null,
                    browseId = it.browseId,
                )
            }
    }
    return androidx.compose.runtime.remember(state, on, artists, title) {
        val shelves = (state as? com.darkvoidz.tunetable.data.model.UiState.Success)?.data
        if (!on || artists.size < 3 || shelves == null) {
            state
        } else {
            val at = minOf(1, shelves.size)
            com.darkvoidz.tunetable.data.model.UiState.Success(
                shelves.take(at) + com.darkvoidz.tunetable.data.model.HomeShelf(title, artists) + shelves.drop(at),
            )
        }
    }
}

private const val PANORAMA_TOP_ARTISTS = 10
