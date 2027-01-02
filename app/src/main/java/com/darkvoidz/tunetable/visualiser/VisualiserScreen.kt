package com.darkvoidz.tunetable.visualiser

import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import com.darkvoidz.tunetable.ui.theme.withLightness
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.settings.AppSettings
import com.darkvoidz.tunetable.ui.replay.loadBitmap
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.delay
import kotlin.math.abs

/** The name each visualiser is listed under, and the line under it. */
private val VisualiserStyle.nameRes: Int
    get() = when (this) {
        VisualiserStyle.NEON_FLOOR -> R.string.visualiser_neon_floor
        VisualiserStyle.PIXEL_TUNNEL -> R.string.visualiser_pixel_tunnel
        VisualiserStyle.ORBS -> R.string.visualiser_orbs
        VisualiserStyle.COVER_MELT -> R.string.visualiser_cover_melt
        VisualiserStyle.SPECTRUM -> R.string.visualiser_spectrum
        VisualiserStyle.RING -> R.string.visualiser_ring
        VisualiserStyle.STARFIELD -> R.string.visualiser_starfield
        VisualiserStyle.KALEIDOSCOPE -> R.string.visualiser_kaleidoscope
        VisualiserStyle.PARTICLES -> R.string.visualiser_particles
        VisualiserStyle.OSCILLOSCOPE -> R.string.visualiser_oscilloscope
        VisualiserStyle.COVER_SHATTER -> R.string.visualiser_cover_shatter
        VisualiserStyle.LIQUID -> R.string.visualiser_liquid
        VisualiserStyle.EQUALISER -> R.string.visualiser_equaliser
        VisualiserStyle.STROBE_GRID -> R.string.visualiser_strobe_grid
        VisualiserStyle.LYRIC_PULSE -> R.string.visualiser_lyric_pulse
        VisualiserStyle.LYRIC_TYPE -> R.string.visualiser_lyric_type
        VisualiserStyle.COVER_PLAYER -> R.string.visualiser_cover_player
        VisualiserStyle.SHUFFLE -> R.string.visualiser_shuffle
    }

private val VisualiserStyle.descRes: Int
    get() = when (this) {
        VisualiserStyle.NEON_FLOOR -> R.string.visualiser_neon_floor_desc
        VisualiserStyle.PIXEL_TUNNEL -> R.string.visualiser_pixel_tunnel_desc
        VisualiserStyle.ORBS -> R.string.visualiser_orbs_desc
        VisualiserStyle.COVER_MELT -> R.string.visualiser_cover_melt_desc
        VisualiserStyle.SPECTRUM -> R.string.visualiser_spectrum_desc
        VisualiserStyle.RING -> R.string.visualiser_ring_desc
        VisualiserStyle.STARFIELD -> R.string.visualiser_starfield_desc
        VisualiserStyle.KALEIDOSCOPE -> R.string.visualiser_kaleidoscope_desc
        VisualiserStyle.PARTICLES -> R.string.visualiser_particles_desc
        VisualiserStyle.OSCILLOSCOPE -> R.string.visualiser_oscilloscope_desc
        VisualiserStyle.COVER_SHATTER -> R.string.visualiser_cover_shatter_desc
        VisualiserStyle.LIQUID -> R.string.visualiser_liquid_desc
        VisualiserStyle.EQUALISER -> R.string.visualiser_equaliser_desc
        VisualiserStyle.STROBE_GRID -> R.string.visualiser_strobe_grid_desc
        VisualiserStyle.LYRIC_PULSE -> R.string.visualiser_lyric_pulse_desc
        VisualiserStyle.LYRIC_TYPE -> R.string.visualiser_lyric_type_desc
        VisualiserStyle.COVER_PLAYER -> R.string.visualiser_cover_player_desc
        VisualiserStyle.SHUFFLE -> R.string.visualiser_shuffle_desc
    }

/** The visualiser's name, for settings rows. */
@Composable
fun visualiserName(id: String): String = stringResource(VisualiserStyle.of(id).nameRes)

/**
 * One visualiser drawing live, edge to edge of whatever holds it. Runs the
 * audio analysis while it is on screen and stops it when it leaves.
 */
