package com.darkvoidz.tunetable.ui.screens

import androidx.compose.ui.graphics.Color
import com.darkvoidz.tunetable.ui.theme.glassCoverShape
import com.darkvoidz.tunetable.ui.theme.glassTitle
import com.darkvoidz.tunetable.ui.theme.glassFill
import com.darkvoidz.tunetable.ui.components.WordSafeText
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.foundation.background
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.ui.theme.panoramaFeather
import com.darkvoidz.tunetable.ui.theme.LocalPanorama
import com.darkvoidz.tunetable.ui.theme.panoramaCorners
import com.darkvoidz.tunetable.ui.theme.accentFill
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.darkvoidz.tunetable.ui.theme.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.ROW_ART_PX
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.artworkAt
import com.darkvoidz.tunetable.sharedui.resources.*
import com.darkvoidz.tunetable.ui.components.PAGE_GUTTER
import com.darkvoidz.tunetable.ui.components.SearchPlayingBars
import com.darkvoidz.tunetable.ui.components.contextClick
import com.darkvoidz.tunetable.ui.components.longPressMenuClickable
import com.darkvoidz.tunetable.ui.theme.Accent
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.time.LocalTime

/** What Home's chips narrow the feed to. */
enum class HomeFilter(val label: StringResource, val icon: ImageVector) {
    ALL(Res.string.home_filter_all, Icons.Rounded.GridView),
    SONGS(Res.string.home_filter_songs, Icons.Rounded.MusicNote),
    VIDEOS(Res.string.home_filter_videos, Icons.Rounded.SmartDisplay),
    MIXES(Res.string.home_filter_mixes, Icons.Rounded.Autorenew),
    ;

    /** Whether [item] belongs under this chip. */
    fun keeps(item: ShelfItem): Boolean = when (this) {
        ALL -> true
        SONGS -> item.videoId != null && !item.isVideo
        VIDEOS -> item.isVideo
        // YouTube's own mixes: radio playlists, whose ids start "RD".
        MIXES -> item.browseId?.let { it.startsWith("RD") || it.startsWith("VLRD") } == true
    }
}

/** Every shelf narrowed to [filter], dropping any it leaves empty. */
internal fun List<HomeShelf>.filteredBy(filter: HomeFilter): List<HomeShelf> =
    if (filter == HomeFilter.ALL) {
        this
    } else {
        mapNotNull { shelf ->
            shelf.items.filter(filter::keeps).takeIf { it.isNotEmpty() }?.let { shelf.copy(items = it) }
        }
    }

/**
 * The top of Home: the time of day in the accent over "Welcome back", with the
 * Replay year story's button beside them when there is a year to tell.
 */
@Composable
internal fun HomeGreeting(replayYear: ReplayYearBadge?) {
    val greeting = remember {
        when (LocalTime.now().hour) {
            in 5..11 -> Res.string.good_morning
            in 12..16 -> Res.string.good_afternoon
            else -> Res.string.good_evening
        }
    }
    val panorama = LocalPanorama.current
    if (panorama.on) {
        // Panorama: the greeting huge, thin and lowercase, running off the right edge —
        // unless the page's name is already up there in the shell's header.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .panoramaFeather()
                // Room under the big words, so the header doesn't read as one block (#15).
                .padding(start = PAGE_GUTTER, top = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                stringResource(greeting).lowercase(),
                fontSize = if (panorama.headerShown) 26.sp else 56.sp,
                fontWeight = FontWeight.W200,
                letterSpacing = if (panorama.headerShown) (-0.4).sp else (-1.6).sp,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                modifier = Modifier.weight(1f),
            )
            if (replayYear != null) {
                ReplayYearButton(replayYear, height = 30.dp)
                Spacer(Modifier.width(PAGE_GUTTER))
            }
        }
        return
    }
    if (panorama.glass) {
        // Glass: the greeting huge and heavy, its last word in the accent.
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                glassTitle(stringResource(greeting), MaterialTheme.colorScheme.primary),
                fontSize = 40.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = (-1.4).sp,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f),
            )
            if (replayYear != null) ReplayYearButton(replayYear, height = 30.dp)
        }
        return
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(greeting),
                style = MaterialTheme.typography.titleSmall.copy(brush = Accent.headlineBrush),
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                stringResource(Res.string.welcome_back),
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
        if (replayYear != null) ReplayYearButton(replayYear, height = 30.dp)
    }
}

/**
 * The chips that narrow the feed — the selected one filled with the accent —
 * and, last in the row, Your playlists: a chip that opens them rather than a
 * filter, where a full-width button used to sit under the row.
 */
