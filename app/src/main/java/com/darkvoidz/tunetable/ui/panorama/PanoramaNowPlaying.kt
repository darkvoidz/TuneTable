package com.darkvoidz.tunetable.ui.panorama

import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.basicMarquee
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.data.settings.AppSettings
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.sharedui.resources.connect_playing_from
import com.darkvoidz.tunetable.sharedui.resources.connect_send_back
import com.darkvoidz.tunetable.sharedui.resources.connect_shared_queue
import com.darkvoidz.tunetable.sharedui.resources.Res as SharedRes
import com.darkvoidz.tunetable.sharedui.resources.open_lyrics
import com.darkvoidz.tunetable.sharedui.resources.up_next
import com.darkvoidz.tunetable.sharedui.resources.repeat_one
import com.darkvoidz.tunetable.sharedui.resources.repeat_all
import com.darkvoidz.tunetable.sharedui.resources.no_lyrics_for_track
import com.darkvoidz.tunetable.sharedui.resources.audio_output
import com.darkvoidz.tunetable.sharedui.resources.choose_lyrics_provider
import com.darkvoidz.tunetable.sharedui.resources.lyrics_by
import com.darkvoidz.tunetable.sharedui.resources.previously_played
import com.darkvoidz.tunetable.ui.player.PanoramaOutputState
import com.darkvoidz.tunetable.ui.player.rememberPanoramaOutput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import com.darkvoidz.tunetable.ui.glass.glassSurface
import com.darkvoidz.tunetable.data.lyrics.LyricLine
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.model.artworkAt
import com.darkvoidz.tunetable.data.model.PLAYER_ART_PX
import com.darkvoidz.tunetable.playback.PlaybackPosition
import com.darkvoidz.tunetable.ui.theme.PanoramaEase
import kotlin.math.abs

/** Everything the Panorama player shows and does, gathered so the screen reads on its own. */
class PanoramaPlayerModel(
    val song: Song,
    val isPlaying: Boolean,
    val isLoading: Boolean,
    val position: PlaybackPosition,
    val durationMs: Long,
    val queue: List<Song>,
    val queueIndex: Int,
    val hasPrevious: Boolean,
    val hasNext: Boolean,
    val liked: Boolean,
    val shuffle: Boolean,
    /** 0 off, 1 the whole queue, 2 this song. */
    val repeat: Int,
    val lyrics: List<LyricLine>?,
    val lyricsUnavailable: Boolean,
    /** Where the music is coming from — "your queue", an album, a playlist. */
    val source: String?,
    val motion: Boolean,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekFraction: (Float) -> Unit,
    val onSeek: (Long) -> Unit,
    val onToggleLike: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onJumpTo: (Int) -> Unit,
    val onOpenMenu: () -> Unit,
    val onOpenArtist: () -> Unit,
    val onDismiss: () -> Unit,
    /** For the output's name: "Kushagra's Phone" rather than "This phone". */
    val accountName: String? = null,
    /** The provider the lyrics came from, named over them; tap it to choose another. */
    val lyricsSource: com.darkvoidz.tunetable.data.lyrics.LyricsSource? = null,
    val lyricsProviderStates: Map<com.darkvoidz.tunetable.data.lyrics.LyricsSource, com.darkvoidz.tunetable.ui.LyricsProviderState> = emptyMap(),
    /** Null hides the provider line: nothing to switch to. */
    val onSelectLyricsProvider: ((com.darkvoidz.tunetable.data.lyrics.LyricsSource) -> Unit)? = null,
    /** Minimal's glow colour: the song's or the accent's, as Settings → Colours says. */
    val glowColour: () -> Color = { Color.Transparent },
)

private enum class PlayerPane { NOW, LYRICS, NEXT }

@Composable
private fun PlayerPane.word(): String = when (this) {
    PlayerPane.NOW -> androidx.compose.ui.res.stringResource(R.string.now_playing)
    PlayerPane.LYRICS -> stringResource(SharedRes.string.open_lyrics)
    PlayerPane.NEXT -> stringResource(SharedRes.string.up_next)
}.lowercase()

/**
 * The Panorama player, after Zune's: the cover fills the screen and the song's name is set
 * huge over it, thin and lowercase, running off the edge. "now playing", "lyrics" and
 * "up next" are words along the top, the one showing in white; swipe sideways, or tap a word,
 * to move between them, and the words slide along with the page. Controls are thin rings.
 */