@Composable
fun VisualiserCanvas(
    style: VisualiserStyle,
    playing: Boolean,
    a: Color,
    b: Color,
    cover: ImageBitmap?,
    modifier: Modifier = Modifier,
    positionMs: () -> Long = { -1L },
) {
    DisposableEffect(Unit) {
        VisualiserFeed.watch()
        onDispose { VisualiserFeed.unwatch() }
    }
    val state = remember { VisualiserState() }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) androidx.compose.runtime.withFrameNanos { tick = it }
    }
    val measurer = rememberTextMeasurer()
    val font = MaterialTheme.typography.bodyLarge.fontFamily
    val lines = VisualiserLyrics.lines
    val motion = remember { LyricMotion() }
    Canvas(modifier) {
        @Suppress("UNUSED_EXPRESSION")
        tick
        val now = System.nanoTime()
        state.step(now, playing)
        val pos = positionMs()
        val line = if (style == VisualiserStyle.LYRIC_PULSE && pos >= 0) VisualiserLyrics.at(lines, pos) else null
        val word = if (style == VisualiserStyle.LYRIC_TYPE && pos >= 0) VisualiserLyrics.wordAt(lines, pos) else null
        if ((style == VisualiserStyle.LYRIC_PULSE && line == null) || (style == VisualiserStyle.LYRIC_TYPE && word == null)) {
            // No synced lyrics for this song: the spectrum stands in.
            drawVisualiser(VisualiserStyle.SPECTRUM, state, a, b, cover)
        } else {
            drawVisualiser(style, state, a, b, cover)
        }
        if (line != null) drawLyricWords(measurer, font, line.first, line.second, state, a, motion, now)
        if (word != null) drawLyricType(measurer, font, word, state, a, motion, now)
    }
}

/** The two colours visualisers are lit with: from the cover, or the accent. */
@Composable
fun rememberVisualiserColours(song: Song?): Pair<Color, Color> {
    val accentOnly by AppSettings.visualiserAccentColours.collectAsStateWithLifecycle()
    val palette = if (!accentOnly) rememberArtworkPalette(song?.thumbnailUrl, dark = true) else null
    val base = (palette?.accent?.takeIf { song != null } ?: Accent.Start)
    val a = glowing(base)
    return remember(a) { a to companionColour(a) }
}

/** The cover as a bitmap the cover melt can slice. */
@Composable
fun rememberCoverBitmap(url: String?): ImageBitmap? {
    val context = LocalContext.current
    var bitmap by remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url) {
        bitmap = url?.let { loadBitmap(context, it)?.asImageBitmap() }
    }
    return bitmap
}

/**
 * The visualiser, full screen. Swipe sideways for another, double-tap for the
 * list, tap for the song and its controls. On the lock screen ([lockScreen])
 * the clock, the song and the controls stay up.
 */
