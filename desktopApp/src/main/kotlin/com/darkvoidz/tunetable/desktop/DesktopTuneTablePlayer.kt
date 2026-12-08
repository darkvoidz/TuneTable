package com.darkvoidz.tunetable.desktop

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.data.lyrics.LyricLine
import com.darkvoidz.tunetable.data.model.ROW_ART_PX
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.playback.PlaybackPosition
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons
import com.darkvoidz.tunetable.ui.player.PlayerOutputSheets
import com.darkvoidz.tunetable.ui.player.rememberPlayerOutputName
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentFill
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource

/** Everything the TuneTable and Windows 11 players show and do, gathered once by the app. */
internal class DesktopPlayerModel(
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
    val autoplay: Boolean,
    val lyrics: List<LyricLine>?,
    val lyricsLoading: Boolean,
    val volume: Float,
    val accountName: String?,
    val onPlayPause: () -> Unit,
    val onNext: () -> Unit,
    val onPrevious: () -> Unit,
    val onSeekFraction: (Float) -> Unit,
    val onToggleLike: () -> Unit,
    val onToggleShuffle: () -> Unit,
    val onCycleRepeat: () -> Unit,
    val onJumpTo: (Int) -> Unit,
    val onOpenMenu: () -> Unit,
    val onOpenArtist: () -> Unit,
    val onVolumeChange: (Float) -> Unit,
    val onDismiss: () -> Unit,
    /** Leaves the player for a page: "listen-now", "explore", "library" or "search". */
    val onNavigate: (String) -> Unit,
) {
    val sourceName: String? get() = song.playbackSource?.takeIf(String::isNotBlank)
    val upcoming: List<Song> get() = if (queueIndex < 0) queue else queue.drop(queueIndex + 1)
}

private enum class PlayerTab(val label: String) { LYRICS("Lyrics"), UP_NEXT("Up next") }

/**
 * The player in the TuneTable layout. One scene lit by the cover, with an icon sidebar, a glass
 * dock along the bottom and two tabs: Lyrics (the cover beside karaoke lyrics) and Up next (the
 * title set huge beside the cover, three lyric lines and a shelf of what comes next). With
 * Turntable mode on it is the record and the queue instead, still one scene with no edge.
 */
@Composable
internal fun BoxScope.TuneTablePlayer(model: DesktopPlayerModel, turntable: Boolean, windowWidth: Dp, windowHeight: Dp) {
    val palette = rememberDesktopArtworkPalette(model.song.thumbnailUrl)
    val haze = remember { HazeState() }
    var outputOpen by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(if (turntable) PlayerTab.UP_NEXT else PlayerTab.LYRICS) }
    val positionMs = rememberLivePosition(model.position, model.isPlaying, model.durationMs)

    Box(Modifier.fillMaxSize().background(PLAYER_BASE).hazeSource(haze)) {
        CoverLight(palette, turntable)
        Row(Modifier.fillMaxSize()) {
            PlayerIconRail(model)
            Column(Modifier.weight(1f).fillMaxHeight().padding(end = 28.dp)) {
                PlayerHeader(model, tab, onTab = { tab = it }, tabsAtCenter = turntable)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        turntable -> TurntableScene(model, palette, positionMs, tab)
                        tab == PlayerTab.LYRICS -> StageScene(model, positionMs, windowHeight)
                        else -> FocusScene(model, positionMs, windowWidth)
                    }
                }
                GlassDock(model, positionMs, onOpenOutput = { outputOpen = true }, onQueue = { tab = PlayerTab.UP_NEXT })
                Spacer(Modifier.height(20.dp))
            }
        }
    }
    if (outputOpen) {
        PlayerOutputSheets(hazeState = haze, accountName = model.accountName, isPlaying = model.isPlaying, onDismiss = { outputOpen = false })
    }
}

private val PLAYER_BASE = Color(0xFF0D0A10)

/** The cover's colours over the whole window; for the turntable, darker at the right for the queue. */
@Composable
private fun CoverLight(palette: DesktopArtworkPalette, turntable: Boolean) {
    val primary by androidx.compose.animation.animateColorAsState(palette.primary, DesktopMotion.spec(700), label = "lightA")
    val secondary by androidx.compose.animation.animateColorAsState(palette.secondary, DesktopMotion.spec(700), label = "lightB")
    Box(
        Modifier.fillMaxSize().drawBehind {
            drawRect(
                Brush.radialGradient(
                    listOf(primary.copy(alpha = 0.72f), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.55f),
                    radius = size.maxDimension * 0.55f,
                ),
            )
            drawRect(
                Brush.radialGradient(
                    listOf(secondary.copy(alpha = 0.52f), Color.Transparent),
                    center = Offset(size.width * 0.72f, 0f),
                    radius = size.maxDimension * 0.45f,
                ),
            )
            drawRect(
                Brush.radialGradient(
                    listOf(lerp(secondary, Color(0xFF5B2BFF), 0.4f).copy(alpha = 0.35f), Color.Transparent),
                    center = Offset(size.width, size.height),
                    radius = size.maxDimension * 0.4f,
                ),
            )
            if (turntable) {
                drawRect(Brush.horizontalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f)))
            }
        },
    )
}