@Composable
fun PanoramaNowPlaying(model: PanoramaPlayerModel) {
    // The Minimal layout has a player of its own, built from the same model.
    if (com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.minimal) {
        MinimalNowPlaying(model)
        return
    }
    // So has Glass.
    if (com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.glass) {
        GlassNowPlaying(model)
        return
    }
    androidx.compose.runtime.DisposableEffect(Unit) {
        PanoramaBackdropSignals.playersOpen++
        onDispose { PanoramaBackdropSignals.playersOpen-- }
    }
    var pane by remember { mutableStateOf(PlayerPane.NOW) }
    var lastPane by remember { mutableIntStateOf(0) }
    val livePosition = rememberLivePosition(model.position, model.isPlaying, model.durationMs)
    val ink = Color.White
    // The output drawers blur the player behind them, as the regular player's do.
    val haze = remember { HazeState() }
    val output = rememberPanoramaOutput(model.accountName, haze)
    var choosingProvider by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
    Box(
        Modifier
            .fillMaxSize()
            .hazeSource(haze)
            .background(MaterialTheme.colorScheme.background),
    ) {
        // The cover over the whole screen; dimmed, and blurred, behind the lyrics and the queue.
        val dim by animateFloatAsState(
            if (pane == PlayerPane.NOW) 0f else 1f,
            if (model.motion) tween(420, easing = PanoramaEase) else snap(),
            label = "coverDim",
        )
        Crossfade(
            model.song.thumbnailUrl,
            animationSpec = if (model.motion) tween(600) else snap(),
            label = "panoramaCover",
        ) { url ->
            // The cover is cropped to fill the screen, so a square the screen's
            // height across is what it takes to stay sharp: 1080px stretched over
            // a 2400px-tall phone was blurry. The player's usual 1200px copy, most
            // likely cached already, shows underneath while the big one loads.
            val coverPx = panoramaCoverPx()
            Box(Modifier.fillMaxSize().blur((dim * 28f).dp)) {
                AsyncImage(
                    model = url.artworkAt(PLAYER_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                AsyncImage(
                    model = url.artworkAt(coverPx),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        // The animated cover, where the song has one and it's switched on, over
        // the still; dimmed and blurred with it behind the lyrics and the queue.
        com.darkvoidz.tunetable.ui.player.PanoramaCanvas(
            song = model.song,
            isPlaying = model.isPlaying,
            motion = model.motion,
            modifier = Modifier.fillMaxSize().blur((dim * 28f).dp),
        )
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    drawRect(
                        Brush.verticalGradient(
                            // Darker behind the top bar and the pane words, so they read
                            // over a bright, busy cover too.
                            0f to Color.Black.copy(alpha = 0.6f + 0.15f * dim),
                            0.17f to Color.Black.copy(alpha = 0.42f + 0.33f * dim),
                            0.32f to Color.Black.copy(alpha = 0.05f + 0.7f * dim),
                            // Darker where the name sits, so it reads over a bright cover.
                            0.46f to Color.Black.copy(alpha = 0.3f + 0.5f * dim),
                            0.62f to Color.Black.copy(alpha = 0.6f + 0.3f * dim),
                            1f to Color.Black.copy(alpha = 0.92f),
                        ),
                    )
                },
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .pointerInput(Unit) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = {
                            val step = when {
                                total < -SWIPE_PX -> 1
                                total > SWIPE_PX -> -1
                                else -> 0
                            }
                            if (step != 0) {
                                // Round and round: past up next comes now playing again.
                                val count = PlayerPane.entries.size
                                val next = (pane.ordinal + step + count) % count
                                lastPane = pane.ordinal
                                pane = PlayerPane.entries[next]
                            }
                        },
                    ) { change, amount ->
                        total += amount
                        change.consume()
                    }
                },
        ) {
            PlayerTop(model)
            PaneWords(pane, model.motion) { lastPane = pane.ordinal; pane = it }
            AnimatedContent(
                targetState = pane,
                transitionSpec = {
                    // The panes go round, so the way to slide is the short way
                    // round: up next to now playing moves on, not back.
                    val count = PlayerPane.entries.size
                    val dir = if ((targetState.ordinal - initialState.ordinal + count) % count == 1) 1 else -1
                    if (model.motion) {
                        (slideInHorizontally(tween(420, easing = PanoramaEase)) { dir * it / 3 } + fadeIn(tween(240, 40))) togetherWith
                            (slideOutHorizontally(tween(260, easing = PanoramaEase)) { -dir * it / 6 } + fadeOut(tween(110)))
                    } else {
                        ContentTransform(fadeIn(snap()), fadeOut(snap()))
                    }
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "panoramaPane",
            ) { shown ->
                when (shown) {
                    PlayerPane.NOW -> NowPane(model, livePosition, output)
                    PlayerPane.LYRICS -> Box(Modifier.pullDownToClose { lastPane = pane.ordinal; pane = PlayerPane.NOW }) {
                        LyricsPane(model, livePosition, onChooseProvider = { choosingProvider = true })
                    }
                    PlayerPane.NEXT -> Box(Modifier.pullDownToClose { lastPane = pane.ordinal; pane = PlayerPane.NOW }) {
                        QueuePane(model)
                    }
                }
            }
            // Behind the lyrics and the queue the big controls are out of sight, so the
            // mini player stands in for them; tapping it goes back to now playing.
            androidx.compose.animation.AnimatedVisibility(
                visible = pane != PlayerPane.NOW,
                enter = if (model.motion) fadeIn(tween(240)) + androidx.compose.animation.expandVertically(tween(300, easing = PanoramaEase)) else fadeIn(snap()),
                exit = if (model.motion) fadeOut(tween(160)) + androidx.compose.animation.shrinkVertically(tween(260, easing = PanoramaEase)) else fadeOut(snap()),
            ) {
                PanoramaMiniPlayer(
                    song = model.song,
                    isPlaying = model.isPlaying,
                    isLoading = model.isLoading,
                    progress = { if (model.durationMs > 0) livePosition.value.toFloat() / model.durationMs else 0f },
                    onPlayPause = model.onPlayPause,
                    onNext = model.onNext,
                    onPrevious = model.onPrevious,
                    onExpand = { lastPane = pane.ordinal; pane = PlayerPane.NOW },
                )
            }
        }
    }
    // Back from the lyrics or the queue goes to now playing first, as in the regular
    // player; only from now playing does it put the player away.
    com.darkvoidz.tunetable.ui.player.PlayerBackHandler(enabled = pane != PlayerPane.NOW) {
        lastPane = pane.ordinal
        pane = PlayerPane.NOW
    }
    output.Overlays(model.isPlaying)
    // The ⋯ menu's "automix overview" asks for this popup through MixViewRequest; the
    // classic player mounts it itself, so Panorama has to as well.
    com.darkvoidz.tunetable.ui.player.MixViewOverlay(hazeState = haze)
    val selectProvider = model.onSelectLyricsProvider
    if (choosingProvider && selectProvider != null) {
        com.darkvoidz.tunetable.ui.player.LyricsProviderSheet(
            hazeState = haze,
            currentSource = model.lyricsSource,
            states = model.lyricsProviderStates,
            onSelect = selectProvider,
            onDismiss = { choosingProvider = false },
        )
    }
    }
}

@Composable
private fun PlayerTop(model: PanoramaPlayerModel) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clickable(onClick = model.onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp)) }
        Text(
            listOfNotNull(PlayerPane.NOW.word(), model.source?.lowercase()).joinToString("  ·  "),
            fontSize = 13.sp,
            fontWeight = FontWeight.W400,
            letterSpacing = 0.4.sp,
            color = Color.White.copy(alpha = 0.9f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = androidx.compose.ui.text.TextStyle(shadow = TITLE_SHADOW, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily),
            modifier = Modifier.weight(1f).padding(start = 4.dp),
        )
        Box(
            Modifier.size(40.dp).clickable(onClick = model.onOpenMenu),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp)) }
    }
}

/** The three panes as words, the one showing at the front and white; the row slides along. */
@Composable
private fun PaneWords(pane: PlayerPane, motion: Boolean, onSelect: (PlayerPane) -> Unit) {
    val slide = remember { Animatable(0f) }
    var last by remember { mutableIntStateOf(pane.ordinal) }
    val travel = with(LocalDensity.current) { 60.dp.toPx() }
    LaunchedEffect(pane) {
        val from = last
        last = pane.ordinal
        if (from == pane.ordinal || !motion) return@LaunchedEffect
        slide.snapTo(if (pane.ordinal > from) 1f else -1f)
        slide.animateTo(0f, tween(420, easing = PanoramaEase))
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                translationX = slide.value * travel
                alpha = 1f - abs(slide.value) * 0.5f
            }
            .padding(start = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // From the one showing on, as Zune's pivots: the earlier ones wrap round after.
        val order = PlayerPane.entries.indices.map { (pane.ordinal + it) % PlayerPane.entries.size }
        order.forEachIndexed { position, index ->
            Text(
                PlayerPane.entries[index].word(),
                fontSize = 30.sp,
                fontWeight = FontWeight.W200,
                letterSpacing = (-0.6).sp,
                color = Color.White.copy(alpha = if (position == 0) 1f else 0.5f),
                maxLines = 1,
                softWrap = false,
                style = androidx.compose.ui.text.TextStyle(shadow = TITLE_SHADOW, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily),
                modifier = Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { onSelect(PlayerPane.entries[index]) },
            )
        }
    }
}