@Composable
fun VisualiserScreen(
    song: Song?,
    playing: Boolean,
    progress: () -> Float,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    lockScreen: Boolean = false,
    positionMs: () -> Long = { -1L },
    durationMs: () -> Long = { 0L },
    onSeek: ((Float) -> Unit)? = null,
    liked: Boolean = false,
    onLike: (() -> Unit)? = null,
    onUnlock: (() -> Unit)? = null,
) {
    val savedId by AppSettings.visualiserStyle.collectAsStateWithLifecycle()
    val styleLayout by AppSettings.appLayout.collectAsStateWithLifecycle()
    val chosenId = AppSettings.visualiserStyleFor(savedId, styleLayout)
    // The regular layout gets its own player-like controls and menu; Panorama
    // and Minimal keep their words and outlined circles.
    val regularLook = styleLayout == com.darkvoidz.tunetable.data.settings.AppLayout.TUNETABLE
    val chosen = VisualiserStyle.of(chosenId)
    val drawn = VisualiserStyle.drawn
    // Shuffle picks one per song; a swipe while shuffling only changes this song's.
    var shuffleIndex by remember(song?.videoId) { mutableIntStateOf(drawn.indices.random()) }
    val style = if (chosen == VisualiserStyle.SHUFFLE) drawn[shuffleIndex] else chosen
    val index = drawn.indexOf(style)
    val step: (Int) -> Unit = { dir ->
        val next = drawn[(index + dir + drawn.size) % drawn.size]
        if (chosen == VisualiserStyle.SHUFFLE) shuffleIndex = drawn.indexOf(next) else AppSettings.setVisualiserStyle(next.id)
    }
    var listOpen by remember { mutableStateOf(false) }
    // The name and controls come up on a tap or a change, then fade.
    var shownAt by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var showing by remember { mutableStateOf(true) }
    LaunchedEffect(shownAt) {
        showing = true
        delay(3_500)
        showing = false
    }
    LaunchedEffect(style) { shownAt = System.currentTimeMillis() }
    BackHandler { if (listOpen) listOpen = false else onClose() }
    // While the style menu is open, the controls behind it stay put.
    LaunchedEffect(listOpen) { if (!listOpen) shownAt = System.currentTimeMillis() }

    val view = LocalView.current
    DisposableEffect(view) {
        val was = view.keepScreenOn
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = was }
    }
    val (a, b) = rememberVisualiserColours(song)
    val cover = rememberCoverBitmap(song?.thumbnailUrl)
    // Dim: everything drawn darker, always or between 22:00 and 07:00.
    val dimMode by AppSettings.visualiserDim.collectAsStateWithLifecycle()
    var nightNow by remember { mutableStateOf(isNight()) }
    LaunchedEffect(dimMode) {
        while (dimMode == "night") {
            nightNow = isNight()
            delay(60_000)
        }
    }
    val dimmed = dimMode == "always" || (dimMode == "night" && nightNow)
    val dimAlpha by animateFloatAsState(if (dimmed) DIM_ALPHA else 0f, tween(600), label = "dim")

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .drawWithContent {
                drawContent()
                if (dimAlpha > 0f) drawRect(Color.Black.copy(alpha = dimAlpha))
            }
            .pointerInput(index) {
                var dragged = 0f
                detectHorizontalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = {
                        if (abs(dragged) > 80f) {
                            // The cover player's sideways swipe changes the song, not the visualiser.
                            if (style == VisualiserStyle.COVER_PLAYER) {
                                if (dragged < 0) onNext() else onPrevious()
                            } else {
                                step(if (dragged < 0) 1 else -1)
                            }
                        }
                    },
                ) { _, amount -> dragged += amount }
            }
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { shownAt = System.currentTimeMillis() },
                    onDoubleTap = { listOpen = true },
                )
            },
    ) {
        AnimatedContent(
            targetState = style,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(220)) },
            label = "visualiser",
        ) { shown ->
            if (shown == VisualiserStyle.COVER_PLAYER) {
                CoverPlayer(
                    song = song,
                    playing = playing,
                    cover = cover,
                    accent = a,
                    progress = progress,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    onSeek = onSeek,
                    liked = liked,
                    onLike = onLike,
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                    onClose = onClose,
                    lockScreen = lockScreen,
                    onUnlock = onUnlock,
                )
            } else {
                VisualiserCanvas(shown, playing, a, b, cover, Modifier.fillMaxSize(), positionMs)
            }
        }

        if (style == VisualiserStyle.COVER_PLAYER) {
            // The cover player carries its own clock, song and controls.
        } else if (lockScreen) {
            LockOverlay(song, playing, progress, a, onPlayPause, onNext, onPrevious)
        } else if (regularLook) {
            AnimatedVisibility(showing && !listOpen, enter = fadeIn(tween(250)), exit = fadeOut(tween(700))) {
                RegularVisualiserOverlay(
                    song = song,
                    cover = cover,
                    playing = playing,
                    styleName = stringResource(style.nameRes),
                    position = "${index + 1} / ${drawn.size}",
                    onClose = onClose,
                    onOpenList = { listOpen = true },
                    onPlayPause = onPlayPause,
                    onNext = onNext,
                    onPrevious = onPrevious,
                )
            }
        } else {
            AnimatedVisibility(showing && !listOpen, enter = fadeIn(tween(250)), exit = fadeOut(tween(700))) {
                Box(Modifier.fillMaxSize()) {
                    Row(
                        Modifier.statusBarsPadding().padding(start = 18.dp, top = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .border(1.5.dp, Color.White, CircleShape)
                                .clickable(onClick = onClose),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.size(10.dp))
                        Text(stringResource(R.string.visualiser).lowercase(), color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                    }
                    Column(
                        Modifier
                            .align(Alignment.BottomStart)
                            .navigationBarsPadding()
                            .padding(start = 22.dp, end = 22.dp, bottom = 26.dp),
                    ) {
                        Text(
                            "${stringResource(R.string.visualiser).uppercase()} · ${index + 1} / ${drawn.size}",
                            color = a,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                        )
                        Text(stringResource(style.nameRes), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                        if (song != null) {
                            Spacer(Modifier.height(14.dp))
                            SongControls(song, playing, a, onPlayPause, onNext, onPrevious)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(stringResource(R.string.visualiser_hint), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
                    }
                }
            }
        }

        AnimatedVisibility(
            listOpen,
            enter = fadeIn(tween(250)) + slideInVertically(tween(300)) { it / 12 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(200)) { it / 12 },
        ) {
            if (regularLook) RegularVisualiserSheet(
                current = if (chosen == VisualiserStyle.SHUFFLE) VisualiserStyle.SHUFFLE else style,
                onPick = {
                    AppSettings.setVisualiserStyle(it.id)
                    listOpen = false
                },
                onDismiss = { listOpen = false },
            ) else VisualiserList(
                current = if (chosen == VisualiserStyle.SHUFFLE) VisualiserStyle.SHUFFLE else style,
                accent = a,
                onPick = {
                    AppSettings.setVisualiserStyle(it.id)
                    listOpen = false
                },
                onDismiss = { listOpen = false },
            )
        }
    }
}

@Composable
private fun SongControls(
    song: Song,
    playing: Boolean,
    accent: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(song.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Color.White.copy(alpha = 0.65f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RoundButton(Icons.Rounded.SkipPrevious, onPrevious)
            RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, onPlayPause, accent)
            RoundButton(Icons.Rounded.SkipNext, onNext)
        }
    }
}

@Composable
private fun RoundButton(icon: ImageVector, onClick: () -> Unit, ring: Color = Color.White.copy(alpha = 0.8f)) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .border(1.5.dp, ring, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(22.dp))
    }
}