@Composable
internal fun HomeFilterChips(
    selected: HomeFilter,
    onSelect: (HomeFilter) -> Unit,
    /** Left out while Home hides its videos, when the chip would only ever open an empty page. */
    showVideos: Boolean = true,
    /** Your playlists; null leaves its chip out. */
    onOpenPlaylists: (() -> Unit)? = null,
) {
    // Panorama spaces them off the greeting above and the first shelf below (#15).
    val panorama = LocalPanorama.current.on
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(
                start = PAGE_GUTTER,
                end = PAGE_GUTTER,
                top = if (panorama) 12.dp else 4.dp,
                bottom = if (panorama) 14.dp else 4.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        HomeFilter.entries.filter { showVideos || it != HomeFilter.VIDEOS }.forEach { filter ->
            HomeChip(filter.icon, stringResource(filter.label), on = filter == selected) { onSelect(filter) }
        }
        if (onOpenPlaylists != null) {
            HomeChip(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(Res.string.home_filter_playlists), on = false, onClick = onOpenPlaylists)
        }
    }
}

/** One of Home's chips: an icon and its name, filled with the accent while [on]. */
@Composable
private fun HomeChip(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    if (LocalPanorama.current.on) {
        // Panorama: a square outline, filled white while on, the label alone in lowercase.
        val ink = MaterialTheme.colorScheme.onBackground
        Text(
            label.lowercase(),
            fontSize = 14.sp,
            fontWeight = FontWeight.W400,
            color = if (on) MaterialTheme.colorScheme.background else ink,
            maxLines = 1,
            modifier = Modifier
                .then(if (on) Modifier.background(ink) else Modifier)
                .border(1.5.dp, ink.copy(alpha = if (on) 1f else 0.35f))
                .clickable(onClick = onClick)
                .padding(horizontal = 13.dp, vertical = 7.dp),
        )
        return
    }
    if (LocalPanorama.current.glass) {
        // Glass: a frosted pill, tinted with the accent while on.
        Row(
            modifier = Modifier
                .glassFill(CircleShape, tinted = on)
                .clickable(onClick = onClick)
                .padding(start = 11.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        }
        return
    }
    val content = if (on) Accent.OnFill else MaterialTheme.colorScheme.onSurface
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .then(if (on) Modifier.accentFill(CircleShape) else Modifier.background(MaterialTheme.colorScheme.surfaceVariant))
            .clickable(onClick = onClick)
            .padding(start = 11.dp, end = 13.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(17.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = content,
            maxLines = 1,
        )
    }
}

/** The album or playlist to jump back into: its name and a picture for it. */
data class JumpBackIn(val title: String, val thumbnailUrl: String?)

/**
 * The album or playlist the latest song was played from, as a card washed in
 * the accent: tap it, or its arrow, to open that page again.
 */
@Composable
internal fun JumpBackInCard(target: JumpBackIn, onOpen: () -> Unit) {
    if (LocalPanorama.current.on) {
        PanoramaJumpBackIn(target, onOpen)
        return
    }
    val shape = panoramaCorners(18.dp)
    Row(
        modifier = Modifier
            .padding(horizontal = PAGE_GUTTER, vertical = 8.dp)
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .background(
                Brush.linearGradient(
                    listOf(Accent.Start.copy(alpha = 0.40f), Accent.End.copy(alpha = 0.32f)),
                ),
            )
            .clickable(onClick = onOpen)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = target.thumbnailUrl.artworkAt(ROW_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(72.dp)
                .clip(panoramaCorners(10.dp))
                .background(MaterialTheme.colorScheme.surface),
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                stringResource(Res.string.jump_back_in),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
            )
            Text(
                target.title,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .accentFill(CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = Accent.OnFill,
                modifier = Modifier.size(24.dp),
            )
        }
    }
}

/**
 * Panorama's Jump back in: the cover fills a square banner, fading into the
 * page on the left, with the name huge and thin over it and a round outlined
 * arrow. The whole banner opens the page again.
 */
@Composable
private fun PanoramaJumpBackIn(target: JumpBackIn, onOpen: () -> Unit) {
    val page = MaterialTheme.colorScheme.background
    val ink = MaterialTheme.colorScheme.onBackground
    Box(
        modifier = Modifier
            .padding(horizontal = PAGE_GUTTER, vertical = 10.dp)
            .fillMaxWidth()
            .height(JUMP_BANNER_HEIGHT)
            .clipToBounds()
            .clickable(onClick = onOpen),
    ) {
        AsyncImage(
            model = target.thumbnailUrl.artworkAt(JUMP_BANNER_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface),
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to page.copy(alpha = 0.94f),
                        0.35f to page.copy(alpha = 0.88f),
                        1f to page.copy(alpha = 0.15f),
                    ),
                ),
        )
        Text(
            stringResource(Res.string.jump_back_in).lowercase(),
            fontSize = 12.sp,
            letterSpacing = 0.6.sp,
            color = ink.copy(alpha = 0.65f),
            modifier = Modifier.align(Alignment.TopStart).padding(14.dp),
        )
        Row(
            modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                target.title,
                fontSize = 36.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.ExtraLight,
                color = ink,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier.size(42.dp).border(1.5.dp, ink, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

private val JUMP_BANNER_HEIGHT = 150.dp
private const val JUMP_BANNER_ART_PX = 720

/** Recently played as a two-column grid of tiles: the cover, then the title. */
@Composable
internal fun RecentlyPlayedGrid(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    isCurrent: (ShelfItem) -> Boolean,
    isPlaying: Boolean,
) {
    if (LocalPanorama.current.on) {
        PanoramaMosaic(items, onItemClick, onItemLongPress, isCurrent, isPlaying)
        return
    }
    Column(Modifier.padding(bottom = 18.dp)) {
        Text(
            stringResource(Res.string.recently_played),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 14.dp, bottom = 10.dp),
        )
        Column(
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.take(RECENT_GRID_TILES).chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { item ->
                        RecentTile(
                            item = item,
                            onClick = { onItemClick(item) },
                            onLongPress = onItemLongPress?.let { { it(item) } },
                            playing = isCurrent(item) && isPlaying,
                            current = isCurrent(item),
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun RecentTile(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
    playing: Boolean,
    current: Boolean,
    modifier: Modifier,
) {
    val glass = LocalPanorama.current.glass
    val shape = if (glass) androidx.compose.foundation.shape.RoundedCornerShape(16.dp) else panoramaCorners(8.dp)
    // Neon lights the tile of the song that's on: an accent outline and a
    // soft glow of the same colour.
    val outline = Accent.Outline?.takeIf { current }
    Row(
        modifier = modifier
            .height(RECENT_TILE_HEIGHT)
            .then(
                if (outline != null) {
                    Modifier.shadow(10.dp, shape, ambientColor = outline, spotColor = outline)
                } else {
                    Modifier
                },
            )
            .then(if (glass) Modifier.glassFill(shape, tinted = current) else Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant))
            .then(if (outline != null) Modifier.border(Accent.OutlineWidth, outline, shape) else Modifier)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(RECENT_TILE_HEIGHT)) {
            AsyncImage(
                model = item.thumbnailUrl.artworkAt(ROW_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(RECENT_TILE_HEIGHT)
                    .background(MaterialTheme.colorScheme.surface),
            )
            if (playing) SearchPlayingBars(Modifier.align(Alignment.Center))
        }
        // Shrinks rather than split a long word ("Photograp / h") at big font sizes.
        WordSafeText(
            item.title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).padding(horizontal = 10.dp),
        )
    }
}

/**
 * Panorama's Recently played: Zune's tile mosaic. The first cover big, two tiles by two,
 * with its name set on it; the rest as plain square covers beside and under it, three
 * across. Nine tiles' worth at most: the big one and up to five small.
 */
@Composable
private fun PanoramaMosaic(
    items: List<ShelfItem>,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
    isCurrent: (ShelfItem) -> Boolean,
    isPlaying: Boolean,
) {
    val shown = items.take(MOSAIC_TILES)
    if (shown.isEmpty()) return
    Column(Modifier.padding(bottom = 10.dp)) {
        Text(
            stringResource(Res.string.recently_played).lowercase(),
            style = PanoramaSectionStyle,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .padding(start = PAGE_GUTTER, end = PAGE_GUTTER, top = 14.dp, bottom = 10.dp)
                .panoramaFeather(),
        )
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = PAGE_GUTTER)
                .panoramaFeather(),
        ) {
            val gap = MOSAIC_GAP
            val tile = (maxWidth - gap * 2) / 3
            val big = tile * 2 + gap
            @Composable
            fun Tile(index: Int, size: androidx.compose.ui.unit.Dp, named: Boolean) {
                val item = shown.getOrNull(index)
                if (item == null) {
                    Spacer(Modifier.size(size))
                    return
                }
                MosaicTile(
                    item = item,
                    size = size,
                    named = named,
                    playing = isCurrent(item) && isPlaying,
                    onClick = { onItemClick(item) },
                    onLongPress = onItemLongPress?.let { { it(item) } },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    // The big tile turns over now and then to another recent
                    // cover, from past the six on show; the first is where it starts.
                    val pool = remember(items) { (listOf(shown[0]) + items.drop(MOSAIC_TILES).take(3)) }
                    FlippingMosaicTile(
                        pool = pool,
                        size = big,
                        isCurrent = isCurrent,
                        isPlaying = isPlaying,
                        onItemClick = onItemClick,
                        onItemLongPress = onItemLongPress,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                        Tile(1, tile, named = false)
                        Tile(2, tile, named = false)
                    }
                }
                if (shown.size > 3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        Tile(3, tile, named = false)
                        Tile(4, tile, named = false)
                        Tile(5, tile, named = false)
                    }
                }
            }
        }
    }
}

/**
 * The mosaic's big tile: every few seconds it turns over on its upright edge
 * to the next cover in [pool]. Only the turn itself animates, about half a
 * second in every seven, and only while the app is on screen and motion is on.
 */
@Composable
private fun FlippingMosaicTile(
    pool: List<ShelfItem>,
    size: androidx.compose.ui.unit.Dp,
    isCurrent: (ShelfItem) -> Boolean,
    isPlaying: Boolean,
    onItemClick: (ShelfItem) -> Unit,
    onItemLongPress: ((ShelfItem) -> Unit)?,
) {
    val motion = com.darkvoidz.tunetable.ui.theme.LocalPanorama.current.motion
    var index by remember(pool) { androidx.compose.runtime.mutableIntStateOf(0) }
    val turn = remember { androidx.compose.animation.core.Animatable(0f) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    if (motion && pool.size > 1) {
        androidx.compose.runtime.LaunchedEffect(pool, lifecycle) {
            lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
                // A turn cut off halfway (the app left, or the covers changed)
                // would leave the tile standing on its edge: always settle flat.
                turn.snapTo(0f)
                try {
                    while (true) {
                        kotlinx.coroutines.delay(FLIP_EVERY_MS)
                        turn.animateTo(90f, androidx.compose.animation.core.tween(FLIP_HALF_MS))
                        index = (index + 1) % pool.size
                        turn.snapTo(-90f)
                        turn.animateTo(0f, androidx.compose.animation.core.tween(FLIP_HALF_MS))
                    }
                } finally {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { turn.snapTo(0f) }
                }
            }
        }
    } else {
        androidx.compose.runtime.LaunchedEffect(Unit) { turn.snapTo(0f) }
    }
    val item = pool[index.coerceIn(0, pool.lastIndex)]
    Box(
        Modifier.graphicsLayer {
            rotationY = turn.value
            cameraDistance = 12f * density
        },
    ) {
        MosaicTile(
            item = item,
            size = size,
            named = true,
            playing = isCurrent(item) && isPlaying,
            onClick = { onItemClick(item) },
            onLongPress = onItemLongPress?.let { { it(item) } },
        )
    }
}

private const val FLIP_EVERY_MS = 7000L
private const val FLIP_HALF_MS = 280

/** One square cover of the mosaic; the big one carries its name over a soft shade. */
@Composable
private fun MosaicTile(
    item: ShelfItem,
    size: androidx.compose.ui.unit.Dp,
    named: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)?,
) {
    Box(
        Modifier
            .size(size)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .contextClick(onLongPress),
    ) {
        AsyncImage(
            model = item.thumbnailUrl.artworkAt(if (named) 720 else 360),
            contentDescription = item.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (named) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        androidx.compose.ui.graphics.Brush.verticalGradient(
                            0.45f to androidx.compose.ui.graphics.Color.Transparent,
                            1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.72f),
                        ),
                    ),
            )
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    item.title.lowercase(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.W300,
                    lineHeight = 26.sp,
                    color = androidx.compose.ui.graphics.Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.subtitle.isNotBlank()) {
                    Text(
                        item.subtitle.lowercase(),
                        fontSize = 13.sp,
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.75f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (playing) SearchPlayingBars(Modifier.align(Alignment.Center))
    }
}

private const val MOSAIC_TILES = 6
private val MOSAIC_GAP = 4.dp

/** How many tiles Recently played shows: three rows of two. */
private const val RECENT_GRID_TILES = 6

private val RECENT_TILE_HEIGHT = 54.dp