@Composable
private fun NowPane(model: PanoramaPlayerModel, livePosition: State<Long>, output: PanoramaOutputState) {
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.weight(1f))
        // The name, huge and thin, running off the right; a new song's slides in from the right.
        AnimatedContent(
            targetState = model.song,
            contentKey = { it.videoId },
            transitionSpec = {
                if (model.motion) {
                    (slideInHorizontally(tween(520, easing = PanoramaEase)) { it / 2 } + fadeIn(tween(300, 60))) togetherWith
                        (slideOutHorizontally(tween(300, easing = PanoramaEase)) { -it / 3 } + fadeOut(tween(160)))
                } else {
                    ContentTransform(fadeIn(snap()), fadeOut(snap()))
                }
            },
            label = "panoramaTitle",
        ) { song ->
            Column {
                Text(
                    song.title.lowercase(),
                    fontSize = 60.sp,
                    lineHeight = 60.sp,
                    fontWeight = FontWeight.W200,
                    letterSpacing = (-2).sp,
                    color = Color.White,
                    style = androidx.compose.ui.text.TextStyle(shadow = TITLE_SHADOW, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily),
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Clip,
                    modifier = Modifier
                        .padding(start = 14.dp)
                        .panoramaArrive(model.motion, 0)
                        // A name too long for the screen drifts across after a pause,
                        // then comes round again; one that fits stays still.
                        .then(
                            if (model.motion) {
                                Modifier.basicMarquee(
                                    iterations = Int.MAX_VALUE,
                                    initialDelayMillis = TITLE_MARQUEE_DELAY_MS,
                                    repeatDelayMillis = TITLE_MARQUEE_DELAY_MS,
                                    spacing = androidx.compose.foundation.MarqueeSpacing(48.dp),
                                    velocity = 36.dp,
                                )
                            } else {
                                Modifier
                            },
                        ),
                )
                Text(
                    song.artist.lowercase(),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.W300,
                    color = Color.White.copy(alpha = 0.88f),
                    style = androidx.compose.ui.text.TextStyle(shadow = TITLE_SHADOW, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(start = 18.dp, end = 18.dp, top = 6.dp)
                        .panoramaArrive(model.motion, 1)
                        .clickable(onClick = model.onOpenArtist),
                )
                song.albumName?.takeIf { it.isNotBlank() }?.let { album ->
                    Text(
                        album.lowercase(),
                        fontSize = 15.sp,
                        fontWeight = FontWeight.W300,
                        color = Color.White.copy(alpha = 0.7f),
                        style = androidx.compose.ui.text.TextStyle(shadow = TITLE_SHADOW, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 2.dp).panoramaArrive(model.motion, 2),
                    )
                }
                // What is actually playing, when it is better than the usual stream:
                // "flac · 24-bit · 96 khz". Nothing for an ordinary one.
                val stats by com.darkvoidz.tunetable.data.NerdStats.current.collectAsStateWithLifecycle()
                panoramaQualityLine(stats)?.let { quality ->
                    Text(
                        quality,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.W300,
                        letterSpacing = 0.3.sp,
                        color = Color.White.copy(alpha = 0.72f),
                        style = androidx.compose.ui.text.TextStyle(shadow = TITLE_SHADOW, fontFamily = MaterialTheme.typography.bodyLarge.fontFamily),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 3.dp).panoramaArrive(model.motion, 2),
                    )
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Scrubber(model, livePosition, Modifier.padding(horizontal = 18.dp).panoramaArrive(model.motion, 3))
        Spacer(Modifier.height(14.dp))
        Row(
            Modifier.fillMaxWidth().panoramaArrive(model.motion, 4),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanoramaRoundButton(size = 50.dp, onClick = model.onPrevious, tint = Color.White) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
            }
            Spacer(Modifier.width(30.dp))
            PanoramaRoundButton(size = 72.dp, ring = 2.4.dp, onClick = model.onPlayPause, tint = Color.White) {
                if (model.isLoading) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                } else {
                    AnimatedContent(
                        model.isPlaying,
                        transitionSpec = {
                            if (model.motion) {
                                (fadeIn(tween(160)) + androidx.compose.animation.scaleIn(tween(200), initialScale = 0.6f)) togetherWith
                                    (fadeOut(tween(120)) + androidx.compose.animation.scaleOut(tween(140), targetScale = 0.6f))
                            } else {
                                ContentTransform(fadeIn(snap()), fadeOut(snap()))
                            }
                        },
                        label = "panoramaPlay",
                    ) { playing ->
                        Icon(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(34.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.width(30.dp))
            PanoramaRoundButton(size = 50.dp, onClick = model.onNext, enabled = model.hasNext, tint = Color.White) {
                Icon(Icons.Rounded.SkipNext, contentDescription = null, tint = Color.White.copy(alpha = if (model.hasNext) 1f else 0.35f), modifier = Modifier.size(24.dp))
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .panoramaArrive(model.motion, 5),
        ) {
            ActionWord(androidx.compose.ui.res.stringResource(if (model.liked) R.string.panorama_liked else R.string.like).lowercase(), on = model.liked, onClick = model.onToggleLike)
            ActionWord(androidx.compose.ui.res.stringResource(R.string.shuffle).lowercase(), on = model.shuffle, onClick = model.onToggleShuffle)
            ActionWord(
                stringResource(if (model.repeat == 2) SharedRes.string.repeat_one else SharedRes.string.repeat_all).lowercase(),
                on = model.repeat != 0,
                onClick = model.onCycleRepeat,
            )
        }
        // Where it's playing, in the same plain words: the glyph and the output's
        // name, opening the same picker as the regular player's output button. While
        // another device has sent its music here, the same line says where it came
        // from, with "send back" beside it.
        val playingFrom by com.darkvoidz.tunetable.ui.player.PlayerPlatform.host.connectPlayingFrom.collectAsStateWithLifecycle()
        Row(
            Modifier
                .align(Alignment.CenterHorizontally)
                .clickable(onClick = output.open)
                .padding(horizontal = 14.dp, vertical = 8.dp)
                .panoramaArrive(model.motion, 6),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PanoramaRoundButton(size = 38.dp, onClick = output.open, tint = Color.White) {
                Icon(
                    when {
                        playingFrom == null -> output.icon
                        playingFrom!!.isPhone -> Icons.Rounded.PhoneAndroid
                        else -> Icons.Rounded.Computer
                    },
                    contentDescription = stringResource(SharedRes.string.audio_output),
                    tint = Color.White,
                    modifier = Modifier.size(18.dp),
                )
            }
            Spacer(Modifier.width(10.dp))
            val from = playingFrom
            Text(
                if (from == null) output.name.lowercase()
                else stringResource(SharedRes.string.connect_playing_from, from.name).lowercase(),
                fontSize = 14.sp,
                fontWeight = FontWeight.W300,
                letterSpacing = 0.3.sp,
                color = Color.White.copy(alpha = 0.8f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (from != null) {
                Text(
                    "  ·  ",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.W300,
                    color = Color.White.copy(alpha = 0.5f),
                )
                Text(
                    stringResource(SharedRes.string.connect_send_back).lowercase(),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                    maxLines = 1,
                    modifier = Modifier.clickable { com.darkvoidz.tunetable.ui.player.PlayerPlatform.host.connectSendBack() },
                )
            }
        }
        Spacer(Modifier.height(6.dp))
    }
}

/** A control as a word, Zune's way: bright and a touch heavier while it is on. */
@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionWord(word: String, on: Boolean, onClick: () -> Unit) {
    // Each word has a third of the row to itself, centred in it, so "like"
    // becoming "liked" (or bolder) never pushes the others along; the new word
    // fades in over the old one instead of jumping.
    val alpha by androidx.compose.animation.core.animateFloatAsState(if (on) 1f else 0.6f, tween(220), label = "actionWordAlpha")
    Box(
        Modifier
            .weight(1f)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = word to on,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(160)) },
            contentAlignment = Alignment.Center,
            label = "actionWord",
        ) { (w, isOn) ->
            Text(
                w,
                fontSize = 16.sp,
                fontWeight = if (isOn) FontWeight.W500 else FontWeight.W300,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.graphicsLayer { this.alpha = alpha },
            )
        }
    }
}

/** The way through the song: a thin line you can tap or drag, the times under it. */
@Composable
private fun Scrubber(model: PanoramaPlayerModel, livePosition: State<Long>, modifier: Modifier) {
    val ink = LocalPlayerInk.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(model.onSeekFraction)
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(24.dp)
                .pointerInput(Unit) {
                    detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { dragging?.let(seek); dragging = null },
                        onDragCancel = { dragging = null },
                    ) { change, _ ->
                        change.consume()
                        dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
                .drawBehind {
                    val duration = model.durationMs
                    val f = dragging ?: if (duration > 0) livePosition.value.toFloat() / duration else 0f
                    val y = size.height / 2
                    val stroke = (if (dragging != null) 5.dp else 3.dp).toPx()
                    drawLine(ink.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), stroke, StrokeCap.Butt)
                    drawLine(ink, Offset(0f, y), Offset(size.width * f.coerceIn(0f, 1f), y), stroke, StrokeCap.Butt)
                },
        )
        Row(Modifier.fillMaxWidth()) {
            val shownMs = dragging?.let { (it * model.durationMs).toLong() } ?: livePosition.value
            Text(clock(shownMs), fontSize = 12.sp, color = ink.copy(alpha = 0.65f))
            Spacer(Modifier.weight(1f))
            Text(clock(model.durationMs), fontSize = 12.sp, color = ink.copy(alpha = 0.65f))
        }
    }
}

@Composable
private fun LyricsPane(
    model: PanoramaPlayerModel,
    livePosition: State<Long>,
    onChooseProvider: () -> Unit,
    /** Minimal: the line being sung in the accent colour. */
    accentLine: Boolean = false,
    /** Glass: the lines as written and heavier, rather than Panorama's thin lowercase. */
    bold: Boolean = false,
) {
    fun String.cased() = if (bold) this else lowercase()
    val ink = LocalPlayerInk.current
    val lines = model.lyrics.orEmpty().filter { !it.isGap }
    val canChoose = model.onSelectLyricsProvider != null
    if (lines.isEmpty()) {
        Column {
            Text(
                if (model.lyricsUnavailable) stringResource(SharedRes.string.no_lyrics_for_track).lowercase() else "…",
                fontSize = 22.sp,
                fontWeight = FontWeight.W300,
                color = ink.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 24.dp),
            )
            // Nothing found where it looked first: another provider may have it.
            if (model.lyricsUnavailable && canChoose) {
                ProviderLine(stringResource(SharedRes.string.choose_lyrics_provider).lowercase(), null, onChooseProvider)
            }
        }
        return
    }
    val synced = remember(lines) { lines.any { it.timeMs > 0 } }
    // The same Lyrics offset the regular player applies: a positive offset
    // shows each line later, and tapping a line seeks to where it is shown.
    val offsetMs by com.darkvoidz.tunetable.data.settings.AppSettings.lyricsOffsetMs.collectAsStateWithLifecycle()
    val current by remember(lines) {
        derivedStateOf {
            val at = (livePosition.value - offsetMs).coerceAtLeast(0L)
            if (!synced) -1 else lines.indexOfLast { it.timeMs <= at }
        }
    }
    val listState = rememberLazyListState()
    LaunchedEffect(current) {
        if (current >= 0) {
            val target = (current - 1).coerceAtLeast(0)
            if (model.motion) listState.animateScrollToItem(target) else listState.scrollToItem(target)
        }
    }
    Column(Modifier.fillMaxSize()) {
    // Pinned over the lyrics rather than scrolled away with them, as the regular player's is.
    val source = model.lyricsSource
    if (source != null && canChoose) {
        ProviderLine(
            stringResource(SharedRes.string.lyrics_by, source.label).lowercase(),
            source.label.lowercase(),
            onChooseProvider,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 240.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxWidth().weight(1f),
    ) {
        itemsIndexed(lines, key = { i, line -> "$i:${line.timeMs}" }) { i, line ->
            val distance = if (current < 0) 1 else abs(i - current)
            val alpha by animateFloatAsState(
                when {
                    current < 0 -> 0.85f
                    distance == 0 -> 1f
                    else -> (0.5f - distance * 0.07f).coerceAtLeast(0.16f)
                },
                if (model.motion) tween(320) else snap(),
                label = "lineAlpha",
            )
            val size by animateFloatAsState(
                if (distance == 0 && current >= 0) 30f else 21f,
                if (model.motion) tween(320, easing = PanoramaEase) else snap(),
                label = "lineSize",
            )
            val sung = accentLine && distance == 0 && current >= 0
            val lineColour by androidx.compose.animation.animateColorAsState(
                if (sung) androidx.compose.material3.MaterialTheme.colorScheme.primary else ink,
                if (model.motion) tween(320) else snap(),
                label = "lineColour",
            )
            Text(
                line.text.cased(),
                fontSize = size.sp,
                lineHeight = (size * 1.12f).sp,
                fontWeight = if (bold) FontWeight.ExtraBold else if (distance == 0 && current >= 0) FontWeight.W400 else FontWeight.W300,
                color = lineColour.copy(alpha = alpha),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = synced) { model.onSeek((line.timeMs + offsetMs).coerceAtLeast(0L)) },
            )
        }
    }
    }
}