/** The clock, the song and its controls, over the visualiser on the lock screen. */
@Composable
private fun LockOverlay(
    song: Song?,
    playing: Boolean,
    progress: () -> Float,
    accent: Color,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
            now = System.currentTimeMillis()
        }
    }
    val clockId by AppSettings.lockClock.collectAsStateWithLifecycle()
    val layout by AppSettings.appLayout.collectAsStateWithLifecycle()
    val clock = LockClockStyle.of(clockId, minimal = layout == com.darkvoidz.tunetable.data.settings.AppLayout.MINIMAL)
    Box(Modifier.fillMaxSize()) {
        LockClock(clock, now, accent)
        if (song != null) {
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .padding(start = 22.dp, end = 22.dp, bottom = 40.dp),
            ) {
                Text(song.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = Color.White.copy(alpha = 0.7f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    RoundButton(Icons.Rounded.SkipPrevious, onPrevious)
                    RoundButton(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, onPlayPause, accent)
                    RoundButton(Icons.Rounded.SkipNext, onNext)
                }
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.25f))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress().coerceIn(0f, 1f)).background(accent))
                }
            }
        }
    }
}

/** The plain list of visualisers, over a dimmed one. */
@Composable
private fun VisualiserList(
    current: VisualiserStyle,
    accent: Color,
    onPick: (VisualiserStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 24.dp, vertical = 28.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.visualisers).lowercase(),
                    color = Color.White,
                    fontSize = 44.sp,
                    fontWeight = FontWeight.Light,
                    modifier = Modifier.padding(bottom = 14.dp),
                )
            }
            itemsIndexed(VisualiserStyle.entries) { _, item ->
                val on = item == current
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(item) }
                        .padding(vertical = 11.dp),
                ) {
                    Text(stringResource(item.nameRes), color = if (on) accent else Color.White, fontSize = 21.sp)
                    Text(stringResource(item.descRes), color = Color.White.copy(alpha = 0.5f), fontSize = 13.sp)
                }
            }
        }
    }
}

/**
 * The lyrics the lyric pulse sings from: set by the app whenever the playing
 * song's lyrics change, read by any visualiser on screen, the lock screen's too.
 */
object VisualiserLyrics {
    var lines by mutableStateOf<List<com.darkvoidz.tunetable.data.lyrics.LyricLine>?>(null)

    /** The line being sung at [positionMs] and the one after it, or null without synced lines. */
    fun at(lines: List<com.darkvoidz.tunetable.data.lyrics.LyricLine>?, positionMs: Long): Pair<String, String>? {
        if (lines.isNullOrEmpty() || lines.all { it.timeMs <= 0L }) return null
        var i = -1
        for (k in lines.indices) if (lines[k].timeMs <= positionMs) i = k else break
        if (i < 0) return "" to lines.first().text
        val next = lines.drop(i + 1).firstOrNull { it.text.isNotBlank() }?.text ?: ""
        return lines[i].text to next
    }

    /**
     * The word being sung at [positionMs], with the words of its line before
     * and after it. Word-synced lyrics say when each word starts; a line synced
     * only as a whole spreads its words evenly over the time it is sung.
     */
    fun wordAt(lines: List<com.darkvoidz.tunetable.data.lyrics.LyricLine>?, positionMs: Long): LyricWordView? {
        if (lines.isNullOrEmpty() || lines.all { it.timeMs <= 0L }) return null
        var i = -1
        for (k in lines.indices) if (lines[k].timeMs <= positionMs) i = k else break
        if (i < 0) return LyricWordView("", "", lines.first().text, "start")
        val line = lines[i]
        val nextText = lines.drop(i + 1).firstOrNull { it.text.isNotBlank() }?.text ?: ""
        if (line.text.isBlank()) return LyricWordView("", "", nextText, "gap:$i")
        val timed = line.words.filter { it.text.isNotBlank() }
        val texts: List<String>
        val at: Int
        if (timed.isNotEmpty()) {
            texts = timed.map { it.text.trim() }
            at = timed.indexOfLast { it.startMs <= positionMs }.coerceAtLeast(0)
        } else {
            texts = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
            if (texts.isEmpty()) return LyricWordView("", "", nextText, "gap:$i")
            val end = line.sungUntilMs ?: lines.getOrNull(i + 1)?.timeMs ?: (line.timeMs + 4_000L)
            val span = ((end - line.timeMs).coerceIn(800L, 8_000L) * 0.9f)
            at = ((positionMs - line.timeMs) / span * texts.size).toInt().coerceIn(0, texts.lastIndex)
        }
        return LyricWordView(
            before = texts.take(at).joinToString(" "),
            word = texts[at],
            after = texts.drop(at + 1).joinToString(" "),
            key = "$i:$at",
        )
    }
}

/** One moment of [VisualiserLyrics.wordAt]: the word being sung, and its line either side. */
data class LyricWordView(val before: String, val word: String, val after: String, val key: String)

/** What a lyric visualiser shows changing over: the last line or word, and when it changed. */
private class LyricMotion {
    var key: String? = null
    var previous: String = ""
    var shown: String = ""
    var changedAt = 0L

    /** Notes [key] showing [text] at [now]; how far, 0 to 1, the change to it has gone. */
    fun progress(key: String, text: String, now: Long, durationNanos: Long): Float {
        if (key != this.key) {
            previous = shown
            shown = text
            this.key = key
            changedAt = now
        }
        val p = ((now - changedAt).toFloat() / durationNanos).coerceIn(0f, 1f)
        return 1f - (1f - p) * (1f - p) * (1f - p)
    }
}