/** The sidebar shrunk to its icons, so the stage gets the width. */
@Composable
private fun PlayerIconRail(model: DesktopPlayerModel) {
    Column(
        Modifier.width(64.dp).fillMaxHeight().padding(top = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).accentFill(RoundedCornerShape(9.dp)).clickable(onClick = model.onDismiss),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Rounded.PlayArrow, "Close player", tint = Accent.OnFill, modifier = Modifier.size(18.dp)) }
        Spacer(Modifier.height(18.dp))
        RailIcon(TuneTableIcons.Home, "Home") { model.onNavigate("listen-now") }
        RailIcon(TuneTableIcons.Explore, "Explore") { model.onNavigate("explore") }
        RailIcon(TuneTableIcons.Library, "Library") { model.onNavigate("library") }
        RailIcon(TuneTableIcons.Search, "Search") { model.onNavigate("search") }
    }
}

@Composable
private fun RailIcon(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(RoundedCornerShape(10.dp)).desktopHoverWash().clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.size(19.dp)) }
}

@Composable
private fun PlayerHeader(model: DesktopPlayerModel, tab: PlayerTab, onTab: (PlayerTab) -> Unit, tabsAtCenter: Boolean) {
    Row(Modifier.fillMaxWidth().height(64.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = model.onDismiss).padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.KeyboardArrowDown, "Close player", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text("PLAYING FROM", color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
            Spacer(Modifier.width(8.dp))
            Text(model.sourceName ?: model.song.albumName ?: "Your queue", fontWeight = FontWeight.Bold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 280.dp))
        }
        Spacer(Modifier.weight(if (tabsAtCenter) 0.6f else 1f))
        val tabs = if (tabsAtCenter) listOf(PlayerTab.UP_NEXT, PlayerTab.LYRICS) else PlayerTab.entries
        Row(
            Modifier.clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = 0.07f)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            tabs.forEach { t ->
                val on = t == tab
                Text(
                    t.label,
                    color = if (on) Color.White else Color.White.copy(alpha = 0.65f),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(9.dp))
                        .then(if (on) Modifier.background(Color.White.copy(alpha = 0.15f)) else Modifier)
                        .clickable { onTab(t) }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
        if (tabsAtCenter) Spacer(Modifier.weight(0.4f))
    }
}

// ---------------------------------------------------------------------------------------------
// A2: the stage — the cover beside the lyrics.

@Composable
private fun StageScene(model: DesktopPlayerModel, positionMs: State<Long>, windowHeight: Dp) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(start = 24.dp, top = 8.dp, bottom = 16.dp)) {
        val cover = minOf(maxHeight - 110.dp, maxWidth * 0.38f).coerceAtLeast(160.dp)
        Row(Modifier.fillMaxSize()) {
            Column(Modifier.width(cover)) {
                PlayerCover(model.song, Modifier.size(cover).desktopGrowFromBar())
                Spacer(Modifier.height(20.dp))
                DesktopSlideText(model.song.title) { title ->
                    Text(title, fontWeight = FontWeight.Black, fontSize = 30.sp, lineHeight = 33.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                ArtistChip(model, listOfNotNull(model.song.albumName))
            }
            Spacer(Modifier.width(48.dp))
            Box(Modifier.weight(1f).fillMaxHeight()) {
                KaraokeLyrics(model, positionMs, Modifier.fillMaxSize())
                model.upcoming.firstOrNull()?.let { next ->
                    UpNextPeek(next, Modifier.align(Alignment.BottomEnd)) { model.onJumpTo(model.queueIndex + 1) }
                }
            }
        }
    }
}

@Composable
private fun PlayerCover(song: Song, modifier: Modifier) {
    Crossfade(song.thumbnailUrl, animationSpec = DesktopMotion.spec(450), label = "playerCover") { url ->
        DesktopArtwork(
            url,
            modifier.shadow(30.dp, RoundedCornerShape(22.dp)).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(alpha = 0.06f)),
            px = 720,
        )
    }
}

