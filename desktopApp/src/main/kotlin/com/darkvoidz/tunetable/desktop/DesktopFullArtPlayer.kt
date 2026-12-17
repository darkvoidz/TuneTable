package com.darkvoidz.tunetable.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.focusable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.draw.blur
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.fillMaxHeight
import com.darkvoidz.tunetable.ui.player.PlayerBackHandler
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.runtime.mutableStateOf
import com.darkvoidz.tunetable.ui.player.PlayerOutputSheets
import com.darkvoidz.tunetable.ui.player.rememberPlayerOutputName
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.playback.PlaybackPosition
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons

/**
 * The Panorama player: the cover fills the window, with the song's name set large over it
 * at the left, the controls small at the bottom right and, if it's on, a faint visualizer
 * along the bottom edge.
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
internal fun BoxScope.DesktopFullArtPlayer(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    upNext: Song?,
    hasPrevious: Boolean,
    hasNext: Boolean,
    liked: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onToggleLike: () -> Unit,
    onOpenMenu: () -> Unit,
    accountName: String?,
    windowWidth: Dp,
    windowHeight: Dp,
    /** The lyrics page's content, laid in [Modifier]'s place. */
    lyricsPage: @Composable (Modifier) -> Unit = {},
    /** The up next page's content: the whole queue. */
    queuePage: @Composable (Modifier) -> Unit = {},
) {
    // Now playing, lyrics and up next side by side under one row of words, as on the phone.
    var page by remember { mutableIntStateOf(0) }
    PlayerBackHandler(enabled = page != 0) { page = 0 }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    // A sideways wheel or touchpad swipe, added up until it is clearly one step.
    var sideways by remember { mutableFloatStateOf(0f) }
    val blur by animateDpAsState(if (page == 0) 0.dp else 48.dp, tween(380), label = "pageBlur")
    val scrim by animateFloatAsState(if (page == 0) 0f else 0.55f, tween(380), label = "pageScrim")
    val palette = rememberDesktopArtworkPalette(song.thumbnailUrl)
    val accent = lerp(palette.primary, Color.White, 0.35f)
    val visualizer by DesktopAppearanceSettings.visualizer.collectAsState()
    val haze = remember { HazeState() }
    var outputOpen by remember { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || event.isAltPressed || event.isCtrlPressed) {
                    return@onPreviewKeyEvent false
                }
                when (event.key) {
                    Key.DirectionRight -> { page = (page + 1).coerceAtMost(PLAYER_PAGES - 1); true }
                    Key.DirectionLeft -> { page = (page - 1).coerceAtLeast(0); true }
                    else -> false
                }
            }
            .onPointerEvent(PointerEventType.Scroll) { event ->
                val change = event.changes.firstOrNull() ?: return@onPointerEvent
                // Only sideways: the ordinary wheel scrolls the lyrics and the queue.
                val dx = change.scrollDelta.x
                if (dx == 0f) return@onPointerEvent
                sideways += dx
                if (sideways > SIDEWAYS_STEP) {
                    page = (page + 1).coerceAtMost(PLAYER_PAGES - 1); sideways = 0f
                } else if (sideways < -SIDEWAYS_STEP) {
                    page = (page - 1).coerceAtLeast(0); sideways = 0f
                }
                change.consume()
            },
    ) {
      Box(Modifier.fillMaxSize().hazeSource(haze)) {
        Crossfade(song.thumbnailUrl, animationSpec = tween(600), label = "fullArt") { url ->
            DesktopArtwork(
                url = url,
                modifier = Modifier.fillMaxSize().blur(blur),
                contentScale = ContentScale.Crop,
                px = FULL_ART_PX,
            )
        }
        // Darkened at the left for the words and at the bottom for the controls, so any
        // cover can be read over.
        Box(
            Modifier.fillMaxSize().background(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.78f),
                    0.45f to Color.Black.copy(alpha = 0.35f),
                    1f to Color.Transparent,
                ),
            ),
        )
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.35f),
                    0.18f to Color.Transparent,
                    0.55f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.85f),
                ),
            ),
        )

        // The lyrics and the queue sit on the cover blurred and darkened.
        if (scrim > 0f) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = scrim)))
        // A soft shade at the top so the words there read over any cover.
        Box(
            Modifier.fillMaxWidth().height(150.dp).background(
                Brush.verticalGradient(0f to Color.Black.copy(alpha = 0.5f), 1f to Color.Transparent),
            ),
        )

        if (visualizer && page == 0) {
            DesktopVisualizerBars(
                color = accent,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height((windowHeight * 0.22f).coerceIn(80.dp, 200.dp)),
            )
        }

        // The pull-down handle, which the sheet makes clickable.
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 10.dp)
                .size(width = 44.dp, height = 5.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.55f)),
        )

        val side = (windowWidth * 0.06f).coerceIn(28.dp, 72.dp)
        val titleSize = (windowWidth.value * 0.07f).coerceIn(40f, 112f)

        PlayerPageWords(
            page = page,
            fontSize = (windowWidth.value * 0.026f).coerceIn(28f, 48f),
            onPage = { page = it },
            modifier = Modifier.align(Alignment.TopStart).padding(start = side, top = 24.dp),
        )
        // The pages slide sideways as the words do, the next one coming in from the side it
        // lies on, as the Zune's panoramas moved.
        AnimatedContent(
            targetState = page,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val forward = targetState > initialState
                (slideInHorizontally(tween(420)) { width -> if (forward) width / 3 else -width / 3 } +
                    fadeIn(tween(320, delayMillis = 60)))
                    .togetherWith(
                        slideOutHorizontally(tween(380)) { width -> if (forward) -width / 4 else width / 4 } +
                            fadeOut(tween(200)),
                    )
                    .using(SizeTransform(clip = false))
            },
            label = "playerPage",
        ) { shown ->
        Box(Modifier.fillMaxSize()) {
        if (shown != 0) {
            val pageModifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = side - 12.dp, end = side, top = 104.dp, bottom = 92.dp)
                .widthIn(max = 880.dp)
                .fillMaxSize()
            if (shown == 1) lyricsPage(pageModifier) else queuePage(pageModifier)
            PlayerMiniBar(
                song = song,
                isPlaying = isPlaying,
                isLoading = isLoading,
                position = position,
                durationMs = durationMs,
                accent = accent,
                hasPrevious = hasPrevious,
                hasNext = hasNext,
                onPlayPause = onPlayPause,
                onNext = onNext,
                onPrevious = onPrevious,
                onSeekFraction = onSeekFraction,
                onOpen = { page = 0 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = side, end = side, bottom = 14.dp),
            )
        }
        if (shown == 0) {
        // A small cover beside the words, as the Zune HD showed it, so the album's own art is
        // seen whole even where the full-window copy is cropped.
        val coverSize = (titleSize * 1.25f).coerceIn(72f, 132f).dp
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = side, end = side, bottom = 156.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
        DesktopArtwork(
            url = song.thumbnailUrl,
            modifier = Modifier
                .padding(end = 22.dp, bottom = 4.dp)
                .size(coverSize)
                .shadow(18.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White.copy(alpha = 0.08f)),
            contentScale = ContentScale.Crop,
            px = 360,
        )
        Column(
            Modifier.widthIn(max = windowWidth * 0.62f),
        ) {
            Text(
                text = song.artist.lowercase(),
                color = Color.White.copy(alpha = 0.85f),
                fontSize = (titleSize * 0.3f).coerceIn(16f, 30f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = song.title.lowercase(),
                color = Color.White,
                fontSize = titleSize.sp,
                lineHeight = (titleSize * 0.98f).sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = (-titleSize * 0.025f).sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            song.albumName?.takeIf(String::isNotBlank)?.let { album ->
                Text(
                    text = album,
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        }

        // The bottom strip: up next at the left, progress across, controls at the right.
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(start = side, end = side, bottom = 16.dp),
        ) {
            FullArtProgress(position, isPlaying, durationMs, accent, onSeekFraction)
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (upNext != null) {
                        Text(
                            text = "UP NEXT",
                            color = Color.White.copy(alpha = 0.5f),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                        )
                        Text(
                            text = "${upNext.title} · ${upNext.artist}",
                            color = Color.White.copy(alpha = 0.8f),
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                RoundButton(
                    icon = if (liked) TuneTableIcons.HeartFilled else TuneTableIcons.Heart,
                    tint = if (liked) com.darkvoidz.tunetable.ui.theme.Accent.likedRed ?: accent else Color.White,
                    description = "Like",
                    onClick = onToggleLike,
                )
                RoundButton(Icons.Rounded.SkipPrevious, Color.White, "Previous", enabled = hasPrevious, onClick = onPrevious)
                Box(
                    Modifier
                        .padding(horizontal = 6.dp)
                        .size(width = 64.dp, height = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(accent)
                        .clickable(onClick = onPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            color = Color.Black,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(
                            if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color.Black,
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
                RoundButton(Icons.Rounded.SkipNext, Color.White, "Next", enabled = hasNext, onClick = onNext)
                RoundButton(Icons.Rounded.MoreHoriz, Color.White, "More", onClick = onOpenMenu)
            }
            // Where the music is playing, as under the classic player's controls; opens the
            // same Audio output sheet, with this PC's outputs and TuneTable Connect phones.
            Row(
                Modifier
                    .align(Alignment.End)
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { outputOpen = true }
                    .padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    Icons.Rounded.Speaker,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = rememberPlayerOutputName(accountName),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 260.dp),
                )
            }
        }
        }
        }
        }
      }
    }
    if (outputOpen) {
        PlayerOutputSheets(
            hazeState = haze,
            accountName = accountName,
            isPlaying = isPlaying,
            onDismiss = { outputOpen = false },
        )
    }
}

/** The three pages, as the phone's player has them. */
private const val PLAYER_PAGES = 3
private val PLAYER_PAGE_WORDS = listOf("now playing", "lyrics", "up next")
/** How far a sideways scroll goes before it turns the page. */
private const val SIDEWAYS_STEP = 3f

/**
 * "now playing  lyrics  up next", the open page's word bright and at the left edge, the row
 * sliding along as the page changes. A word is clicked to go to its page.
 */
@Composable
private fun PlayerPageWords(page: Int, fontSize: Float, onPage: (Int) -> Unit, modifier: Modifier = Modifier) {
    val widths = remember { mutableStateListOf(0, 0, 0) }
    val gap = with(LocalDensity.current) { (fontSize * 0.6f).dp.toPx() }
    val target = (0 until page).sumOf { widths[it].toDouble() }.toFloat() + gap * page
    val shift by animateFloatAsState(-target, tween(420), label = "pageWords")
    Row(
        modifier.graphicsLayer { translationX = shift },
        horizontalArrangement = Arrangement.spacedBy((fontSize * 0.6f).dp),
    ) {
        PLAYER_PAGE_WORDS.forEachIndexed { index, word ->
            val alpha by animateFloatAsState(if (index == page) 1f else 0.4f, tween(300), label = "word$index")
            Text(
                text = word,
                color = Color.White.copy(alpha = alpha),
                fontSize = fontSize.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-fontSize * 0.02f).sp,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .onSizeChanged { widths[index] = it.width }
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { onPage(index) },
            )
        }
    }
}

/** The song, a thin progress line and play/pause and skip, under the lyrics and the queue. */
@Composable
private fun PlayerMiniBar(
    song: Song,
    isPlaying: Boolean,
    isLoading: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    accent: Color,
    hasPrevious: Boolean,
    hasNext: Boolean,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onSeekFraction: (Float) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        FullArtProgress(position, isPlaying, durationMs, accent, onSeekFraction, showTimes = false)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = onOpen).padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DesktopArtwork(
                    url = song.thumbnailUrl,
                    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(6.dp)),
                    contentScale = ContentScale.Crop,
                    px = 120,
                )
                Column(Modifier.padding(start = 12.dp)) {
                    Text(song.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            RoundButton(Icons.Rounded.SkipPrevious, Color.White, "Previous", enabled = hasPrevious, onClick = onPrevious)
            Box(
                Modifier.padding(horizontal = 4.dp).size(44.dp).clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.18f)).clickable(onClick = onPlayPause),
                contentAlignment = Alignment.Center,
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                } else {
                    Icon(
                        if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            RoundButton(Icons.Rounded.SkipNext, Color.White, "Next", enabled = hasNext, onClick = onNext)
        }
    }
}