/**
 * The sung line big in the middle, the next one dim under it. The line swells
 * on every kick and glows in the accent colour as it does; a new line rises
 * into place as the last one floats up and fades.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLyricWords(
    measurer: androidx.compose.ui.text.TextMeasurer,
    font: androidx.compose.ui.text.font.FontFamily?,
    line: String,
    next: String,
    s: VisualiserState,
    a: Color,
    motion: LyricMotion,
    now: Long,
) {
    val width = (size.width * 0.86f).toInt()
    val p = motion.progress(line, line, now, 320_000_000L)
    val bigStyle = androidx.compose.ui.text.TextStyle(
        fontSize = 34.sp,
        lineHeight = 40.sp,
        fontFamily = font,
        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
    val big = measurer.measure(line, bigStyle, constraints = androidx.compose.ui.unit.Constraints(maxWidth = width), maxLines = 4)
    val small = measurer.measure(
        next,
        androidx.compose.ui.text.TextStyle(
            fontSize = 18.sp,
            fontFamily = font,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Light,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        ),
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = width),
        maxLines = 2,
    )
    val gap = 24f
    val total = big.size.height + gap + small.size.height
    val top = (size.height - total) / 2f
    val rise = 48.dp.toPx()
    // The line that was sung, floating up and away.
    if (p < 1f && motion.previous.isNotBlank()) {
        val old = measurer.measure(motion.previous, bigStyle, constraints = androidx.compose.ui.unit.Constraints(maxWidth = width), maxLines = 4)
        drawText(
            old,
            color = Color.White,
            topLeft = Offset((size.width - old.size.width) / 2f, top - rise * p),
            alpha = (1f - p) * 0.6f,
        )
    }
    // The sung line: up into place, then a punch on every kick.
    val punch = 1f + s.beat * 0.16f + s.bass * 0.04f
    val bigTop = top + rise * (1f - p)
    val pivot = Offset(size.width / 2f, bigTop + big.size.height / 2f)
    withTransform({ scale(punch, punch, pivot) }) {
        drawText(
            big,
            color = lerp(Color.White, a, 0.25f + s.beat * 0.55f),
            topLeft = Offset((size.width - big.size.width) / 2f, bigTop),
            alpha = p,
            shadow = androidx.compose.ui.graphics.Shadow(a.copy(alpha = 0.35f + s.beat * 0.65f), Offset.Zero, 12f + s.beat * 48f),
        )
    }
    drawText(
        small,
        color = Color.White,
        topLeft = Offset((size.width - small.size.width) / 2f, top + big.size.height + gap + rise * 0.5f * (1f - p)),
        alpha = 0.4f * p,
    )
}

/**
 * Lyric type: the word being sung huge and light, running off the edge, with
 * the words already sung small above it and the rest of the line under it. A
 * new word slides in from the side as the last one slides away.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLyricType(
    measurer: androidx.compose.ui.text.TextMeasurer,
    font: androidx.compose.ui.text.font.FontFamily?,
    view: LyricWordView,
    s: VisualiserState,
    a: Color,
    motion: LyricMotion,
    now: Long,
) {
    val inset = 22.dp.toPx()
    val width = (size.width - inset * 2).toInt()
    val p = motion.progress(view.key, view.word, now, 220_000_000L)
    val wordStyle = androidx.compose.ui.text.TextStyle(
        fontSize = 112.sp,
        lineHeight = 116.sp,
        letterSpacing = (-4).sp,
        fontFamily = font,
        fontWeight = androidx.compose.ui.text.font.FontWeight.Light,
    )
    val before = measurer.measure(
        view.before,
        androidx.compose.ui.text.TextStyle(fontSize = 20.sp, fontFamily = font, fontWeight = androidx.compose.ui.text.font.FontWeight.Light),
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = width),
        maxLines = 2,
    )
    val after = measurer.measure(
        view.after,
        androidx.compose.ui.text.TextStyle(fontSize = 44.sp, lineHeight = 52.sp, fontFamily = font, fontWeight = androidx.compose.ui.text.font.FontWeight.Light),
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = width),
        maxLines = 3,
    )
    val top = size.height * 0.16f
    drawText(before, color = Color.White, topLeft = Offset(inset, top), alpha = 0.38f)
    val wordTop = top + before.size.height + 6.dp.toPx()
    val left = -10.dp.toPx()
    val slide = size.width * 0.35f
    // The last word sliding off to the left.
    if (p < 1f && motion.previous.isNotBlank()) {
        val old = measurer.measure(motion.previous, wordStyle, softWrap = false, maxLines = 1)
        drawText(old, color = Color.White, topLeft = Offset(left - slide * p, wordTop), alpha = 1f - p)
    }
    if (view.word.isNotBlank()) {
        val word = measurer.measure(view.word, wordStyle, softWrap = false, maxLines = 1)
        val punch = 1f + s.beat * 0.07f
        val x = left + slide * (1f - p)
        withTransform({ scale(punch, punch, Offset(x, wordTop + word.size.height / 2f)) }) {
            drawText(
                word,
                color = Color.White,
                topLeft = Offset(x, wordTop),
                alpha = p,
                shadow = androidx.compose.ui.graphics.Shadow(a.copy(alpha = s.beat * 0.8f), Offset.Zero, 8f + s.beat * 40f),
            )
        }
    }
    val afterTop = wordTop + with(this) { 116.sp.toPx() } + 4.dp.toPx()
    drawText(after, color = Color.White, topLeft = Offset(inset, afterTop), alpha = 0.5f)
}

/**
 * The Cover player: the song's cover over a heavy blur of itself, the song, a
 * scrubber and its controls on a frosted card. On the lock screen it adds the
 * chosen clock, a torch, and a swipe up to unlock. "Aa" shows the lyrics over
 * the blur in place of the cover. Sideways swipes (handled by the page) change
 * the song.
 */