/**
 * "lyrics by lrclib" over the lyrics, quiet, with the provider's name underlined: tap it to
 * choose another. [name] is the part to underline; null underlines all of [text].
 */
@Composable
private fun ProviderLine(
    text: String,
    name: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val start = name?.let { text.indexOf(it) }?.takeIf { it >= 0 } ?: 0
    val end = if (name != null && text.indexOf(name) >= 0) start + name.length else text.length
    val styled = androidx.compose.ui.text.buildAnnotatedString {
        append(text)
        addStyle(
            androidx.compose.ui.text.SpanStyle(textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
            start,
            end,
        )
    }
    Text(
        styled,
        fontSize = 14.sp,
        fontWeight = FontWeight.W300,
        color = Color.White.copy(alpha = 0.72f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 6.dp),
    )
}

@Composable
private fun QueuePane(model: PanoramaPlayerModel) {
    val ink = LocalPlayerInk.current
    val showHistory by com.darkvoidz.tunetable.data.settings.AppSettings.showQueueHistory.collectAsStateWithLifecycle()
    val played = if (showHistory) {
        model.queue.withIndex().take(model.queueIndex.coerceAtLeast(0)).toList().takeLast(MAX_HISTORY)
    } else {
        emptyList()
    }
    val current = model.queue.getOrNull(model.queueIndex)?.takeIf { played.isNotEmpty() }
    val upcoming = model.queue.withIndex().drop(model.queueIndex + 1).take(MAX_UP_NEXT)
    if (upcoming.isEmpty() && played.isEmpty()) {
        Text(
            "—",
            fontSize = 22.sp,
            fontWeight = FontWeight.W300,
            color = ink.copy(alpha = 0.7f),
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 24.dp),
        )
        return
    }
    // Opened on the current song, with what was played above it to scroll back to.
    val sharedQueue = com.darkvoidz.tunetable.ui.player.PlayerPlatform.host.connectPlayingFrom
        .collectAsStateWithLifecycle().value != null
    val firstShown = if (played.isNotEmpty()) played.size + 1 + (if (sharedQueue) 1 else 0) else 0
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = firstShown)
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(top = 6.dp, bottom = 40.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        // Music sent here from another device: one queue, shared with it.
        if (sharedQueue) item(key = "shared") { QueueHeading(stringResource(SharedRes.string.connect_shared_queue)) }
        if (played.isNotEmpty()) {
            item(key = "played") { QueueHeading(stringResource(SharedRes.string.previously_played)) }
            items(played, key = { "h${it.index}:${it.value.videoId}" }) { entry ->
                QueueRow(model, entry.index, entry.value, number = null, alpha = 0.42f, order = 0)
            }
        }
        if (current != null) {
            item(key = "now:${model.queueIndex}") {
                QueueRow(model, model.queueIndex, current, number = null, alpha = 1f, order = 0, now = true)
            }
            if (upcoming.isNotEmpty()) {
                item(key = "next") { QueueHeading(stringResource(SharedRes.string.up_next).lowercase()) }
            }
        }
        itemsIndexed(upcoming, key = { _, entry -> "${entry.index}:${entry.value.videoId}" }) { n, entry ->
            QueueRow(model, entry.index, entry.value, number = n + 1, alpha = 1f, order = n.coerceAtMost(8))
        }
    }
}

@Composable
private fun QueueHeading(text: String) {
    val ink = LocalPlayerInk.current
    Text(
        text.lowercase(),
        fontSize = 13.sp,
        fontWeight = FontWeight.W300,
        color = ink.copy(alpha = 0.55f),
        modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 2.dp),
    )
}