/** The artist as a chip you can click, then the album and year faint after it. */
@Composable
private fun ArtistChip(model: DesktopPlayerModel, extra: List<String>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(RoundedCornerShape(20.dp)).clickable(onClick = model.onOpenArtist).padding(end = 6.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DesktopArtwork(model.song.thumbnailUrl, Modifier.size(20.dp).clip(CircleShape), px = 64)
            Spacer(Modifier.width(8.dp))
            Text(model.song.artist, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 260.dp))
        }
        extra.filter(String::isNotBlank).forEach {
            Text(" · $it", color = Color.White.copy(alpha = 0.6f), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun UpNextPeek(next: Song, modifier: Modifier, onClick: () -> Unit) {
    Row(
        modifier
            .padding(bottom = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
            .desktopHoverWash()
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopArtwork(next.thumbnailUrl, Modifier.size(34.dp).clip(RoundedCornerShape(7.dp)), px = ROW_ART_PX)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.widthIn(max = 200.dp)) {
            Text("UP NEXT", color = Color.White.copy(alpha = 0.55f), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            Text("${next.title} · ${next.artist}", fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(6.dp))
        Icon(TuneTableIcons.ChevronRight, null, tint = Color.White.copy(alpha = 0.6f), modifier = Modifier.size(16.dp))
    }
}

/** Which line is being sung, or -1 before the first. Unsynced lyrics have no current line. */
private fun currentLine(lines: List<LyricLine>, positionMs: Long): Int {
    if (lines.none { it.timeMs > 0 }) return -1
    return lines.indexOfLast { it.timeMs <= positionMs }
}

@Composable
private fun KaraokeLyrics(model: DesktopPlayerModel, positionMs: State<Long>, modifier: Modifier) {
    val lines = model.lyrics.orEmpty().filterNot { it.isGap }
    if (lines.isEmpty()) {
        Box(modifier, contentAlignment = Alignment.CenterStart) {
            Text(
                if (model.lyricsLoading) "Finding the lyrics…" else "No lyrics for this one",
                color = Color.White.copy(alpha = 0.5f),
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
            )
        }
        return
    }
    val current by remember(lines) { derivedStateOf { currentLine(lines, positionMs.value) } }
    val synced = remember(lines) { lines.any { it.timeMs > 0 } }
    val listState = rememberLazyListState()
    val motion = DesktopMotion.enabled
    BoxWithConstraints(modifier) {
        val lead = maxHeight * 0.36f
        LaunchedEffect(current, lines) {
            if (current >= 0) { if (motion) listState.animateScrollToItem(current) else listState.scrollToItem(current) }
        }
        LazyColumn(
            state = listState,
            // Synced lyrics keep the sung line a third of the way down; plain lyrics just read from the top.
            contentPadding = if (synced) PaddingValues(top = lead, bottom = maxHeight - lead) else PaddingValues(top = 24.dp, bottom = 80.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
                .drawWithFade(),
        ) {
            itemsIndexed(lines, key = { i, line -> "$i:${line.timeMs}" }) { i, line ->
                val distance = if (current < 0) 1 else kotlin.math.abs(i - current)
                val alpha by animateFloatAsState(
                    when {
                        current < 0 -> 0.8f
                        distance == 0 -> 1f
                        else -> (0.55f - distance * 0.08f).coerceAtLeast(0.18f)
                    },
                    DesktopMotion.spec(320),
                    label = "lyricAlpha",
                )
                val size by animateFloatAsState(if (distance == 0 && current >= 0) 30f else 24f, DesktopMotion.spec(320), label = "lyricSize")
                Text(
                    text = if (i == current && line.isWordSynced) sungLine(line, positionMs.value) else buildAnnotatedString { append(line.text) },
                    color = Color.White,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = size.sp,
                    lineHeight = (size * 1.2f).sp,
                    modifier = Modifier
                        .graphicsLayer { this.alpha = alpha }
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(enabled = line.timeMs > 0 && model.durationMs > 0) {
                            model.onSeekFraction(line.timeMs.toFloat() / model.durationMs)
                        },
                )
            }
        }
    }
}

/** The line being sung, each word lit as it is reached. */
private fun sungLine(line: LyricLine, positionMs: Long) = buildAnnotatedString {
    var last = 0
    line.words.forEachIndexed { index, word ->
        val span = line.wordSpans.getOrNull(index) ?: return@forEachIndexed
        if (span.first > last) append(line.text.substring(last, span.first.coerceAtMost(line.text.length)))
        val lit = word.startMs <= positionMs
        withStyle(SpanStyle(color = if (lit) Color.White else Color.White.copy(alpha = 0.42f))) {
            append(line.text.substring(span.first.coerceAtMost(line.text.length), (span.last + 1).coerceAtMost(line.text.length)))
        }
        last = span.last + 1
    }
    if (last < line.text.length) withStyle(SpanStyle(color = Color.White.copy(alpha = 0.42f))) { append(line.text.substring(last)) }
}

/** Lines fade out toward the top and bottom edges. */
private fun Modifier.drawWithFade(): Modifier = drawWithContentCompat {
    drawRect(
        Brush.verticalGradient(0f to Color.Transparent, 0.18f to Color.Black, 0.82f to Color.Black, 1f to Color.Transparent),
        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
    )
}

private fun Modifier.drawWithContentCompat(after: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): Modifier =
    drawWithContent {
        drawContent()
        after()
    }

// ---------------------------------------------------------------------------------------------
// A3: focus — the title as the hero, three lyric lines, and Up next as a shelf.

@Composable
private fun FocusScene(model: DesktopPlayerModel, positionMs: State<Long>, windowWidth: Dp) {
    Column(Modifier.fillMaxSize().padding(start = 40.dp, top = 8.dp, bottom = 16.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val cover = minOf(maxHeight, maxWidth * 0.32f).coerceAtLeast(140.dp)
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                PlayerCover(model.song, Modifier.size(cover).desktopGrowFromBar())
                Spacer(Modifier.width(36.dp))
                Column(Modifier.weight(1f)) {
                    Text("NOW PLAYING", color = Color.White.copy(alpha = 0.6f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Spacer(Modifier.height(6.dp))
                    val titleSize = (windowWidth.value * 0.045f).coerceIn(36f, 72f)
                    DesktopSlideText(model.song.title) { title ->
                        Text(title, fontWeight = FontWeight.Black, fontSize = titleSize.sp, lineHeight = (titleSize * 1.04f).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.height(8.dp))
                    ArtistChip(model, listOfNotNull(model.song.albumName))
                    Spacer(Modifier.height(24.dp))
                    ThreeLines(model, positionMs)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Up next", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, modifier = Modifier.weight(1f))
            Text(
                listOfNotNull(if (model.autoplay) "Autoplay on" else null, "${model.upcoming.size} songs").joinToString(" · "),
                color = Color.White.copy(alpha = 0.55f),
                fontSize = 12.sp,
            )
        }
        Spacer(Modifier.height(10.dp))
        val upcoming = model.upcoming.take(40)
        if (upcoming.isEmpty()) {
            Text("Nothing queued", color = Color.White.copy(alpha = 0.5f), modifier = Modifier.height(130.dp))
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                itemsIndexed(upcoming, key = { i, s -> "$i:${s.videoId}" }) { i, item ->
                    Column(
                        Modifier.width(104.dp).clip(RoundedCornerShape(12.dp)).clickable { model.onJumpTo(model.queueIndex + 1 + i) },
                    ) {
                        DesktopArtwork(
                            item.thumbnailUrl,
                            Modifier.size(104.dp).clip(RoundedCornerShape(12.dp))
                                .then(if (i == 0) Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp)) else Modifier),
                            px = 240,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(item.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.artist, color = Color.White.copy(alpha = 0.55f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun ThreeLines(model: DesktopPlayerModel, positionMs: State<Long>) {
    val lines = model.lyrics.orEmpty().filterNot { it.isGap }
    if (lines.isEmpty()) return
    val current by remember(lines) { derivedStateOf { currentLine(lines, positionMs.value) } }
    val at = current.coerceAtLeast(0)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        lines.getOrNull(at - 1)?.let { Text(it.text, color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        lines.getOrNull(at)?.let { line ->
            Text(
                if (current >= 0 && line.isWordSynced) sungLine(line, positionMs.value) else buildAnnotatedString { append(line.text) },
                color = Color.White,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 24.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        lines.getOrNull(at + 1)?.let { Text(it.text, color = Color.White.copy(alpha = 0.5f), fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    }
}

// ---------------------------------------------------------------------------------------------
// B2: the turntable — the record at the left, the queue straight on the colour at the right.

@Composable
private fun TurntableScene(model: DesktopPlayerModel, palette: DesktopArtworkPalette, positionMs: State<Long>, tab: PlayerTab) {
    Row(Modifier.fillMaxSize().padding(start = 24.dp, bottom = 16.dp)) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
            val record = minOf(maxHeight - 90.dp, maxWidth * 0.86f).coerceAtLeast(180.dp)
            SpinningRecord(model.song, model.isPlaying, palette, Modifier.align(Alignment.TopStart).size(record).desktopGrowFromBar())
            Column(Modifier.align(Alignment.BottomStart)) {
                DesktopSlideText(model.song.title) { title ->
                    Text(title, fontWeight = FontWeight.Black, fontSize = 32.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    listOfNotNull(model.song.artist, model.song.albumName).joinToString(" · "),
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.clickable(onClick = model.onOpenArtist),
                )
            }
        }
        Spacer(Modifier.width(32.dp))
        Column(Modifier.weight(0.9f).fillMaxHeight()) {
            if (tab == PlayerTab.LYRICS) {
                KaraokeLyrics(model, positionMs, Modifier.fillMaxSize())
            } else {
                Row(Modifier.padding(top = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        model.sourceName?.let { "Playing from $it" } ?: "Up next",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (model.autoplay) Text("Autoplay on", color = Color.White.copy(alpha = 0.55f), fontSize = 12.sp)
                }
                val start = model.queueIndex.coerceAtLeast(0)
                val shown = model.queue.drop(start).take(60)
                LazyColumn(
                    Modifier.fillMaxSize().graphicsLayer(compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen)
                        .drawWithContentCompat {
                            drawRect(Brush.verticalGradient(0.85f to Color.Black, 1f to Color.Transparent), blendMode = androidx.compose.ui.graphics.BlendMode.DstIn)
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    itemsIndexed(shown, key = { i, s -> "${start + i}:${s.videoId}" }) { i, item ->
                        QueueRow(i + 1, item, playing = i == 0, isPlaying = model.isPlaying) { model.onJumpTo(start + i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun QueueRow(number: Int, song: Song, playing: Boolean, isPlaying: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .then(
                if (playing) {
                    Modifier.background(Color.White.copy(alpha = 0.12f)).border(1.dp, Color.White.copy(alpha = 0.16f), shape)
                } else {
                    Modifier
                },
            )
            .desktopHoverWash()
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(22.dp), contentAlignment = Alignment.Center) {
            if (playing) {
                Icon(if (isPlaying) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, null, tint = Color.White, modifier = Modifier.size(16.dp))
            } else {
                Text(number.toString(), color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp)
            }
        }
        Spacer(Modifier.width(10.dp))
        DesktopArtwork(song.thumbnailUrl, Modifier.size(38.dp).clip(RoundedCornerShape(8.dp)), px = ROW_ART_PX)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artist, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        song.durationText?.let { Text(it, color = Color.White.copy(alpha = 0.5f), fontSize = 12.sp) }
    }
}

/** A record with the cover as its label, turning while the song plays, the tonearm on it; lifted off when paused. */
@Composable
private fun SpinningRecord(song: Song, isPlaying: Boolean, palette: DesktopArtworkPalette, modifier: Modifier) {
    val reduceAnimation by DesktopPlayerSettings.reduceAnimation.collectAsState()
    var angle by remember { mutableStateOf(0f) }
    LaunchedEffect(isPlaying, reduceAnimation) {
        if (!isPlaying || reduceAnimation) return@LaunchedEffect
        var last = 0L
        while (true) withFrameNanos { now ->
            if (last != 0L) angle = (angle + (now - last) / 1_000_000_000f * RECORD_DEG_PER_SEC) % 360f
            last = now
        }
    }
    val arm by animateFloatAsState(if (isPlaying) 0f else -32f, if (DesktopMotion.enabled) tween(700, easing = LinearEasing) else snap(), label = "tonearm")
    Box(modifier) {
        Box(Modifier.fillMaxSize(0.92f).align(Alignment.CenterStart).aspectRatio(1f).shadow(40.dp, CircleShape).clip(CircleShape)) {
            Canvas(Modifier.fillMaxSize().rotate(angle)) {
                drawCircle(Color(0xFF111111))
                val grooves = 26
                for (g in 0 until grooves) {
                    val r = size.minDimension / 2f * (0.38f + 0.6f * g / grooves)
                    drawCircle(Color.White.copy(alpha = if (g % 3 == 0) 0.05f else 0.025f), radius = r, style = Stroke(1f))
                }
                // A glint, so the turning is seen on a plain record too.
                drawArc(
                    Brush.sweepGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.07f), Color.Transparent)),
                    startAngle = -60f,
                    sweepAngle = 70f,
                    useCenter = true,
                )
            }
            DesktopArtwork(
                song.thumbnailUrl,
                Modifier.fillMaxSize(0.40f).align(Alignment.Center).rotate(angle).clip(CircleShape)
                    .border(3.dp, lerp(palette.primary, Color.Black, 0.5f), CircleShape),
                px = 360,
            )
            Box(Modifier.size(10.dp).align(Alignment.Center).clip(CircleShape).background(Color(0xFFDDDDDD)))
        }
        // The tonearm: its pivot at the top right, its head resting near the label's edge.
        Canvas(Modifier.fillMaxSize()) {
            val pivot = Offset(size.width * 0.96f, size.height * 0.04f)
            rotate(arm, pivot) {
                val head = Offset(size.width * 0.70f, size.height * 0.52f)
                drawLine(Color(0xFFBDBDBD), pivot, head, strokeWidth = 7f, cap = StrokeCap.Round)
                drawRoundRect(
                    Color(0xFF8E8E8E),
                    topLeft = Offset(head.x - 12f, head.y - 6f),
                    size = Size(24f, 30f),
                    cornerRadius = CornerRadius(5f, 5f),
                )
                drawCircle(Color(0xFFE0E0E0), radius = 16f, center = pivot)
            }
        }
    }
}

private const val RECORD_DEG_PER_SEC = 200f // 33⅓ rpm

// ---------------------------------------------------------------------------------------------
// The glass dock: everything you press, along the bottom of every TuneTable player.

@Composable
private fun GlassDock(model: DesktopPlayerModel, positionMs: State<Long>, onOpenOutput: () -> Unit, onQueue: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 24.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), shape)
            .padding(horizontal = 18.dp, vertical = 12.dp),
    ) {
        WaveScrubber(model, positionMs)
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth()) {
            Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(
                    Modifier.size(34.dp).desktopPress().clip(CircleShape).clickable(onClick = model.onToggleLike),
                    contentAlignment = Alignment.Center,
                ) {
                    DesktopLikeHeart(
                        model.liked,
                        TuneTableIcons.HeartFilled,
                        TuneTableIcons.Heart,
                        likedTint = Accent.likedRed ?: Accent.Start,
                        tint = Color.White.copy(alpha = 0.8f),
                        size = 18.dp,
                    )
                }
                DockButton(TuneTableIcons.Plus, "Add to playlist", onClick = model.onOpenMenu)
                DockButton(Icons.Rounded.MoreHoriz, "More", onClick = model.onOpenMenu)
            }
            Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DockButton(TuneTableIcons.Shuffle, "Shuffle", tint = if (model.shuffle) Accent.Icon else Color.White.copy(alpha = 0.8f), onClick = model.onToggleShuffle)
                DockButton(Icons.Rounded.SkipPrevious, "Previous", size = 26.dp, enabled = model.hasPrevious, onClick = model.onPrevious)
                Box(
                    Modifier.size(52.dp).desktopPress().shadow(14.dp, CircleShape).clip(CircleShape).background(Color.White).clickable(onClick = model.onPlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (model.isLoading) {
                        CircularProgressIndicator(color = Accent.Start, strokeWidth = 2.5.dp, modifier = Modifier.size(22.dp))
                    } else {
                        DesktopPlayPauseIcon(model.isPlaying, playIconInk(), 28.dp)
                    }
                }
                DockButton(Icons.Rounded.SkipNext, "Next", size = 26.dp, enabled = model.hasNext, onClick = model.onNext)
                DockButton(
                    if (model.repeat == 2) Icons.Rounded.RepeatOne else TuneTableIcons.Repeat,
                    "Repeat",
                    tint = if (model.repeat != 0) Accent.Icon else Color.White.copy(alpha = 0.8f),
                    onClick = model.onCycleRepeat,
                )
            }
            Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    Modifier.clip(RoundedCornerShape(20.dp)).background(Color.White.copy(alpha = 0.08f)).clickable(onClick = onOpenOutput)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Speaker, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(rememberPlayerOutputName(model.accountName), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
                }
                DockButton(TuneTableIcons.Queue, "Up next", onClick = onQueue)
                Icon(Icons.Rounded.VolumeUp, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
                ThinSlider(model.volume, model.onVolumeChange, Modifier.width(96.dp))
            }
        }
    }
}

/** The play button's icon: the accent where it reads on white, dark where it doesn't. */
private fun playIconInk(): Color {
    val ink = Accent.Start
    return if (ink.luminance() > 0.7f || DesktopLook.none) Color(0xFF111111) else ink
}


@Composable
private fun DockButton(
    icon: ImageVector,
    label: String,
    tint: Color = Color.White.copy(alpha = 0.8f),
    size: Dp = 18.dp,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Box(
        Modifier.size(size + 16.dp).desktopPress().clip(CircleShape).clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = 0.3f), modifier = Modifier.size(size)) }
}

@Composable
private fun ThinSlider(value: Float, onChange: (Float) -> Unit, modifier: Modifier) {
    Box(
        modifier.height(18.dp).pointerInput(Unit) {
            detectTapGestures { onChange((it.x / size.width).coerceIn(0f, 1f)) }
        }.pointerInput(Unit) {
            detectHorizontalDragGestures { change, _ ->
                onChange((change.position.x / size.width).coerceIn(0f, 1f))
            }
        }.drawBehind {
            val y = size.height / 2
            drawLine(Color.White.copy(alpha = 0.25f), Offset(0f, y), Offset(size.width, y), strokeWidth = 4f, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(0f, y), Offset(size.width * value, y), strokeWidth = 4f, cap = StrokeCap.Round)
        },
    )
}

/** The scrubber drawn as a waveform: the played part bright, the rest faint. Click to seek. */
@Composable
private fun WaveScrubber(model: DesktopPlayerModel, positionMs: State<Long>) {
    val heights = remember(model.song.videoId) {
        val seed = model.song.videoId.hashCode()
        List(WAVE_BARS) { i ->
            val a = ((seed xor (i * 7919)) * 31 + i * 104729).toUInt().toInt()
            0.25f + (kotlin.math.abs(a) % 75) / 100f
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(formatClock(positionMs.value), color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, modifier = Modifier.width(40.dp))
        Box(
            Modifier
                .weight(1f)
                .height(26.dp)
                .pointerInput(model.durationMs) {
                    detectTapGestures { tap -> if (model.durationMs > 0) model.onSeekFraction((tap.x / size.width).coerceIn(0f, 1f)) }
                }
                .drawBehind {
                    val fraction = if (model.durationMs > 0) positionMs.value.toFloat() / model.durationMs else 0f
                    val step = size.width / WAVE_BARS
                    val bar = step * 0.55f
                    heights.forEachIndexed { i, h ->
                        val x = i * step
                        val barH = size.height * h
                        drawRoundRect(
                            if (x / size.width <= fraction) Color.White else Color.White.copy(alpha = 0.28f),
                            topLeft = Offset(x, (size.height - barH) / 2),
                            size = Size(bar, barH),
                            cornerRadius = CornerRadius(bar / 2),
                        )
                    }
                },
        )
        Text(formatClock(model.durationMs), color = Color.White.copy(alpha = 0.65f), fontSize = 11.sp, modifier = Modifier.width(40.dp).padding(start = 8.dp))
    }
}

private const val WAVE_BARS = 120

private fun formatClock(ms: Long): String {
    val total = ms.coerceAtLeast(0L) / 1000L
    return "%d:%02d".format(total / 60, total % 60)
}

/** Where the song is, kept moving between the engine's reports; read it only where it is drawn. */
@Composable
internal fun rememberLivePosition(position: PlaybackPosition, isPlaying: Boolean, durationMs: Long): State<Long> {
    var now by remember { mutableLongStateOf(System.nanoTime()) }
    LaunchedEffect(isPlaying) {
        while (isPlaying) withFrameNanos { now = System.nanoTime() }
    }
    return remember(position, isPlaying, durationMs) {
        derivedStateOf {
            val elapsed = if (isPlaying && position.sampledAtNanos > 0) ((now - position.sampledAtNanos) / 1_000_000L).coerceAtLeast(0L) else 0L
            (position.positionMs + elapsed).coerceIn(0L, durationMs.coerceAtLeast(0L))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// C: Windows 11 — Fluent: the cover and controls at the left, lyrics and Up next in cards at the right.

@Composable
internal fun BoxScope.Windows11Player(model: DesktopPlayerModel) {
    val haze = remember { HazeState() }
    var outputOpen by remember { mutableStateOf(false) }
    var tab by rememberSaveable { mutableStateOf(PlayerTab.LYRICS) }
    val accent = DesktopAccent
    val positionMs = rememberLivePosition(model.position, model.isPlaying, model.durationMs)
    val palette = rememberDesktopArtworkPalette(model.song.thumbnailUrl)
    Box(
        Modifier.fillMaxSize().background(Color(0xFF202020)).hazeSource(haze).drawBehind {
            drawRect(Brush.radialGradient(listOf(palette.primary.copy(alpha = 0.10f), Color.Transparent), center = Offset(size.width * 0.25f, size.height * 0.3f), radius = size.maxDimension * 0.5f))
        },
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 24.dp)) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight()) {
                val cover = minOf(maxHeight - 260.dp, maxWidth * 0.7f).coerceAtLeast(160.dp)
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth()) {
                        FluentButton(Icons.Rounded.KeyboardArrowDown, "Close", onClick = model.onDismiss)
                    }
                    Spacer(Modifier.weight(1f))
                    Crossfade(model.song.thumbnailUrl, Modifier.desktopGrowFromBar(), animationSpec = DesktopMotion.spec(450), label = "fluentCover") { url ->
                        DesktopArtwork(url, Modifier.size(cover).shadow(24.dp, RoundedCornerShape(8.dp)).clip(RoundedCornerShape(8.dp)), px = 720)
                    }
                    Spacer(Modifier.height(20.dp))
                    DesktopSlideText(model.song.title) { title ->
                        Text(title, fontSize = 24.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        listOfNotNull(model.song.artist, model.song.albumName).joinToString(" · "),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClick = model.onOpenArtist),
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(Modifier.widthIn(max = 460.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(formatClock(positionMs.value), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                        val fraction = if (model.durationMs > 0) positionMs.value.toFloat() / model.durationMs else 0f
                        FluentSlider(fraction.coerceIn(0f, 1f), accent, model.onSeekFraction, Modifier.weight(1f).padding(horizontal = 12.dp))
                        Text(formatClock(model.durationMs), color = Color.White.copy(alpha = 0.65f), fontSize = 12.sp)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FluentButton(TuneTableIcons.Shuffle, "Shuffle", tint = if (model.shuffle) accent else Color.White, onClick = model.onToggleShuffle)
                        FluentButton(Icons.Rounded.SkipPrevious, "Previous", enabled = model.hasPrevious, onClick = model.onPrevious)
                        Box(
                            Modifier.size(50.dp).desktopPress().clip(CircleShape).background(accent).clickable(onClick = model.onPlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            DesktopPlayPauseIcon(model.isPlaying, if (accent.luminance() > 0.55f) Color.Black else Color.White, 26.dp)
                        }
                        FluentButton(Icons.Rounded.SkipNext, "Next", enabled = model.hasNext, onClick = model.onNext)
                        FluentButton(
                            if (model.repeat == 2) Icons.Rounded.RepeatOne else TuneTableIcons.Repeat,
                            "Repeat",
                            tint = if (model.repeat != 0) accent else Color.White,
                            onClick = model.onCycleRepeat,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FluentPill(if (model.liked) TuneTableIcons.HeartFilled else TuneTableIcons.Heart, if (model.liked) "Liked" else "Like", model.onToggleLike)
                        FluentPill(TuneTableIcons.Plus, "Add to", model.onOpenMenu)
                        FluentPill(Icons.Rounded.Speaker, rememberPlayerOutputName(model.accountName)) { outputOpen = true }
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            Spacer(Modifier.width(32.dp))
            Column(Modifier.weight(1f).fillMaxHeight().padding(top = 44.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    PlayerTab.entries.forEach { t ->
                        val on = t == tab
                        Column(
                            Modifier.clip(RoundedCornerShape(4.dp)).clickable { tab = t }.padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(t.label, fontSize = 14.sp, color = if (on) Color.White else Color.White.copy(alpha = 0.65f), fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                            Spacer(Modifier.height(4.dp))
                            Box(Modifier.width(18.dp).height(3.dp).clip(CircleShape).background(if (on) accent else Color.Transparent))
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                FluentCard(Modifier.weight(1f).fillMaxWidth()) {
                    if (tab == PlayerTab.LYRICS) {
                        FluentLyrics(model, positionMs, accent)
                    } else {
                        FluentQueue(model, accent, model.queue.drop(model.queueIndex.coerceAtLeast(0)).take(60), Modifier.fillMaxSize())
                    }
                }
                if (tab == PlayerTab.LYRICS) {
                    Spacer(Modifier.height(10.dp))
                    FluentCard(Modifier.fillMaxWidth()) {
                        Column {
                            Text("Up next", fontSize = 12.sp, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(bottom = 6.dp))
                            FluentQueue(model, accent, model.queue.drop(model.queueIndex.coerceAtLeast(0)).take(2), Modifier.height(112.dp))
                        }
                    }
                }
            }
        }
    }
    if (outputOpen) {
        PlayerOutputSheets(hazeState = haze, accountName = model.accountName, isPlaying = model.isPlaying, onDismiss = { outputOpen = false })
    }
}

@Composable
private fun FluentCard(modifier: Modifier, content: @Composable () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.045f))
            .border(1.dp, Color.White.copy(alpha = 0.07f), RoundedCornerShape(8.dp))
            .padding(16.dp),
    ) { content() }
}

@Composable
private fun FluentLyrics(model: DesktopPlayerModel, positionMs: State<Long>, accent: Color) {
    val lines = model.lyrics.orEmpty().filterNot { it.isGap }
    if (lines.isEmpty()) {
        Text(if (model.lyricsLoading) "Finding the lyrics…" else "No lyrics for this one", color = Color.White.copy(alpha = 0.6f), fontSize = 18.sp)
        return
    }
    val current by remember(lines) { derivedStateOf { currentLine(lines, positionMs.value) } }
    val listState = rememberLazyListState()
    val motion = DesktopMotion.enabled
    LaunchedEffect(current) {
        if (current > 2) { if (motion) listState.animateScrollToItem(current - 2) else listState.scrollToItem(current - 2) }
    }
    LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxSize()) {
        itemsIndexed(lines, key = { i, l -> "$i:${l.timeMs}" }) { i, line ->
            Text(
                line.text,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = when {
                    i == current -> accent
                    current >= 0 -> Color.White.copy(alpha = 0.55f)
                    else -> Color.White.copy(alpha = 0.85f)
                },
                modifier = Modifier.clip(RoundedCornerShape(4.dp)).clickable(enabled = line.timeMs > 0 && model.durationMs > 0) {
                    model.onSeekFraction(line.timeMs.toFloat() / model.durationMs)
                },
            )
        }
    }
}

@Composable
private fun FluentQueue(model: DesktopPlayerModel, accent: Color, songs: List<Song>, modifier: Modifier) {
    val start = model.queueIndex.coerceAtLeast(0)
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(songs, key = { i, s -> "${start + i}:${s.videoId}" }) { i, song ->
            val playing = i == 0
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (playing) Color.White.copy(alpha = 0.06f) else Color.Transparent)
                    .clickable { model.onJumpTo(start + i) }
                    .padding(vertical = 6.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(3.dp).height(18.dp).clip(CircleShape).background(if (playing) accent else Color.Transparent))
                Spacer(Modifier.width(8.dp))
                DesktopArtwork(song.thumbnailUrl, Modifier.size(36.dp).clip(RoundedCornerShape(4.dp)), px = ROW_ART_PX)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artist, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                song.durationText?.let { Text(it, fontSize = 12.sp, color = Color.White.copy(alpha = 0.6f)) }
            }
        }
    }
}

@Composable
private fun FluentButton(icon: ImageVector, label: String, tint: Color = Color.White, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(38.dp).desktopPress().clip(RoundedCornerShape(6.dp)).desktopHoverWash().clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (enabled) tint else tint.copy(alpha = 0.35f), modifier = Modifier.size(20.dp)) }
}

@Composable
private fun FluentPill(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(
        Modifier
            .desktopPress()
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(4.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 140.dp))
    }
}

/** Windows' own slider: a thin track filled in the accent and a round thumb with an accent centre. */
@Composable
private fun FluentSlider(value: Float, accent: Color, onChange: (Float) -> Unit, modifier: Modifier) {
    Box(
        modifier
            .height(22.dp)
            .pointerInput(Unit) { detectTapGestures { onChange((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures { change, _ -> onChange((change.position.x / size.width).coerceIn(0f, 1f)) }
            }
            .drawBehind {
                val y = size.height / 2
                val x = size.width * value
                drawLine(Color.White.copy(alpha = 0.3f), Offset(0f, y), Offset(size.width, y), strokeWidth = 4f, cap = StrokeCap.Round)
                drawLine(accent, Offset(0f, y), Offset(x, y), strokeWidth = 4f, cap = StrokeCap.Round)
                drawCircle(Color(0xFF454545), radius = 10.dp.toPx(), center = Offset(x, y))
                drawCircle(Color.White.copy(alpha = 0.12f), radius = 10.dp.toPx(), center = Offset(x, y), style = Stroke(1f))
                drawCircle(accent, radius = 5.dp.toPx(), center = Offset(x, y))
            },
    )
}