@Composable
private fun CoverPlayer(
    song: Song?,
    playing: Boolean,
    cover: ImageBitmap?,
    accent: Color,
    progress: () -> Float,
    positionMs: () -> Long,
    durationMs: () -> Long,
    onSeek: ((Float) -> Unit)?,
    liked: Boolean,
    onLike: (() -> Unit)?,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
    lockScreen: Boolean,
    onUnlock: (() -> Unit)?,
) {
    var lyricsOn by remember { mutableStateOf(false) }
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(250); tick++ } }
    val white = Color.White
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .then(
                if (onUnlock != null) {
                    Modifier.pointerInput(Unit) {
                        var dragged = 0f
                        detectVerticalDragGestures(
                            onDragStart = { dragged = 0f },
                            onDragEnd = { if (dragged < -160f) onUnlock() },
                        ) { _, amount -> dragged += amount }
                    }
                } else {
                    Modifier
                },
            ),
    ) {
        // The cover, blurred and enlarged, as the whole background.
        if (cover != null) {
            androidx.compose.foundation.Image(
                bitmap = cover,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { scaleX = 1.3f; scaleY = 1.3f }
                    .blur(60.dp),
                colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(Color.Black.copy(alpha = 0.32f), androidx.compose.ui.graphics.BlendMode.Darken),
            )
        } else {
            Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(accent.copy(alpha = 0.5f), Color.Black))))
        }
        Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.18f), Color.Transparent, Color.Black.copy(alpha = 0.45f)))))

        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (lockScreen) {
                var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(60_000L - (System.currentTimeMillis() % 60_000L))
                        now = System.currentTimeMillis()
                    }
                }
                CompactClock(now, Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 28.dp))
            } else {
                Row(Modifier.fillMaxWidth().padding(start = 18.dp, top = 14.dp)) {
                    GlassCircle(Icons.AutoMirrored.Rounded.ArrowBack, onClose)
                }
            }
            // The cover, or the lyrics in its place.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp), contentAlignment = Alignment.Center) {
                val side = minOf(maxWidth, maxHeight)
                AnimatedContent(lyricsOn, transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(200)) }, label = "coverLyrics") { showLyrics ->
                    if (showLyrics) {
                        @Suppress("UNUSED_EXPRESSION") tick
                        val pair = VisualiserLyrics.at(VisualiserLyrics.lines, positionMs())
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                            if (pair == null) {
                                Text(stringResource(R.string.no_synced_lyrics), color = white.copy(alpha = 0.7f), fontSize = 18.sp)
                            } else {
                                Text(pair.first, color = white, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold)
                                Spacer(Modifier.height(14.dp))
                                Text(pair.second, color = white.copy(alpha = 0.45f), fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    } else if (cover != null) {
                        androidx.compose.foundation.Image(
                            bitmap = cover,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier
                                .size(side)
                                .shadow(28.dp, androidx.compose.foundation.shape.RoundedCornerShape(24.dp))
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(24.dp)),
                        )
                    }
                }
            }
            // The frosted card: the song, the scrubber and the controls.
            val card = androidx.compose.foundation.shape.RoundedCornerShape(28.dp)
            Column(
                Modifier
                    .padding(horizontal = 14.dp)
                    .fillMaxWidth()
                    .clip(card)
                    .background(white.copy(alpha = 0.14f))
                    .border(1.dp, white.copy(alpha = 0.18f), card)
                    .padding(horizontal = 18.dp, vertical = 16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(song?.title.orEmpty(), color = white, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song?.artist.orEmpty(), color = white.copy(alpha = 0.65f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    if (onLike != null) {
                        Icon(
                            if (liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = stringResource(R.string.like),
                            tint = if (liked) accent else white,
                            modifier = Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onLike).padding(8.dp),
                        )
                    }
                }
                @Suppress("UNUSED_EXPRESSION") tick
                val fraction = progress().coerceIn(0f, 1f)
                var barWidth by remember { mutableIntStateOf(1) }
                Box(
                    Modifier
                        .padding(top = 14.dp)
                        .fillMaxWidth()
                        .height(20.dp)
                        .onSizeChanged { barWidth = it.width.coerceAtLeast(1) }
                        .then(
                            if (onSeek != null) {
                                Modifier.pointerInput(Unit) {
                                    detectTapGestures { onSeek((it.x / barWidth).coerceIn(0f, 1f)) }
                                }
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(white.copy(alpha = 0.25f)))
                    Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(CircleShape).background(white))
                }
                val duration = durationMs()
                if (duration > 0L) {
                    Row(Modifier.fillMaxWidth()) {
                        Text(clockText(positionMs().coerceAtLeast(0L)), color = white.copy(alpha = 0.6f), fontSize = 11.sp)
                        Spacer(Modifier.weight(1f))
                        Text(clockText(duration), color = white.copy(alpha = 0.6f), fontSize = 11.sp)
                    }
                }
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PlainControl(Icons.Rounded.SkipPrevious, 34.dp, onPrevious)
                    PlainControl(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, 46.dp, onPlayPause)
                    PlainControl(Icons.Rounded.SkipNext, 34.dp, onNext)
                }
            }
            // Under the card: the torch and unlock on the lock screen, and the lyrics.
            Row(
                Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (lockScreen) TorchButton() else Spacer(Modifier.size(44.dp))
                Spacer(Modifier.weight(1f))
                if (onUnlock != null) {
                    Text(stringResource(R.string.swipe_up_to_unlock), color = white.copy(alpha = 0.6f), fontSize = 12.sp)
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(if (lyricsOn) white.copy(alpha = 0.32f) else white.copy(alpha = 0.14f))
                        .border(1.dp, white.copy(alpha = 0.18f), CircleShape)
                        .clickable { lyricsOn = !lyricsOn },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Aa", color = white, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold)
                }
            }
        }
    }
}