@Composable
private fun RoundButton(
    icon: ImageVector,
    tint: Color,
    description: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = description,
            tint = tint.copy(alpha = if (enabled) 1f else 0.35f),
            modifier = Modifier.size(26.dp),
        )
    }
}

/** A thin bar that runs on between the player's readings, and seeks where it's clicked. */
@Composable
private fun FullArtProgress(
    position: PlaybackPosition,
    isPlaying: Boolean,
    durationMs: Long,
    accent: Color,
    onSeekFraction: (Float) -> Unit,
    showTimes: Boolean = true,
) {
    var now by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) withFrameNanos { now = System.nanoTime() }
    }
    val elapsed = if (isPlaying && position.sampledAtNanos > 0) {
        ((now - position.sampledAtNanos) / 1_000_000L).coerceAtLeast(0L)
    } else {
        0L
    }
    val positionMs = (position.positionMs + elapsed).coerceIn(0L, durationMs.coerceAtLeast(0L))
    val fraction = if (durationMs > 0) positionMs.toFloat() / durationMs else 0f

    Column {
        Box(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { tap ->
                        if (durationMs > 0) onSeekFraction((tap.x / size.width).coerceIn(0f, 1f))
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f)),
            )
            Box(
                Modifier.fillMaxWidth(fraction).height(4.dp).clip(CircleShape).background(accent),
            )
        }
        if (showTimes) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatTime(positionMs), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            Text(formatTime(durationMs), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
        }
    }
}

private fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0L) / 1000L)
    return "%d:%02d".format(total / 60, total % 60)
}

/** The audio's bars, rising from the bottom edge. Turns the analyser on while it's shown. */
@Composable
internal fun DesktopVisualizerBars(color: Color, modifier: Modifier = Modifier) {
    DisposableEffect(Unit) {
        DesktopVisualizer.reset()
        DesktopVisualizer.active = true
        onDispose { DesktopVisualizer.active = false }
    }
    val levels by DesktopVisualizer.levels.collectAsState()
    // Eased between the analyser's ~30 readings a second, so the bars move at the screen's rate.
    val shown = remember { FloatArray(DesktopVisualizer.BANDS) }
    var frame by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        while (true) withFrameNanos { frame = it.toFloat() }
    }
    Canvas(modifier.graphicsLayer { alpha = 0.55f }) {
        frame // Read so the canvas redraws every frame.
        val bands = DesktopVisualizer.BANDS
        val gap = size.width / bands * 0.28f
        val barWidth = size.width / bands - gap
        for (b in 0 until bands) {
            shown[b] += (levels[b] - shown[b]) * 0.35f
            val h = (shown[b] * size.height).coerceAtLeast(2f)
            drawRoundRect(
                brush = Brush.verticalGradient(
                    listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0.15f)),
                    startY = size.height - h,
                    endY = size.height,
                ),
                topLeft = Offset(b * (barWidth + gap) + gap / 2, size.height - h),
                size = Size(barWidth, h),
                cornerRadius = CornerRadius(barWidth / 2, barWidth / 2),
            )
        }
    }
}

private const val FULL_ART_PX = 1440