/** One song in Up next: numbered if it is still to come, dimmed if it has played, marked if it is on. */
@Composable
private fun QueueRow(
    model: PanoramaPlayerModel,
    index: Int,
    song: Song,
    number: Int?,
    alpha: Float,
    order: Int,
    now: Boolean = false,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                when {
                    now && com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.glass -> Modifier.padding(horizontal = 6.dp).glassSurface(MaterialTheme.colorScheme.primary, RoundedCornerShape(20.dp))
                    now -> Modifier.background(Color.White.copy(alpha = 0.10f))
                    else -> Modifier
                },
            )
            .clickable(enabled = !now) { model.onJumpTo(index) }
            .padding(horizontal = 18.dp, vertical = 9.dp)
            .panoramaArrive(model.motion, order)
            .graphicsLayer { this.alpha = alpha },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.widthIn(min = 34.dp)) {
            if (now) {
                PlayingBars(model.isPlaying && model.motion)
            } else if (number != null) {
                Text(
                    "$number",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.W200,
                    color = Color.White.copy(alpha = 0.5f),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(song.title, fontSize = 18.sp, fontWeight = FontWeight.W400, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, fontSize = 13.sp, fontWeight = FontWeight.W300, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Three bars in the accent, moving while the song plays, still otherwise. */
@Composable
private fun PlayingBars(moving: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    val phase = if (moving) {
        val transition = androidx.compose.animation.core.rememberInfiniteTransition(label = "bars")
        transition.animateFloat(
            0f,
            1f,
            androidx.compose.animation.core.infiniteRepeatable(tween(900, easing = LinearEasing)),
            label = "barsPhase",
        ).value
    } else {
        0.25f
    }
    androidx.compose.foundation.Canvas(Modifier.size(width = 18.dp, height = 16.dp)) {
        val w = size.width / 5f
        val heights = listOf(0.6f, 0.9f, 0.45f)
        heights.forEachIndexed { i, base ->
            val wave = kotlin.math.sin((phase + i * 0.33f) * 2f * kotlin.math.PI.toFloat())
            val h = (base + 0.3f * wave).coerceIn(0.2f, 1f) * size.height
            drawRect(accent, topLeft = androidx.compose.ui.geometry.Offset(i * 2f * w, size.height - h), size = androidx.compose.ui.geometry.Size(w, h))
        }
    }
}

/**
 * Zune's arrival: as the player comes up, each part of it slides in from the right and fades
 * up, [order] by order, a beat apart — the name first, the controls last.
 */
@Composable
private fun Modifier.panoramaArrive(motion: Boolean, order: Int): Modifier {
    if (!motion) return this
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(ARRIVE_STEP_MS * order.toLong())
        progress.animateTo(1f, tween(ARRIVE_MS, easing = PanoramaEase))
    }
    val travel = with(LocalDensity.current) { 70.dp.toPx() }
    return graphicsLayer {
        val p = progress.value
        translationX = (1f - p) * travel
        alpha = p
    }
}

/** The position, run on between the player's reports so the line moves every frame. */
@Composable
private fun rememberLivePosition(position: PlaybackPosition, isPlaying: Boolean, durationMs: Long): State<Long> {
    val live = remember { mutableLongStateOf(position.positionMs) }
    LaunchedEffect(position, isPlaying, durationMs) {
        // Paused, it only moves when the player says so (a seek): no frame clock needed.
        if (!isPlaying) {
            androidx.compose.runtime.snapshotFlow { position.positionMs }.collect { live.longValue = it }
        }
        while (true) {
            withFrameNanos { now ->
                val base = position.positionMs
                val since = if (isPlaying && position.sampledAtNanos > 0L) (now - position.sampledAtNanos) / 1_000_000L else 0L
                val value = base + since.coerceAtLeast(0L)
                live.longValue = if (durationMs > 0) value.coerceAtMost(durationMs) else value
            }
        }
    }
    return live
}

private fun clock(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    return "%d:%02d".format(total / 60, total % 60)
}

private const val SWIPE_PX = 120f
/**
 * The Panorama player's quality line, lowercase: "flac · 24-bit · 96 khz", "dolby atmos",
 * "high · aac · 320 kbps". Null for an ordinary stream, or before the decoder has said.
 */
internal fun panoramaQualityLine(stats: com.darkvoidz.tunetable.data.NerdStats.Snapshot?): String? {
    val s = stats ?: return null
    val mime = s.mimeType ?: return null
    return when {
        s.isDolbyAtmos -> if (mime.endsWith("eac3-joc")) "dolby atmos" else "dolby digital plus"
        s.isLossless -> {
            val codec = com.darkvoidz.tunetable.data.NerdStats.codecLabel(mime)?.lowercase()
            val depth = (s.bitDepth ?: s.claimed?.bitDepth)?.let { "$it-bit" }
            val rate = (s.sampleRateHz ?: s.claimed?.sampleRateHz)?.let(::rateLabel)
            listOfNotNull(codec, depth, rate).joinToString(" · ").ifEmpty { null }
        }
        s.isHiQuality -> listOfNotNull(
            "high",
            com.darkvoidz.tunetable.data.NerdStats.codecLabel(mime)?.lowercase(),
            s.bitrateKbps?.let { "$it kbps" },
        ).joinToString(" · ")
        else -> null
    }
}

/** 96000 -> "96 khz", 44100 -> "44.1 khz", a DSD rate -> "2.8224 mhz". */
private fun rateLabel(hz: Int): String =
    com.darkvoidz.tunetable.data.NerdStats.megahertzLabel(hz)?.lowercase()
        ?: (java.math.BigDecimal(hz).movePointLeft(3).stripTrailingZeros().toPlainString() + " khz")

private const val MAX_UP_NEXT = 60

/** As many played songs as the regular queue shows. */
private const val MAX_HISTORY = 25
private const val ARRIVE_MS = 460
private const val ARRIVE_STEP_MS = 55L


/**
 * How big a cover to ask for so it stays sharp cropped over the whole screen:
 * the screen's longer side in pixels, rounded up to a few fixed sizes so every
 * phone shares a handful of cache entries rather than one each.
 */
@Composable
private fun panoramaCoverPx(): Int {
    val configuration = androidx.compose.ui.platform.LocalConfiguration.current
    val density = androidx.compose.ui.platform.LocalDensity.current.density
    val longest = (maxOf(configuration.screenHeightDp, configuration.screenWidthDp) * density).toInt()
    return PANORAMA_COVER_SIZES.firstOrNull { it >= longest } ?: PANORAMA_COVER_SIZES.last()
}

private val PANORAMA_COVER_SIZES = intArrayOf(1600, 2048, 2560, 3072)

/** A soft dark halo behind the player's white words, for a bright cover. */
private val TITLE_SHADOW = androidx.compose.ui.graphics.Shadow(
    color = Color.Black.copy(alpha = 0.55f),
    offset = androidx.compose.ui.geometry.Offset(0f, 2f),
    blurRadius = 18f,
)

/** How long a too-long song name rests before it drifts across, and between rounds. */
private const val TITLE_MARQUEE_DELAY_MS = 1_800

// ---- Minimal ----

/** The colour of the player's words and lines: white over a cover, the theme's own in Minimal. */
private val LocalPlayerInk = androidx.compose.runtime.staticCompositionLocalOf { Color.White }

private enum class MinimalView { COVER, LYRICS, QUEUE }

/**
 * The Minimal layout's player. Everything sits low on the screen, within reach
 * of a thumb, with the top left empty (drag down there to put it away): the
 * artist and album, one cover with like, shuffle and repeat beside it, the
 * progress line, the song and the next two after it, then round controls lined
 * up with the cover's left edge and where the sound is playing. Tap the cover
 * for the lyrics in its place; tap the next songs for the whole queue.
 */
@Composable
private fun MinimalNowPlaying(model: PanoramaPlayerModel) {
    val ink = MaterialTheme.colorScheme.onBackground
    androidx.compose.runtime.DisposableEffect(Unit) {
        PanoramaBackdropSignals.playersOpen++
        onDispose { PanoramaBackdropSignals.playersOpen-- }
    }
    var view by remember { mutableStateOf(MinimalView.COVER) }
    val livePosition = rememberLivePosition(model.position, model.isPlaying, model.durationMs)
    val haze = remember { HazeState() }
    val output = rememberPanoramaOutput(model.accountName, haze)
    var choosingProvider by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.primary
    val font = MaterialTheme.typography.bodyLarge.fontFamily
    val dismiss by rememberUpdatedState(model.onDismiss)
    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerInk provides MaterialTheme.colorScheme.onBackground) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .hazeSource(haze)
                .background(MaterialTheme.colorScheme.background),
        ) {
            // Settings → Cover behind pages → Now playing, and Glow → Now playing.
            val coverBehind by AppSettings.panoramaCoverBehind.collectAsStateWithLifecycle()
            val playerCover by AppSettings.minimalPlayerCover.collectAsStateWithLifecycle()
            val glow by AppSettings.minimalGlow.collectAsStateWithLifecycle()
            val playerGlow by AppSettings.minimalPlayerGlow.collectAsStateWithLifecycle()
            if (coverBehind && playerCover) {
                val still = remember { PanoramaDragState() }
                PanoramaCoverBackdrop(
                    song = model.song,
                    page = 0,
                    pages = 1,
                    drag = still,
                    motion = com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.motion,
                    inPlayer = true,
                )
            }
            if (glow && playerGlow) Box(Modifier.fillMaxSize().panoramaWash(model.glowColour))
            Box(
                Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding(),
            ) {
            // The queue slides in over the player and back out again.
            AnimatedContent(
                targetState = view == MinimalView.QUEUE,
                transitionSpec = {
                    (slideInVertically(tween(320)) { it / 6 } + fadeIn(tween(260)))
                        .togetherWith(fadeOut(tween(180)))
                },
                label = "minimal queue",
            ) { queueShown ->
            if (queueShown) {
                Column(Modifier.fillMaxSize()) {
                    Text(
                        stringResource(SharedRes.string.up_next).lowercase(),
                        fontSize = 34.sp,
                        fontWeight = FontWeight.W300,
                        fontFamily = font,
                        color = ink,
                        modifier = Modifier
                            .clickable { view = MinimalView.COVER }
                            .padding(start = 24.dp, top = 20.dp, bottom = 8.dp, end = 24.dp),
                    )
                    Box(Modifier.weight(1f).pullDownToClose { view = MinimalView.COVER }) { QueuePane(model) }
                }
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp),
                ) {
                    // Everything above the progress line. The lyrics slide up over its
                    // left side (artist, album and cover drift up and fade), while
                    // the lyrics, like, shuffle and repeat buttons stay on the right.
                    val lyricsShown = view == MinimalView.LYRICS
                    val lyricsAmount by androidx.compose.animation.core.animateFloatAsState(
                        if (lyricsShown) 1f else 0f,
                        tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing),
                        label = "minimal lyrics",
                    )
                    val toggleLyrics = { view = if (lyricsShown) MinimalView.COVER else MinimalView.LYRICS }
                    BoxWithConstraints(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    ) {
                        val coverSize = minOf(maxWidth - 56.dp, 300.dp)
                        val drift = with(androidx.compose.ui.platform.LocalDensity.current) { 40.dp.toPx() }
                        val rise = with(androidx.compose.ui.platform.LocalDensity.current) { 90.dp.toPx() }
                        Column(
                            Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    alpha = 1f - lyricsAmount
                                    translationY = -lyricsAmount * drift
                                },
                        ) {
                            // The empty top: drag down here to put the player away.
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .weight(1f)
                                    .pointerInput(Unit) {
                                        var pulled = 0f
                                        detectVerticalDragGestures(
                                            onDragStart = { pulled = 0f },
                                            onDragEnd = { if (pulled > 120f) dismiss() },
                                        ) { change, amount ->
                                            change.consume()
                                            pulled += amount
                                        }
                                    },
                            )
                            // The artist in bold capitals, as the Zune set it; the album small and light under it.
                            Text(
                                model.song.artist.uppercase(),
                                fontSize = 30.sp,
                                lineHeight = 34.sp,
                                fontWeight = FontWeight.Bold,
                                fontFamily = font,
                                color = ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .padding(end = 56.dp)
                                    .clickable(enabled = !lyricsShown, onClick = model.onOpenArtist),
                            )
                            val album = model.song.albumName ?: model.source
                            if (!album.isNullOrBlank()) {
                                Text(
                                    album,
                                    fontSize = 19.sp,
                                    fontWeight = FontWeight.W300,
                                    fontFamily = font,
                                    color = ink.copy(alpha = 0.6f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = 56.dp),
                                )
                            }
                            Spacer(Modifier.height(14.dp))
                            Box(
                                Modifier
                                    .size(coverSize)
                                    .background(ink.copy(alpha = 0.06f))
                                    .clickable(enabled = !lyricsShown, onClick = toggleLyrics),
                            ) {
                                AsyncImage(
                                    model = model.song.artworkAt(PLAYER_ART_PX),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        // The lyrics, over the whole left side down to the progress line.
                        if (lyricsAmount > 0f) {
                            Box(
                                Modifier
                                    .align(Alignment.BottomStart)
                                    // The lyrics keep an 18dp margin inside: pulled left by
                                    // that much, their lines start at the cover's left edge.
                                    .offset(x = (-18).dp)
                                    .width(coverSize + 18.dp)
                                    .fillMaxHeight()
                                    .padding(top = 8.dp)
                                    .graphicsLayer {
                                        alpha = lyricsAmount
                                        translationY = (1f - lyricsAmount) * rise
                                    }
                                    .pullDownToClose { view = MinimalView.COVER },
                            ) {
                                LyricsPane(model, livePosition, onChooseProvider = { choosingProvider = true }, accentLine = true)
                            }
                        }
                        // Lyrics, like, shuffle and repeat, beside the cover's foot.
                        Column(
                            Modifier.align(Alignment.BottomEnd),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            MinimalToggle(Icons.Rounded.Lyrics, on = lyricsShown, accent = accent, onClick = toggleLyrics)
                            MinimalToggle(
                                if (model.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                on = model.liked,
                                accent = accent,
                                onClick = model.onToggleLike,
                            )
                            MinimalToggle(Icons.Rounded.Shuffle, on = model.shuffle, accent = accent, onClick = model.onToggleShuffle)
                            MinimalToggle(
                                if (model.repeat == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                                on = model.repeat != 0,
                                accent = accent,
                                onClick = model.onCycleRepeat,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Scrubber(model, livePosition, Modifier)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        model.song.title,
                        fontSize = 21.sp,
                        lineHeight = 25.sp,
                        fontFamily = font,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val next = model.queue.drop(model.queueIndex + 1).take(2)
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { view = MinimalView.QUEUE }
                            .padding(vertical = 2.dp),
                    ) {
                        next.forEach { song ->
                            Text(
                                song.title,
                                fontSize = 14.sp,
                                fontFamily = font,
                                color = ink.copy(alpha = 0.45f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    // Lined up with the cover's left edge; ··· on the far right.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PanoramaRoundButton(size = 56.dp, onClick = model.onPrevious, tint = ink) {
                            Icon(Icons.Rounded.SkipPrevious, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
                        }
                        Spacer(Modifier.width(14.dp))
                        PanoramaRoundButton(size = 56.dp, onClick = model.onPlayPause, tint = ink) {
                            if (model.isLoading) {
                                CircularProgressIndicator(color = ink, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                            } else {
                                Icon(
                                    if (model.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = ink,
                                    modifier = Modifier.size(28.dp),
                                )
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        PanoramaRoundButton(size = 56.dp, onClick = model.onNext, enabled = model.hasNext, tint = ink) {
                            Icon(
                                Icons.Rounded.SkipNext,
                                contentDescription = null,
                                tint = ink.copy(alpha = if (model.hasNext) 1f else 0.35f),
                                modifier = Modifier.size(24.dp),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text(
                            "···",
                            fontSize = 26.sp,
                            color = ink,
                            modifier = Modifier
                                .clickable(onClick = model.onOpenMenu)
                                .padding(horizontal = 6.dp, vertical = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        Modifier
                            .clickable(onClick = output.open)
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(output.icon, contentDescription = null, tint = ink.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            output.name.lowercase(),
                            fontSize = 13.sp,
                            fontFamily = font,
                            color = ink.copy(alpha = 0.6f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    // What is playing, on its own line under where it plays,
                    // lined up with the output name. The line keeps its room
                    // while a new song's decoder hasn't said yet, so nothing
                    // above it moves when the song changes.
                    run {
                        val quality = com.darkvoidz.tunetable.ui.player.rememberAudioQualityLine()
                        Text(
                            quality?.lowercase().orEmpty(),
                            fontSize = 12.sp,
                            fontFamily = font,
                            color = ink.copy(alpha = 0.45f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 24.dp, bottom = 2.dp),
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
            }
            }
        }
    }
    }
    // Back from the lyrics or the queue comes to the cover first.
    com.darkvoidz.tunetable.ui.player.PlayerBackHandler(enabled = view != MinimalView.COVER) { view = MinimalView.COVER }
    output.Overlays(model.isPlaying)
    com.darkvoidz.tunetable.ui.player.MixViewOverlay(hazeState = haze)
    val selectProvider = model.onSelectLyricsProvider
    if (choosingProvider && selectProvider != null) {
        com.darkvoidz.tunetable.ui.player.LyricsProviderSheet(
            hazeState = haze,
            currentSource = model.lyricsSource,
            states = model.lyricsProviderStates,
            onSelect = selectProvider,
            onDismiss = { choosingProvider = false },
        )
    }
}

@Composable
private fun MinimalToggle(icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, accent: Color, onClick: () -> Unit) {
    val ink = LocalPlayerInk.current
    Icon(
        icon,
        contentDescription = null,
        tint = if (on) accent else ink.copy(alpha = 0.55f),
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(6.dp)
            .size(22.dp),
    )
}

/**
 * Pulling down past the top of a list closes it: once the list can scroll no
 * further up, a downward drag of [PULL_TO_CLOSE] (by a finger, not a fling or
 * the lyrics' own auto-scroll) calls [onClose] once.
 */
@Composable
private fun Modifier.pullDownToClose(onClose: () -> Unit): Modifier {
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { PULL_TO_CLOSE.toPx() }
    val close by androidx.compose.runtime.rememberUpdatedState(onClose)
    val connection = remember(threshold) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var pulled = 0f
            var fired = false
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (source != androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput) return androidx.compose.ui.geometry.Offset.Zero
                if (available.y > 0f) {
                    pulled += available.y
                    if (!fired && pulled > threshold) { fired = true; close() }
                    return androidx.compose.ui.geometry.Offset(0f, available.y)
                } else if (consumed.y != 0f || available.y < 0f) {
                    pulled = 0f
                }
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                pulled = 0f; fired = false
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }
    return this.nestedScroll(connection)
}

private val PULL_TO_CLOSE = 72.dp


private enum class GlassView { NOW, LYRICS, NEXT }

/**
 * The Glass layout's player. The song's colours, blurred, behind everything;
 * the cover floats as a big rounded card; the name is set huge and heavy with
 * its last word in the accent. A wavy line that moves while it plays, plain
 * icons for the controls with play on a frosted rounded square, and Lyrics,
 * where it is playing and Up next as words on frosted chips underneath.
 */
@Composable
private fun GlassNowPlaying(model: PanoramaPlayerModel) {
    // The cover's size, as laid out: the name under it lines up with and is sized to it.
    var glassCover by remember { mutableStateOf(0.dp) }
    androidx.compose.runtime.DisposableEffect(Unit) {
        PanoramaBackdropSignals.playersOpen++
        onDispose { PanoramaBackdropSignals.playersOpen-- }
    }
    val ink = Color.White
    val accent = MaterialTheme.colorScheme.primary
    var view by remember { mutableStateOf(GlassView.NOW) }
    val livePosition = rememberLivePosition(model.position, model.isPlaying, model.durationMs)
    val haze = remember { HazeState() }
    val output = rememberPanoramaOutput(model.accountName, haze)
    var choosingProvider by remember { mutableStateOf(false) }
    val dismiss by rememberUpdatedState(model.onDismiss)
    val font = MaterialTheme.typography.bodyLarge.fontFamily
    val roundShape = androidx.compose.foundation.shape.CircleShape
    androidx.compose.runtime.CompositionLocalProvider(LocalPlayerInk provides ink) {
    Box(
        Modifier
            .fillMaxSize()
            .hazeSource(haze)
            .background(Color.Black),
    ) {
        com.darkvoidz.tunetable.ui.glass.GlassBackdrop(model.song, veil = Color.Black.copy(alpha = 0.38f))
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                // Room under the chips, so the controls sit a little up from the bottom edge.
                .padding(start = 20.dp, end = 20.dp, bottom = 28.dp),
        ) {
            // Down, where it is playing from, and the menu; drag down here to put it away.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .pointerInput(Unit) {
                        var pulled = 0f
                        detectVerticalDragGestures(
                            onDragStart = { pulled = 0f },
                            onDragEnd = { if (pulled > 120f) dismiss() },
                        ) { change, amount -> change.consume(); pulled += amount }
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircle(onClick = { if (view == GlassView.NOW) model.onDismiss() else view = GlassView.NOW }) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
                }
                Text(
                    when (view) {
                        GlassView.NOW -> model.source?.uppercase().orEmpty()
                        GlassView.LYRICS -> stringResource(SharedRes.string.open_lyrics).uppercase()
                        GlassView.NEXT -> stringResource(SharedRes.string.up_next).uppercase()
                    },
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    fontFamily = font,
                    color = ink.copy(alpha = 0.7f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                GlassCircle(onClick = model.onOpenMenu) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = null, tint = ink, modifier = Modifier.size(22.dp))
                }
            }
            AnimatedContent(
                targetState = view,
                transitionSpec = {
                    (slideInVertically(tween(320)) { it / 8 } + fadeIn(tween(260))) togetherWith fadeOut(tween(160))
                },
                modifier = Modifier.weight(1f).fillMaxWidth(),
                label = "glass view",
            ) { shown ->
                when (shown) {
                    GlassView.NOW -> BoxWithConstraints(Modifier.fillMaxSize()) {
                        // The cover at the standard player's size, a little in from the
                        // words' edges, just above the name: any room left over goes
                        // under the top buttons rather than between the two.
                        val coverSize = minOf(maxWidth - 16.dp, maxHeight - 8.dp).coerceAtLeast(120.dp)
                        SideEffect { glassCover = coverSize }
                        Column(
                            Modifier.fillMaxSize().padding(top = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                Modifier
                                    .requiredSize(coverSize)
                                    .shadow(28.dp, RoundedCornerShape(36.dp), ambientColor = Color.Black, spotColor = Color.Black)
                                    .clip(RoundedCornerShape(36.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .clickable { view = GlassView.LYRICS },
                            ) {
                                AsyncImage(
                                    model = model.song.artworkAt(PLAYER_ART_PX),
                                    contentDescription = null,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                    GlassView.LYRICS -> Box(
                        Modifier
                            .fillMaxSize()
                            .padding(top = 8.dp)
                            .pullDownToClose { view = GlassView.NOW },
                    ) {
                        LyricsPane(model, livePosition, onChooseProvider = { choosingProvider = true }, accentLine = true, bold = true)
                    }
                    GlassView.NEXT -> Box(
                        Modifier
                            .fillMaxSize()
                            .padding(top = 8.dp)
                            .pullDownToClose { view = GlassView.NOW },
                    ) { QueuePane(model) }
                }
            }
            // The name, huge, its last word in the accent; the artist and album under it.
            // Lined up with the cover's edges, and sized to its width.
            val titleSize = (glassCover.value * 0.11f).coerceIn(26f, 38f).sp
            Row(
                Modifier
                    .then(if (glassCover > 0.dp) Modifier.width(glassCover).align(Alignment.CenterHorizontally) else Modifier.fillMaxWidth())
                    .padding(top = 12.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                Column(Modifier.weight(1f)) {
                    val title = model.song.title
                    val split = title.trimEnd().lastIndexOf(' ')
                    Text(
                        androidx.compose.ui.text.buildAnnotatedString {
                            if (split > 0) {
                                append(title.substring(0, split + 1))
                                pushStyle(androidx.compose.ui.text.SpanStyle(color = accent))
                                append(title.substring(split + 1))
                                pop()
                            } else {
                                // One word: its last letter in the accent.
                                val word = title.trimEnd()
                                val last = if (word.isEmpty()) 0 else Character.offsetByCodePoints(word, word.length, -1)
                                append(word.substring(0, last))
                                pushStyle(androidx.compose.ui.text.SpanStyle(color = accent))
                                append(word.substring(last))
                                pop()
                            }
                        },
                        // One line always, so the cover above keeps the same size from
                        // song to song; a name too long for it scrolls through.
                        fontSize = titleSize,
                        lineHeight = titleSize,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-1.4).sp,
                        fontFamily = font,
                        color = ink,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .height(with(androidx.compose.ui.platform.LocalDensity.current) { (titleSize * 1.12f).toDp() })
                            .then(if (model.motion) Modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1500, repeatDelayMillis = 2500) else Modifier),
                    )
                    val sub = listOfNotNull(model.song.artist.takeIf { it.isNotBlank() }, model.song.albumName?.takeIf { it.isNotBlank() })
                        .joinToString(" · ")
                    Text(
                        sub,
                        fontSize = 15.sp,
                        fontFamily = font,
                        color = ink.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 6.dp).clickable(onClick = model.onOpenArtist),
                    )
                    // What is playing: "FLAC · 24-bit · 96 kHz" and the like. The line keeps
                    // its room while a new song's decoder hasn't said yet, so nothing moves.
                    Text(
                        com.darkvoidz.tunetable.ui.player.rememberAudioQualityLine().orEmpty(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.4.sp,
                        fontFamily = font,
                        color = ink.copy(alpha = 0.5f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 3.dp),
                    )
                }
                Icon(
                    if (model.liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = if (model.liked) accent else ink.copy(alpha = 0.8f),
                    modifier = Modifier
                        .clip(roundShape)
                        .clickable(onClick = model.onToggleLike)
                        .padding(8.dp)
                        .size(26.dp),
                )
            }
            GlassWaveScrubber(
                model,
                livePosition,
                accent,
                // The same edges as the cover and the name above it.
                Modifier
                    .then(if (glassCover > 0.dp) Modifier.width(glassCover).align(Alignment.CenterHorizontally) else Modifier)
                    .padding(top = 14.dp),
            )
            // Shuffle, back, play, next, repeat: plain icons, play on frosted glass.
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassIcon(Icons.Rounded.Shuffle, tint = if (model.shuffle) accent else ink.copy(alpha = 0.6f), size = 22.dp, onClick = model.onToggleShuffle)
                GlassIcon(Icons.Rounded.SkipPrevious, tint = ink, size = 36.dp, onClick = model.onPrevious)
                Box(
                    Modifier
                        .size(72.dp)
                        .glassSurfaceShape(accent, RoundedCornerShape(26.dp))
                        .clickable(onClick = model.onPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (model.isLoading) {
                        CircularProgressIndicator(color = ink, strokeWidth = 2.dp, modifier = Modifier.size(26.dp))
                    } else {
                        Icon(
                            if (model.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            tint = ink,
                            modifier = Modifier.size(36.dp),
                        )
                    }
                }
                GlassIcon(
                    Icons.Rounded.SkipNext,
                    tint = ink.copy(alpha = if (model.hasNext) 1f else 0.35f),
                    size = 36.dp,
                    onClick = model.onNext,
                )
                GlassIcon(
                    if (model.repeat == 2) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                    tint = if (model.repeat != 0) accent else ink.copy(alpha = 0.6f),
                    size = 22.dp,
                    onClick = model.onCycleRepeat,
                )
            }
            // Lyrics, where it is playing, Up next.
            Row(
                Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassChip(
                    Icons.Rounded.Lyrics,
                    stringResource(SharedRes.string.open_lyrics),
                    on = view == GlassView.LYRICS,
                    accent = accent,
                    onClick = { view = if (view == GlassView.LYRICS) GlassView.NOW else GlassView.LYRICS },
                )
                Row(
                    Modifier
                        .weight(1f)
                        .glassSurfaceShape(accent, RoundedCornerShape(50), tinted = false)
                        .clickable(onClick = output.open)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(7.dp).clip(roundShape).background(accent))
                    Spacer(Modifier.width(7.dp))
                    Text(
                        output.name,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = font,
                        color = ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                GlassChip(
                    Icons.AutoMirrored.Rounded.QueueMusic,
                    stringResource(SharedRes.string.up_next),
                    on = view == GlassView.NEXT,
                    accent = accent,
                    onClick = { view = if (view == GlassView.NEXT) GlassView.NOW else GlassView.NEXT },
                )
            }
        }
    }
    }
    com.darkvoidz.tunetable.ui.player.PlayerBackHandler(enabled = view != GlassView.NOW) { view = GlassView.NOW }
    output.Overlays(model.isPlaying)
    com.darkvoidz.tunetable.ui.player.MixViewOverlay(hazeState = haze)
    val selectProvider = model.onSelectLyricsProvider
    if (choosingProvider && selectProvider != null) {
        com.darkvoidz.tunetable.ui.player.LyricsProviderSheet(
            hazeState = haze,
            currentSource = model.lyricsSource,
            states = model.lyricsProviderStates,
            onSelect = selectProvider,
            onDismiss = { choosingProvider = false },
        )
    }
}

private fun Modifier.glassSurfaceShape(accent: Color, shape: androidx.compose.ui.graphics.Shape, tinted: Boolean = true): Modifier =
    glassSurface(accent, shape, tinted)

@Composable
private fun GlassCircle(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .size(42.dp)
            .glassSurfaceShape(Color.White, androidx.compose.foundation.shape.CircleShape, tinted = false)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
private fun GlassIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Icon(
        icon,
        contentDescription = null,
        tint = tint,
        modifier = Modifier
            .clip(androidx.compose.foundation.shape.CircleShape)
            .clickable(onClick = onClick)
            .padding(8.dp)
            .size(size),
    )
}

@Composable
private fun GlassChip(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, on: Boolean, accent: Color, onClick: () -> Unit) {
    Row(
        Modifier
            .glassSurfaceShape(accent, RoundedCornerShape(50), tinted = on)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = MaterialTheme.typography.bodyLarge.fontFamily,
            color = Color.White,
            maxLines = 1,
        )
    }
}

/**
 * The progress line, wavy up to where the song is and straight after it; the
 * wave drifts along while it plays and lies still on pause. Tap or drag to seek.
 */
@Composable
private fun GlassWaveScrubber(model: PanoramaPlayerModel, livePosition: State<Long>, accent: Color, modifier: Modifier) {
    val ink = LocalPlayerInk.current
    var dragging by remember { mutableStateOf<Float?>(null) }
    val seek by rememberUpdatedState(model.onSeekFraction)
    val moving = model.isPlaying && model.motion
    val phase = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(moving) {
        if (!moving) return@LaunchedEffect
        while (true) {
            phase.animateTo(phase.value + 1f, tween(1400, easing = LinearEasing))
        }
    }
    // The wave flattens out on pause rather than stopping mid-swing.
    val height by animateFloatAsState(if (moving) 1f else 0f, tween(400), label = "glass wave height")
    Column(modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(26.dp)
                .pointerInput(Unit) {
                    detectTapGestures { seek((it.x / size.width).coerceIn(0f, 1f)) }
                }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures(
                        onDragEnd = { dragging?.let(seek); dragging = null },
                        onDragCancel = { dragging = null },
                    ) { change, _ ->
                        change.consume()
                        dragging = (change.position.x / size.width).coerceIn(0f, 1f)
                    }
                }
                .drawBehind {
                    val duration = model.durationMs
                    val f = (dragging ?: if (duration > 0) livePosition.value.toFloat() / duration else 0f).coerceIn(0f, 1f)
                    val y = size.height / 2
                    val stroke = 4.dp.toPx()
                    val end = size.width * f
                    drawLine(ink.copy(alpha = 0.25f), Offset(end + stroke, y), Offset(size.width, y), stroke, StrokeCap.Round)
                    val wavelength = 16.dp.toPx()
                    val amplitude = 3.dp.toPx() * height
                    val path = androidx.compose.ui.graphics.Path()
                    var x = 0f
                    val step = 2f
                    val shift = phase.value * wavelength
                    path.moveTo(0f, y)
                    while (x <= end) {
                        val yy = y + amplitude * kotlin.math.sin(((x + shift) / wavelength) * 2f * Math.PI.toFloat())
                        path.lineTo(x, yy)
                        x += step
                    }
                    drawPath(path, accent, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round))
                    drawCircle(Color.White, radius = 6.dp.toPx(), center = Offset(end, y))
                },
        )
        Row(Modifier.fillMaxWidth()) {
            val shownMs = dragging?.let { (it * model.durationMs).toLong() } ?: livePosition.value
            Text(clock(shownMs), fontSize = 12.sp, color = ink.copy(alpha = 0.65f))
            Spacer(Modifier.weight(1f))
            Text(clock(model.durationMs), fontSize = 12.sp, color = ink.copy(alpha = 0.65f))
        }
    }
}