private fun clockText(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun PlainControl(icon: ImageVector, size: androidx.compose.ui.unit.Dp, onClick: () -> Unit) {
    Box(
        Modifier.size(size + 18.dp).clip(CircleShape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(size))
    }
}

@Composable
private fun GlassCircle(icon: ImageVector, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** The phone's torch, on and off, where it has one. */
@Composable
private fun TorchButton() {
    val context = LocalContext.current
    val camera = remember { context.getSystemService(android.hardware.camera2.CameraManager::class.java) }
    val cameraId = remember {
        runCatching {
            camera?.cameraIdList?.firstOrNull {
                camera.getCameraCharacteristics(it).get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
    }
    if (camera == null || cameraId == null) {
        Spacer(Modifier.size(44.dp))
        return
    }
    var on by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val callback = object : android.hardware.camera2.CameraManager.TorchCallback() {
            override fun onTorchModeChanged(id: String, enabled: Boolean) {
                if (id == cameraId) on = enabled
            }
        }
        runCatching { camera.registerTorchCallback(callback, null) }
        onDispose { runCatching { camera.unregisterTorchCallback(callback) } }
    }
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (on) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.14f))
            .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
            .clickable { runCatching { camera.setTorchMode(cameraId, !on) } },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Rounded.FlashlightOn,
            contentDescription = stringResource(R.string.torch),
            tint = if (on) Color.Black else Color.White,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** How much darker the visualiser is drawn when dimmed. */
private const val DIM_ALPHA = 0.55f

private fun isNight(): Boolean {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    return hour >= 22 || hour < 7
}

/**
 * The Cover player's clock, as BitChord's lock screen player draws it while
 * music plays: the time and the date on one line, top left, in the app's font.
 */
@Composable
private fun CompactClock(now: Long, modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val locale = java.util.Locale.getDefault()
    val time = remember(now, locale) {
        val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "H:mm" else "h:mm"
        java.text.SimpleDateFormat(pattern, locale).format(java.util.Date(now))
    }
    val date = remember(now, locale) {
        val pattern = android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEMMMd")
        java.text.SimpleDateFormat(pattern, locale).format(java.util.Date(now))
    }
    val family = androidx.compose.material3.MaterialTheme.typography.titleLarge.fontFamily
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        Text(
            time,
            color = Color.White.copy(alpha = 0.9f),
            fontFamily = family,
            fontSize = 25.sp,
            fontWeight = FontWeight.W800,
            letterSpacing = (-0.2).sp,
            style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
        )
        Spacer(Modifier.size(width = 18.dp, height = 1.dp))
        Text(
            date,
            color = Color.White.copy(alpha = 0.62f),
            fontFamily = family,
            fontSize = 25.sp,
            fontWeight = FontWeight.W700,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
        )
    }
}

/**
 * The visualiser's controls in the regular TuneTable layout, as its player
 * draws them: a top bar with the down arrow, the title and the menu, the style
 * as a glass chip, and the mini player with the accent play disc.
 */
@Composable
private fun RegularVisualiserOverlay(
    song: Song?,
    cover: androidx.compose.ui.graphics.ImageBitmap?,
    playing: Boolean,
    styleName: String,
    position: String,
    onClose: () -> Unit,
    onOpenList: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    val type = androidx.compose.material3.MaterialTheme.typography
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(start = 6.dp, end = 6.dp, top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.material3.IconButton(onClick = onClose) {
                Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.back), tint = Color.White, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.visualiser), color = Color.White, style = type.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(styleName, color = Color.White.copy(alpha = 0.6f), style = type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            androidx.compose.material3.IconButton(onClick = onOpenList) {
                Icon(Icons.Rounded.MoreVert, stringResource(R.string.visualisers), tint = Color.White)
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable(onClick = onOpenList)
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.GraphicEq, null, tint = Color.White, modifier = Modifier.size(16.dp))
                Spacer(Modifier.size(8.dp))
                Text("$styleName · $position", color = Color.White, style = type.labelLarge, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.size(4.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(R.string.visualiser_hint), color = Color.White.copy(alpha = 0.5f), style = type.bodySmall)
            if (song != null) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(Color(0xE6242228))
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (cover != null) {
                        androidx.compose.foundation.Image(
                            bitmap = cover,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.size(44.dp).clip(CircleShape),
                        )
                    } else {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f)))
                    }
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(song.title, color = Color.White, style = type.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(song.artist, color = Color.White.copy(alpha = 0.65f), style = type.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    PlainGlyph(R.drawable.ic_widget_previous, onPrevious)
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).regularPlayDisc().clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            androidx.compose.ui.res.painterResource(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play),
                            null,
                            tint = regularDiscInk(),
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    PlainGlyph(R.drawable.ic_widget_next, onNext)
                }
            }
        }
    }
}

