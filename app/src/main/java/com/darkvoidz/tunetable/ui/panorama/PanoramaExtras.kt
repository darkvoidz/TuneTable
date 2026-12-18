package com.darkvoidz.tunetable.ui.panorama

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.res.stringResource
import com.darkvoidz.tunetable.R
import kotlinx.coroutines.launch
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.data.settings.AppSettings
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
    /** Drawn behind the player itself: the clip plays there rather than standing down. */
    inPlayer: Boolean = false,
    modifier: Modifier = Modifier,
) {
    song ?: return
    val url = song.thumbnailUrl ?: return
    val along by animateFloatAsState(
        targetValue = if (pages > 1) page / (pages - 1f) else 0f,
        animationSpec = if (motion) tween(700, easing = PanoramaEase) else tween(0),
        label = "coverBackdropAlong",
    )
    val background = MaterialTheme.colorScheme.background
    // The song's animated cover in place of the still one (Settings → Cover
    // behind pages → Play the animated cover). Stands down while the full
    // player is open, which plays the same clip, and on Battery saver.
    val animatedWanted by AppSettings.panoramaCoverBehindAnimated.collectAsStateWithLifecycle()
    val clip = animatedWanted && motion && (inPlayer || !PanoramaBackdropSignals.playerOpen) && !rememberPowerSaveMode()
    BoxWithConstraints(modifier.fillMaxSize().clipToBounds()) {
        val extra = maxWidth * 0.45f
        val extraPx = with(LocalDensity.current) { extra.toPx() }
        AnimatedContent(
            targetState = url,
            transitionSpec = { fadeIn(tween(600)) togetherWith fadeOut(tween(600)) },
            label = "coverBackdrop",
        ) { art ->
            // Once the clip is showing, the still under it steps aside rather
            // than doubling up: two faint layers would read twice as strong.
            var clipShowing by remember(art) { mutableStateOf(false) }
            AsyncImage(
                model = art.artworkAt(720),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .requiredWidth(maxWidth + extra)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = extraPx / 2f - along * extraPx + drag.offset * 0.12f
                        alpha = if (clipShowing) 0f else BACKDROP_ALPHA
                    },
            )
            if (clip && art == url) {
                com.darkvoidz.tunetable.ui.player.PanoramaCanvas(
                    song = song,
                    isPlaying = PanoramaBackdropSignals.musicPlaying,
                    motion = true,
                    nowPlaying = false,
                    onRenderedChanged = { clipShowing = it },
                    modifier = Modifier
                        .requiredWidth(maxWidth + extra)
                        .fillMaxHeight()
                        .graphicsLayer {
                            translationX = extraPx / 2f - along * extraPx + drag.offset * 0.12f
                            alpha = BACKDROP_ALPHA
                        },
                )
            } else if (clipShowing) {
                SideEffect { clipShowing = false }
            }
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

private const val BACKDROP_ALPHA = 0.32f

/** Battery saver, followed as it is switched on and off. */
@Composable
private fun rememberPowerSaveMode(): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    val power = remember(context) { context.getSystemService(android.content.Context.POWER_SERVICE) as android.os.PowerManager }
    var saving by remember(power) { mutableStateOf(power.isPowerSaveMode) }
    androidx.compose.runtime.DisposableEffect(context, power) {
        val receiver = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: android.content.Context, i: android.content.Intent) { saving = power.isPowerSaveMode }
        }
        androidx.core.content.ContextCompat.registerReceiver(
            context, receiver,
            android.content.IntentFilter(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED),
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        saving = power.isPowerSaveMode
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return saving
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
 * Every page's name, huge, over a dark veil: tap one to go straight there instead of swiping
 * through the rest. Opened by tapping the big word at the top. Under the pages: "you" (the
 * account, with its picture as a small square), then History and Settings, which Panorama keeps
 * off the top of its pages.
 *
 * Opening, the veil fades in and the words swing in one after another, hinged on their left edge
 * like a page turning, the Windows Phone way; the one you're on arrives first. Closing runs it
 * backwards before the list goes. [motion] off: it simply appears and goes.
 */
@Composable
fun PanoramaJumpList(
    words: List<String>,
    selected: Int,
    motion: Boolean,
    accountName: String?,
    accountPhoto: String?,
    onPick: (Int) -> Unit,
    onAccount: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    // Pages, then you, history, settings: one entrance each.
    val count = words.size + 3
    val veil = remember { androidx.compose.animation.core.Animatable(if (motion) 0f else 1f) }
    val items = remember { List(count) { androidx.compose.animation.core.Animatable(if (motion) 0f else 1f) } }
    // Who goes first: the page you're on, then the rest from the top.
    val order = remember(selected, count) { listOf(selected) + (0 until count).filter { it != selected } }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (!motion) return@LaunchedEffect
        launch { veil.animateTo(1f, tween(JUMP_VEIL_MS)) }
        order.forEachIndexed { step, index ->
            launch {
                delay(step * JUMP_STAGGER_MS)
                items[index].animateTo(1f, tween(JUMP_SWING_MS, easing = PanoramaEase))
            }
        }
    }
    // Every way out goes through here, so the list always leaves the way it came.
    fun close(then: () -> Unit) {
        if (closing) return
        closing = true
        if (!motion) { then(); return }
        scope.launch {
            val jobs = order.reversed().mapIndexed { step, index ->
                launch {
                    delay(step * JUMP_STAGGER_OUT_MS)
                    items[index].animateTo(0f, tween(JUMP_SWING_OUT_MS, easing = androidx.compose.animation.core.FastOutLinearInEasing))
                }
            }
            launch { veil.animateTo(0f, tween(JUMP_SWING_OUT_MS + count * JUMP_STAGGER_OUT_MS.toInt())) }
            jobs.forEach { it.join() }
            then()
        }
    }
    BackHandler { close(onDismiss) }
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = veil.value }
            .background(Color(0xF0080510))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close(onDismiss) },
    ) {
        Column(
            Modifier
                .statusBarsPadding()
                .padding(start = 22.dp, end = 22.dp, top = 40.dp),
        ) {
            Text(
                stringResource(R.string.panorama_go_to),
                fontSize = 13.sp,
                letterSpacing = 0.8.sp,
                color = Color.White.copy(alpha = 0.5f),
                modifier = Modifier.graphicsLayer { alpha = veil.value },
            )
            Spacer(Modifier.height(6.dp))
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
                        .jumpSwing { items[index].value }
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                            close { onPick(index) }
                        }
                        .padding(vertical = 2.dp),
                )
            }
            Box(
                Modifier
                    .padding(vertical = 18.dp)
                    .fillMaxWidth()
                    .height(1.dp)
                    .graphicsLayer { alpha = veil.value }
                    .background(Color.White.copy(alpha = 0.15f)),
            )
            // You: the account's picture as a small square, and its name.
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .jumpSwing { items[words.size].value }
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                        close(onAccount)
                    }
                    .padding(vertical = 4.dp),
            ) {
                Box(
                    Modifier
                        .size(40.dp)
                        .border(1.dp, Color.White.copy(alpha = 0.55f))
                        .background(Color.White.copy(alpha = 0.08f)),
                ) {
                    if (accountPhoto != null) {
                        AsyncImage(
                            model = accountPhoto,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        stringResource(R.string.panorama_you),
                        fontSize = 30.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.W200,
                        color = Color.White,
                    )
                    Text(
                        accountName?.takeIf { it.isNotBlank() } ?: stringResource(R.string.panorama_account),
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.6f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            JumpSmallWord(stringResource(R.string.history), { items[words.size + 1].value }) { close(onHistory) }
            JumpSmallWord(stringResource(R.string.settings), { items[words.size + 2].value }) { close(onSettings) }
        }
    }
}

@Composable
private fun JumpSmallWord(word: String, shown: () -> Float, onClick: () -> Unit) {
    Text(
        word.lowercase(),
        fontSize = 30.sp,
        lineHeight = 40.sp,
        fontWeight = FontWeight.W200,
        color = Color.White.copy(alpha = 0.75f),
        modifier = Modifier
            .jumpSwing(shown)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 2.dp),
    )
}

/**
 * One word of the jump list swinging in: hinged on its left edge, it turns from edge-on to flat
 * while sliding a little from the right and fading up. [shown] runs 0 → 1.
 */
private fun Modifier.jumpSwing(shown: () -> Float): Modifier = graphicsLayer {
    val p = shown()
    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
    rotationY = (1f - p) * -80f
    translationX = (1f - p) * 40.dp.toPx()
    alpha = p
    cameraDistance = 12f * density
}

private const val JUMP_VEIL_MS = 220
private const val JUMP_SWING_MS = 380
private const val JUMP_STAGGER_MS = 40L
private const val JUMP_SWING_OUT_MS = 180
private const val JUMP_STAGGER_OUT_MS = 18L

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