@Composable
private fun PlainGlyph(icon: Int, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(androidx.compose.ui.res.painterResource(icon), null, tint = Color.White, modifier = Modifier.size(24.dp))
    }
}

/** The play disc as the regular player draws it for the chosen accent style. */
private fun Modifier.regularPlayDisc(): Modifier {
    val a = com.darkvoidz.tunetable.ui.theme.PlayerAccent
    return when (a.style) {
        com.darkvoidz.tunetable.ui.theme.AccentStyle.NEON -> border(a.OutlineWidth, a.Start, CircleShape)
        com.darkvoidz.tunetable.ui.theme.AccentStyle.DEEP -> background(a.Start.withLightness(0.42f))
        com.darkvoidz.tunetable.ui.theme.AccentStyle.GLOW -> background(a.brush)
        com.darkvoidz.tunetable.ui.theme.AccentStyle.DUOTONE -> background(a.Start)
        com.darkvoidz.tunetable.ui.theme.AccentStyle.SUBTLE -> background(Color.White)
    }
}

private fun regularDiscInk(): Color {
    val a = com.darkvoidz.tunetable.ui.theme.PlayerAccent
    return when (a.style) {
        com.darkvoidz.tunetable.ui.theme.AccentStyle.NEON -> a.Icon
        com.darkvoidz.tunetable.ui.theme.AccentStyle.DEEP, com.darkvoidz.tunetable.ui.theme.AccentStyle.GLOW -> Color.White
        com.darkvoidz.tunetable.ui.theme.AccentStyle.DUOTONE -> a.OnSolid
        com.darkvoidz.tunetable.ui.theme.AccentStyle.SUBTLE -> Color.Black
    }
}

/**
 * The style menu in the regular layout: a bottom sheet like the app's other
 * menus, each style a row on one rounded card, the one in use ticked.
 */
@Composable
private fun RegularVisualiserSheet(
    current: VisualiserStyle,
    onPick: (VisualiserStyle) -> Unit,
    onDismiss: () -> Unit,
) {
    val type = androidx.compose.material3.MaterialTheme.typography
    val accent = com.darkvoidz.tunetable.ui.theme.PlayerAccent.Start
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
    ) {
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.78f)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(Color(0xFF1C1B20))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            Box(
                Modifier.padding(top = 10.dp, bottom = 14.dp).align(Alignment.CenterHorizontally)
                    .size(width = 36.dp, height = 4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.3f)),
            )
            Text(
                stringResource(R.string.visualisers),
                color = Color.White,
                style = type.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 4.dp, bottom = 12.dp),
            )
            LazyColumn(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFF2A2930)),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 4.dp),
            ) {
                itemsIndexed(VisualiserStyle.entries) { i, item ->
                    val on = item == current
                    if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.06f)))
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(item) }.padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).border(1.5.dp, accent, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                if (item == VisualiserStyle.SHUFFLE) Icons.Rounded.Shuffle else Icons.Rounded.GraphicEq,
                                null,
                                tint = accent,
                                modifier = Modifier.size(17.dp),
                            )
                        }
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(item.nameRes), color = Color.White, style = type.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(item.descRes), color = Color.White.copy(alpha = 0.55f), style = type.bodySmall)
                        }
                        if (on) {
                            Box(
                                Modifier.size(22.dp).clip(CircleShape).regularPlayDisc(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Check, null, tint = regularDiscInk(), modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
