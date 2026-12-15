package com.darkvoidz.tunetable.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.LocalContentColor
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import com.darkvoidz.tunetable.ui.theme.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.artworkAt
import com.darkvoidz.tunetable.data.model.HEADER_ART_PX
import com.darkvoidz.tunetable.data.model.CARD_ART_PX
import com.darkvoidz.tunetable.data.stats.ListeningStats
import com.darkvoidz.tunetable.data.stats.RankedEntry
import com.darkvoidz.tunetable.data.stats.ReplayPeriod
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentFill
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.fillMaxHeight
import com.darkvoidz.tunetable.ui.components.TopBarContentGap
import androidx.compose.runtime.collectAsState
import com.darkvoidz.tunetable.data.settings.VinylPreset
import com.darkvoidz.tunetable.data.settings.VinylSettings
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.zIndex

// ---- Home ----------------------------------------------------------------

/** The two Home cards into the record room: Crate digging and Your shelf. */
@Composable
fun RecordRoomCards(onOpenCrate: () -> Unit, onOpenShelf: () -> Unit, crateArt: List<String?>) {
    // Only in Turntable mode, with its Home cards switch on. Checked here, so
    // Home itself needn't know: off, the cards take no room at all.
    val shown by com.darkvoidz.tunetable.data.settings.AppSettings.recordRoomShown.collectAsStateWithLifecycle()
    if (!shown) return
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        RoomCard(
            label = stringResource(R.string.crate_digging),
            title = stringResource(R.string.crate_digging_card),
            onClick = onOpenCrate,
            modifier = Modifier.weight(1f),
        ) {
            // A fanned handful of the crate's own sleeves.
            crateArt.take(3).forEachIndexed { i, url ->
                AsyncImage(
                    model = url?.artworkAt(CARD_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = (-2 - i * 12).dp, y = (-2 - i * 5).dp)
                        .size(46.dp)
                        .rotate(10f - i * 9f)
                        .shadow(6.dp, RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF333333)),
                )
            }
        }
        RoomCard(
            label = stringResource(R.string.record_shelf),
            title = stringResource(R.string.record_shelf_card),
            onClick = onOpenShelf,
            modifier = Modifier.weight(1f),
        ) {
            Row(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 2.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                listOf(
                    Color(0xFFE76F51) to 40, Color(0xFF2A9D8F) to 46, Color(0xFFE9C46A) to 38,
                    Color(0xFF8E7DBE) to 48, Color(0xFFF4A261) to 42,
                ).forEach { (c, h) ->
                    Box(Modifier.width(8.dp).height(h.dp).clip(RoundedCornerShape(2.dp)).background(c))
                }
            }
        }
    }
}

@Composable
private fun RoomCard(
    label: String,
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    art: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
    Box(
        modifier
            .height(150.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.linearGradient(
                    listOf(Accent.Start.copy(alpha = 0.22f), MaterialTheme.colorScheme.surfaceVariant),
                ),
            )
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        art()
        Column(Modifier.fillMaxWidth(0.68f)) {
            Text(
                label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.2.sp,
                color = Accent.Icon,
            )
            Spacer(Modifier.height(4.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 3, color = MaterialTheme.colorScheme.onSurface)
        }
    }
    }
}

// ---- Crate digging ---------------------------------------------------------

/**
 * Recommendations as a crate of records: one sleeve pulled out at a time, the
 * next few standing behind it. Flick up for the next, down for the one before.
 */
@Composable
fun CrateDiggingPage(
    items: List<ShelfItem>,
    onOpen: (ShelfItem) -> Unit,
    onPlay: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    isPlaying: Boolean = false,
    onTogglePause: () -> Unit = {},
    /** Whether a record is in the library; null while not known yet. */
    saved: (String) -> Boolean? = { null },
    onLoadSaved: (String) -> Unit = {},
    onToggleSaved: (String) -> Unit = {},
    /** The release the player is playing from, so its record can show as spinning. */
    playingFrom: String? = null,
    /** Fetches Home's feed afresh — ↻ on the For you crate. */
    onRefreshForYou: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var source by remember { mutableStateOf(CrateMemory.source) }
    // Each source's crate as last fetched; For you is Home's feed itself.
    var fetched by remember { mutableStateOf(CrateMemory.fetched) }
    var loading by remember { mutableStateOf(false) }
    val base: List<ShelfItem>? = if (source == CrateSource.FOR_YOU) items else fetched[source]
    fun fetch(s: CrateSource) {
        loading = true
        scope.launch {
            val list = runCatching { CrateSources.load(s, items) }.getOrDefault(emptyList())
            fetched = fetched + (s to list)
            CrateMemory.fetched = fetched
            CrateMemory.index = 0
            CrateMemory.forItems = list.map { it.browseId }
            loading = false
        }
    }
    // "Made for vinyl" follows the Vinyl Sound in use: a new kind of sound
    // fills the crate again.
    val vinylMood = CrateSources.vinylMood(VinylSettings.preset.collectAsState().value)
    LaunchedEffect(source, vinylMood) {
        CrateMemory.source = source
        val staleVinyl = source == CrateSource.VINYL && CrateMemory.vinylMood != vinylMood
        if (source != CrateSource.FOR_YOU && (fetched[source] == null || staleVinyl)) {
            if (source == CrateSource.VINYL) CrateMemory.vinylMood = vinylMood
            fetch(source)
        }
    }
    // Once ever: playing a record from "Made for vinyl" with Vinyl Sound off
    // suggests trying it.
    var hint by remember { mutableStateOf(false) }
    LaunchedEffect(hint) { if (hint) { kotlinx.coroutines.delay(6_000); hint = false } }
    val play: (ShelfItem) -> Unit = { item ->
        onPlay(item)
        if (source == CrateSource.VINYL && VinylSettings.preset.value == VinylPreset.OFF && VinylSettings.takeVinylCrateHint()) {
            hint = true
        }
    }
    // Shuffled on request, and kept shuffled for the session until the crate
    // itself changes — see [CrateMemory.shuffled].
    var order by remember(base) {
        mutableStateOf(
            when {
                base == null -> emptyList()
                CrateMemory.shuffledFrom == base.map { it.browseId } && CrateMemory.shuffled.isNotEmpty() -> CrateMemory.shuffled
                else -> base
            },
        )
    }
    // A fresh crate from the same place: Home's feed fetched again for For
    // you (shuffled meanwhile, so something changes at once), a new fetch for
    // the rest.
    val refresh: () -> Unit = {
        if (source == CrateSource.FOR_YOU) {
            onRefreshForYou()
            order = items.shuffled()
            CrateMemory.shuffledFrom = items.map { it.browseId }
            CrateMemory.shuffled = order
            CrateMemory.index = 0
            CrateMemory.forItems = order.map { it.browseId }
        } else {
            fetch(source)
        }
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Sideways there is little height to spare: see [sideBars].
            val landscape = maxWidth > maxHeight
            val top = contentPadding.calculateTopPadding()
            val soundRow = if (source == CrateSource.VINYL) CRATE_SOUND_ROW_HEIGHT else 0.dp
            val shuffle: () -> Unit = {
                val from = base.orEmpty()
                order = from.shuffled()
                CrateMemory.shuffledFrom = from.map { it.browseId }
                CrateMemory.shuffled = order
                CrateMemory.index = 0
                CrateMemory.forItems = order.map { it.browseId }
            }
            val bars: @Composable () -> Unit = {
                CrateSourceBar(
                    source = source,
                    onSource = { if (it != source) source = it },
                    onRefresh = refresh,
                    compact = landscape,
                )
                if (source == CrateSource.VINYL) CrateSoundRow(compact = landscape)
            }
            // Sideways, with records to show, the chips go at the top of the
            // details column beside the crate; otherwise across the top.
            val sideBars = landscape && !loading && base != null && order.isNotEmpty()
            val inner = if (sideBars) {
                PaddingValues(
                    top = top - TopBarContentGap,
                    bottom = minOf(contentPadding.calculateBottomPadding(), CRATE_LANDSCAPE_BOTTOM),
                )
            } else {
                PaddingValues(top = top + CRATE_PICKER_HEIGHT + soundRow, bottom = contentPadding.calculateBottomPadding())
            }
            when {
                loading || base == null -> Box(Modifier.fillMaxSize().padding(inner), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
                order.isEmpty() -> Box(Modifier.fillMaxSize().padding(inner).padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(if (source == CrateSource.FOR_YOU) R.string.crate_empty else R.string.crate_source_empty),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                else -> CrateBody(
                    order, onOpen, play, inner, isPlaying, onTogglePause,
                    saved = saved, onLoadSaved = onLoadSaved, onToggleSaved = onToggleSaved, playingFrom = playingFrom,
                    onDigMore = refresh,
                    onShuffle = shuffle,
                    sideHeader = if (sideBars) bars else null,
                )
            }
            if (!sideBars) Column(Modifier.padding(top = top)) { bars() }
            if (hint) {
                // "Try it with Vinyl Sound ☕" — tap to turn it on.
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = contentPadding.calculateBottomPadding() + 16.dp, start = 24.dp, end = 24.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { VinylSettings.turnOn(); hint = false }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        stringResource(R.string.crate_vinyl_hint),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Text(stringResource(R.string.crate_vinyl_hint_action), color = Accent.Icon, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CrateBody(
    items: List<ShelfItem>,
    onOpen: (ShelfItem) -> Unit,
    onPlay: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    isPlaying: Boolean,
    onTogglePause: () -> Unit,
    saved: (String) -> Boolean?,
    onLoadSaved: (String) -> Unit,
    onToggleSaved: (String) -> Unit,
    playingFrom: String?,
    onDigMore: () -> Unit,
    onShuffle: () -> Unit,
    /** Landscape: the source chips, drawn at the top of the details column. */
    sideHeader: (@Composable () -> Unit)? = null,
) {
    var started by remember { mutableStateOf<String?>(null) }
    // Where you were in the crate, kept for the whole session: opening an
    // album leaves this page, and coming back used to start from the top.
    var index by remember(items) {
        mutableIntStateOf(if (CrateMemory.forItems == items.map { it.browseId }) CrateMemory.index else 0)
    }
    LaunchedEffect(index, items) {
        CrateMemory.forItems = items.map { it.browseId }
        CrateMemory.index = index
    }
    val drag = remember { Animatable(0f) }
    // How far the record peeks out of the sleeve: back inside for a new
    // sleeve, then sliding out once the sleeve has nearly settled.
    val peek = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val current = items[index.coerceIn(0, items.lastIndex)]
    val step: (Int) -> Unit = { by -> index = (index + by).coerceIn(0, items.lastIndex) }
    LaunchedEffect(current.browseId) { current.browseId?.let(onLoadSaved) }
    // This record is the one playing: its record slides the rest of the way
    // out of the sleeve and stays out while it plays.
    val spinningThis = isPlaying && current.browseId != null &&
        (started == current.browseId || playingFrom == current.browseId)
    val out by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (spinningThis) 1f else 0f,
        // One smooth glide over about a second, in step with the spin-up.
        animationSpec = androidx.compose.animation.core.tween(1_100, easing = androidx.compose.animation.core.FastOutSlowInEasing),
        label = "record out",
    )

    Box(Modifier.fillMaxSize()) {
    CrateGlow(current.thumbnailUrl)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .padding(contentPadding),
    ) {
        // As big as the height leaves room for under it: title, buttons, hint.
        // Small enough that, slid fully out while playing, the whole record
        // stays on the screen: the pair is then about 1.63 sleeves wide.
        // Turned sideways, the crate goes on the left and its details on the right.
        val landscape = maxWidth > maxHeight
        val side = if (landscape) {
            minOf((maxWidth / 2 - 24.dp) / 1.63f, maxHeight - CRATE_EXTRA - 12.dp, 300.dp).coerceAtLeast(96.dp)
        } else {
            minOf((maxWidth - 24.dp) / 1.63f, maxHeight - CRATE_EXTRA - 192.dp, 300.dp).coerceAtLeast(140.dp)
        }
        val art: @Composable (Modifier) -> Unit = { m ->
            Box(
                m
                    .fillMaxWidth()
                    .height(side + CRATE_EXTRA)
                    .pointerInput(items.size, side) {
                        // A flick carries the sleeve on out of the way it was
                        // going, then the next one rises out of the crate (or
                        // the one before drops back in from above) and settles.
                        val settle = spring<Float>(dampingRatio = 0.8f, stiffness = Spring.StiffnessMediumLow)
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    val d = drag.value
                                    val by = when {
                                        d < -CRATE_FLICK.toPx() && index < items.lastIndex -> 1
                                        d > CRATE_FLICK.toPx() && index > 0 -> -1
                                        else -> 0
                                    }
                                    if (by == 0) {
                                        drag.animateTo(0f, settle)
                                        return@launch
                                    }
                                    val away = side.toPx() * 0.9f
                                    drag.animateTo(
                                        if (by == 1) -away else away,
                                        androidx.compose.animation.core.tween(150, easing = androidx.compose.animation.core.FastOutLinearInEasing),
                                    )
                                    peek.snapTo(0f)
                                    step(by)
                                    drag.snapTo(if (by == 1) away * 0.55f else -away * 0.55f)
                                    launch {
                                        kotlinx.coroutines.delay(220)
                                        peek.animateTo(1f, androidx.compose.animation.core.tween(650, easing = androidx.compose.animation.core.FastOutSlowInEasing))
                                    }
                                    drag.animateTo(0f, settle)
                                }
                            },
                            onDragCancel = { scope.launch { drag.animateTo(0f, settle) } },
                        ) { change, amount ->
                            change.consume()
                            // A little slower than the finger, like a sleeve with some weight.
                            scope.launch { drag.snapTo(drag.value + amount * 0.6f) }
                        }
                    },
                contentAlignment = Alignment.TopCenter,
            ) {
                // The next records, standing in the crate: a little wider than
                // the one pulled out above them, so their edges show either side
                // of it and their tops between it and the crate's lip.
                for (behind in 3 downTo 1) {
                    val item = items.getOrNull(index + behind) ?: continue
                    AsyncImage(
                        model = item.thumbnailUrl?.artworkAt(CARD_ART_PX),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        // Only its top shows; the rest is cut off inside the
                        // crate rather than hanging out under it.
                        alignment = Alignment.TopCenter,
                        modifier = Modifier
                            .padding(top = side * 0.5f + (34 - behind * 12).dp)
                            .size(
                                width = side * (1.14f - behind * 0.04f),
                                height = minOf(side * (1.14f - behind * 0.04f), side * 0.5f + CRATE_EXTRA - (34 - behind * 12).dp - 12.dp),
                            )
                            .graphicsLayer { alpha = 1f - (behind - 1) * 0.12f }
                            .shadow(10.dp, RoundedCornerShape(8.dp))
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF2A2A2A)),
                    )
                }
                // The crate, in front of them: a hand-hole at the top, the
                // count at the bottom.
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .height(CRATE_BOX_HEIGHT)
                        .shadow(12.dp, RoundedCornerShape(14.dp))
                        .clip(RoundedCornerShape(14.dp))
                        .background(Brush.verticalGradient(listOf(Color(0xFF6B4423), Color(0xFF4A2E17)))),
                ) {
                    // The top edge catching the light.
                    Box(Modifier.fillMaxWidth().height(2.dp).background(Color.White.copy(alpha = 0.14f)))
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 14.dp)
                            .size(width = 64.dp, height = 14.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF2D1B0D)),
                    )
                    Text(
                        "${index + 1} / ${items.size}",
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                        color = Color.White.copy(alpha = 0.6f),
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 3.sp,
                    )
                }
                // The one pulled out, following the finger, its record sliding
                // out of the sleeve.
                Box(
                    Modifier
                        .padding(top = 8.dp)
                        .graphicsLayer {
                            translationY = drag.value
                            rotationZ = -3f + drag.value / 50f
                            // Fades as it leaves, and in as the next one arrives.
                            alpha = (1f - abs(drag.value) / (side.toPx() * 1.1f)).coerceIn(0f, 1f)
                        }
                        .clickable { onOpen(current) },
                ) {
                    SleeveWithRecord(coverUrl = current.thumbnailUrl, size = side, spinning = spinningThis, sharp = true, out = out, peek = peek.value)
                }
                // Says which record is on, while it is.
                if (out > 0.01f && !landscape) {
                    Text(
                        stringResource(R.string.now_spinning).uppercase(),
                        color = Accent.Icon,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.2.sp,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(end = 18.dp)
                            .graphicsLayer { alpha = out }
                            .clip(RoundedCornerShape(8.dp))
                            .background(Accent.Fill.copy(alpha = 0.16f))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                    )
                }
            }
        }
        val details: @Composable ColumnScope.() -> Unit = {
            // Sideways, everything a little smaller, so it all fits without scrolling.
            val button = if (landscape) 44.dp else 52.dp
            Spacer(Modifier.height(if (landscape) 4.dp else 14.dp))
            Text(
                current.title,
                style = if (landscape) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                current.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp),
            )
            Spacer(Modifier.height(if (landscape) 8.dp else 14.dp))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Saves the album to the library, or takes it out; flicking
                // the crate is how to go back a record.
                val isSaved = current.browseId?.let(saved) == true
                Box(
                    Modifier
                        .size(button)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable { current.browseId?.let(onToggleSaved) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = stringResource(if (isSaved) R.string.remove_from_library else R.string.add_to_library),
                        tint = if (isSaved) Accent.Icon else MaterialTheme.colorScheme.onSurface,
                    )
                }
                RecordPlayButton(
                    recordId = current.browseId,
                    isPlaying = isPlaying,
                    onPlay = { onPlay(current) },
                    onTogglePause = onTogglePause,
                    size = button,
                    // Started here, or already playing when the page came back.
                    started = if (playingFrom == current.browseId) current.browseId else started,
                    onStarted = { started = it },
                    label = stringResource(R.string.play),
                    modifier = Modifier.weight(1f).height(button),
                )
                // Shuffles the crate; the sleeve itself opens the album.
                Box(
                    Modifier
                        .size(button)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = onShuffle),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.crate_shuffle), tint = MaterialTheme.colorScheme.onSurface)
                }
            }
            Spacer(Modifier.height(if (landscape) 6.dp else 10.dp))
            if (index >= items.lastIndex) {
                // The bottom of the crate: a fresh one from the same place.
                Row(
                    Modifier
                        .padding(horizontal = 24.dp)
                        .clip(CircleShape)
                        .background(Accent.Fill.copy(alpha = 0.16f))
                        .clickable(onClick = onDigMore)
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, tint = Accent.Icon, modifier = Modifier.size(18.dp))
                    Text(stringResource(R.string.crate_dig_more), fontWeight = FontWeight.Bold, color = Accent.Icon)
                }
            } else if (!landscape) {
                Text(
                    stringResource(R.string.crate_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (landscape) {
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                art(Modifier.weight(1f))
                Column(
                    Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.Start,
                ) {
                    sideHeader?.invoke()
                    details()
                }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                art(Modifier)
                details()
            }
        }
    }
    }
}

// ---- Record shelf ----------------------------------------------------------

/**
 * Your record collection: the albums saved to your library, as record-store
 * bins you flip through sideways. One holds what you saved most recently, the
 * other all of them, A to Z. The record in the middle faces you; tap it to
 * open the album, or a record either side to flip to it.
 *
 * Once this was your most played albums, which Replay's Top albums already
 * shows; your collection is the one thing no other page lays out like this.
 */
@Composable
fun RecordShelfPage(
    onOpen: (RankedEntry) -> Unit,
    onPlay: (RankedEntry) -> Unit,
    contentPadding: PaddingValues,
    isPlaying: Boolean = false,
    onTogglePause: () -> Unit = {},
    /**
     * The album or playlist the last song was played from — Home's old "Jump
     * back in". The all-time bin opens on it when it is there; otherwise it
     * gets a row of its own at the top. Null when there is none.
     */
    jumpBackIn: RankedEntry? = null,
    /** The release the player is playing from, so its Play shows Pause. */
    playingFrom: String? = null,
) {
    var saved by remember { mutableStateOf<List<RankedEntry>?>(null) }
    LaunchedEffect(Unit) {
        // Your own plays, to say how often each record has been on.
        val plays = runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME).albums }
            .getOrDefault(emptyList())
            .mapNotNull { album -> album.browseId?.let { it to album.plays } }
            .toMap()
        saved = com.darkvoidz.tunetable.data.YtMusicRepository.savedAlbums().getOrNull().orEmpty()
            .filter { it.browseId != null && it.videoId == null }
            .map { item ->
                RankedEntry(
                    title = item.title,
                    subtitle = item.subtitle,
                    artworkUrl = item.thumbnailUrl,
                    browseId = item.browseId,
                    ms = 0L,
                    plays = plays[item.browseId] ?: 0,
                )
            }
    }
    val all = saved
    if (all == null) {
        Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val list = all.take(SHELF_RECENT)
    val alphabetical = remember(all) { all.sortedBy { it.title.lowercase() } }
    if (list.isEmpty() && jumpBackIn == null) {
        Box(Modifier.fillMaxSize().padding(contentPadding).padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.shelf_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val resumeAt = jumpBackIn?.let { jb -> list.indexOfFirst { it.browseId == jb.browseId } } ?: -1
    var started by remember { mutableStateOf<String?>(null) }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val landscape = maxWidth > maxHeight
            // As big as the screen allows: sideways, the height is what runs short.
            val big = if (landscape) minOf(maxHeight * 0.42f, 190.dp) else minOf(maxWidth * 0.48f, 210.dp)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(top = contentPadding.calculateTopPadding(), bottom = contentPadding.calculateBottomPadding()),
            ) {
                Text(
                    stringResource(R.string.record_shelf_card),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
                )
                if (jumpBackIn != null && resumeAt < 0) {
                    JumpBackInRow(
                        entry = jumpBackIn,
                        onOpen = { onOpen(jumpBackIn) },
                        play = {
                            RecordPlayButton(
                                recordId = jumpBackIn.browseId,
                                isPlaying = isPlaying,
                                onPlay = { onPlay(jumpBackIn) },
                                onTogglePause = onTogglePause,
                                size = 44.dp,
                                started = if (playingFrom == jumpBackIn.browseId) jumpBackIn.browseId else started,
                                onStarted = { started = it },
                                modifier = Modifier.size(44.dp),
                            )
                        },
                    )
                }
                val bin: @Composable (Int, List<RankedEntry>, Dp, Int) -> Unit = { title, entries, cover, first ->
                    FlipBin(
                        title = stringResource(title),
                        entries = entries,
                        cover = cover,
                        firstPage = first,
                        jumpBackInId = jumpBackIn?.browseId,
                        onOpen = onOpen,
                        play = { entry, size ->
                            RecordPlayButton(
                                recordId = entry.browseId,
                                isPlaying = isPlaying,
                                onPlay = { onPlay(entry) },
                                onTogglePause = onTogglePause,
                                size = size,
                                started = if (playingFrom == entry.browseId) entry.browseId else started,
                                onStarted = { started = it },
                                modifier = Modifier.size(size),
                            )
                        },
                    )
                }
                if (list.isNotEmpty()) bin(R.string.recently_saved, list, big, resumeAt.coerceAtLeast(0))
                // All of them only once there are more than the recent bin already holds.
                if (all.size > list.size) bin(R.string.all_saved_albums, alphabetical, big * 0.74f, 0)
            }
        }
    }
}

/** Where you left off, when it isn't one of your most played. */
@Composable
private fun JumpBackInRow(entry: RankedEntry, onOpen: () -> Unit, play: @Composable () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onOpen)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = entry.artworkUrl?.artworkAt(CARD_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(52.dp).clip(RoundedCornerShape(6.dp)).background(Color(0xFF333333)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.jump_back_in), color = Accent.Icon, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
            Text(entry.title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
            entry.subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        play()
    }
}

/**
 * One bin of records, flipped through sideways: the one in the middle faces
 * you, the ones either side lean away from it, and what's in the middle is
 * named underneath, with how often you've played it, and a Play button.
 */
@Composable
private fun FlipBin(
    title: String,
    entries: List<RankedEntry>,
    cover: Dp,
    firstPage: Int,
    jumpBackInId: String?,
    onOpen: (RankedEntry) -> Unit,
    play: @Composable (RankedEntry, Dp) -> Unit,
) {
    val pager = rememberPagerState(initialPage = firstPage.coerceIn(0, entries.lastIndex)) { entries.size }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 18.dp),
        )
        BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 10.dp)) {
            // Each record takes half a cover's width, so its neighbours tuck in
            // behind the one in the middle.
            val step = cover * BIN_STEP
            HorizontalPager(
                state = pager,
                contentPadding = PaddingValues(horizontal = (maxWidth - step) / 2),
                pageSize = PageSize.Fixed(step),
                beyondViewportPageCount = 3,
                flingBehavior = PagerDefaults.flingBehavior(state = pager, pagerSnapDistance = PagerSnapDistance.atMost(8)),
                modifier = Modifier.fillMaxWidth().height(cover + 24.dp),
            ) { page ->
                // How far this record is from the middle, in records: negative on the left.
                val d = (page - pager.currentPage) - pager.currentPageOffsetFraction
                val far = abs(d).coerceAtMost(1f)
                Box(
                    Modifier
                        .fillMaxHeight()
                        .zIndex(-abs(d)),
                    contentAlignment = Alignment.Center,
                ) {
                    AsyncImage(
                        model = entries[page].artworkUrl?.artworkAt(if (page == pager.currentPage) HEADER_ART_PX else CARD_ART_PX),
                        contentDescription = entries[page].title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .requiredSize(cover)
                            .graphicsLayer {
                                cameraDistance = 14f * density
                                rotationY = (-d * 50f).coerceIn(-50f, 50f)
                                scaleX = 1f - 0.16f * far
                                scaleY = 1f - 0.16f * far
                                alpha = 1f - 0.3f * abs(d).coerceAtMost(2.5f) / 2.5f
                            }
                            .shadow(if (far < 0.5f) 18.dp else 8.dp, RoundedCornerShape(6.dp))
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF333333))
                            .clickable {
                                if (page == pager.currentPage) onOpen(entries[page])
                                else scope.launch { pager.animateScrollToPage(page) }
                            },
                    )
                }
            }
        }
        val current = entries[pager.currentPage.coerceIn(0, entries.lastIndex)]
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text(current.title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                current.subtitle?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val note = when {
                    current.browseId == jumpBackInId -> stringResource(R.string.jump_back_in)
                    current.plays > 0 -> stringResource(R.string.shelf_plays, current.plays)
                    else -> null
                }
                if (note != null) {
                    Text(note, color = Accent.Icon, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                }
            }
            play(current, 44.dp)
        }
    }
}

/** How many of the most recently saved albums the first bin holds. */
private const val SHELF_RECENT = 20
/** How far apart records sit in a bin, as a share of a cover's width. */
private const val BIN_STEP = 0.5f
/** How far a sleeve has to be pulled before letting go moves to the next record. */
private val CRATE_FLICK = 48.dp
/** How tall the crate is, under the records standing in it. */
private val CRATE_BOX_HEIGHT = 76.dp
/** The crate's height beyond the pulled-out sleeve: a gap where the next records show, then the crate. */
private val CRATE_EXTRA = 8.dp + 30.dp + CRATE_BOX_HEIGHT

/** The crate's place, kept while the app runs — see [CrateBody]. */
/** Landscape: the room left for the mini player and tabs along the bottom. */
private val CRATE_LANDSCAPE_BOTTOM = 84.dp

internal object CrateMemory {
    /** The source picked along the top, and each fetched source's crate. */
    var source = CrateSource.FOR_YOU
    /** The kind of sound "Made for vinyl" was last filled for — see [CrateSources.vinylMood]. */
    var vinylMood = -1
    var fetched: Map<CrateSource, List<ShelfItem>> = emptyMap()
    var forItems: List<String?> = emptyList()
    var index = 0

    /**
     * The crate as last shuffled, and the feed it was shuffled from. Kept
     * here rather than in the page, so opening an album and coming back
     * finds the same shuffled order — and the same record — instead of the
     * feed's own order under a position taken from the shuffled one.
     */
    var shuffledFrom: List<String?> = emptyList()
    var shuffled: List<ShelfItem> = emptyList()
}

/**
 * A sleeve with its record slid half out of the right-hand side: the cover
 * on the sleeve, and the same cover as the record's label, the record slowly
 * turning when [spinning].
 */
@Composable
fun SleeveWithRecord(
    coverUrl: String?,
    size: androidx.compose.ui.unit.Dp,
    spinning: Boolean,
    sharp: Boolean = false,
    /** 0 to 1: how far the sleeve has slid aside to let the record all the way out. */
    out: Float = 0f,
    /** 0 to 1: how far the record has come out of the sleeve to peek out at rest; 0 is all the way in. */
    peek: Float = 1f,
) {
    // The record's turn picks up speed as it starts and runs down as it
    // stops, rather than switching on and off; at rest it asks for no frames.
    val speed = remember { Animatable(if (spinning) 1f else 0f) }
    LaunchedEffect(spinning) {
        speed.animateTo(
            if (spinning) 1f else 0f,
            androidx.compose.animation.core.tween(
                if (spinning) 1_100 else 1_300,
                easing = androidx.compose.animation.core.FastOutSlowInEasing,
            ),
        )
    }
    val angle = remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            if (speed.value == 0f) {
                last = 0L
                androidx.compose.runtime.snapshotFlow { speed.value }.first { it > 0f }
            }
            androidx.compose.runtime.withFrameNanos { now ->
                if (last != 0L) {
                    // 33⅓ rpm: once round every 1.8 seconds, at full speed.
                    angle.floatValue = (angle.floatValue + 360f * ((now - last) / 1e9f) / 1.8f * speed.value) % 360f
                }
                last = now
            }
        }
    }
    Box(Modifier.size(size)) {
        // The record, behind the sleeve and out to its right.
        Box(
            Modifier
                // Out to the right as it slides from the sleeve; the pair then
                // sits centred, so the whole record stays on the screen.
                .offset(x = size * (0.38f * peek - 0.045f * out))
                .size(size * 0.96f)
                .align(Alignment.Center)
                // It rolls a little as it slides out.
                .graphicsLayer { rotationZ = angle.floatValue - 70f * (1f - peek) },
        ) { VinylDisc(coverUrl) }
        AsyncImage(
            model = coverUrl?.artworkAt(if (sharp) HEADER_ART_PX else CARD_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                // Slid aside, smaller and tipped, so the record stands clear.
                .graphicsLayer {
                    translationX = -this.size.width * 0.385f * out
                    scaleX = 1f - 0.14f * out
                    scaleY = 1f - 0.14f * out
                    rotationZ = -5f * out
                }
                .shadow(16.dp, RoundedCornerShape(if (sharp) 12.dp else 8.dp))
                .clip(RoundedCornerShape(if (sharp) 12.dp else 8.dp))
                .background(Color(0xFF2A2A2A)),
        )
    }
}

/** The page behind the crate, glowing in the current cover's colour. */
@Composable
private fun CrateGlow(coverUrl: String?) {
    val palette = com.darkvoidz.tunetable.ui.theme.rememberArtworkPalette(coverUrl)
    val glow by androidx.compose.animation.animateColorAsState(
        palette.wash,
        androidx.compose.animation.core.tween(600),
        label = "crate glow",
    )
    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to glow.copy(alpha = 0.55f),
                        0.6f to glow.copy(alpha = 0.18f),
                        1f to Color.Transparent,
                        center = androidx.compose.ui.geometry.Offset(size.width / 2f, size.height * 0.3f),
                        radius = size.maxDimension * 0.7f,
                    ),
                )
            },
    )
}

/** A vinyl record: grooves, a sheen, and [coverUrl] as its round label. */
@Composable
fun VinylDisc(coverUrl: String?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFF1C1C1C),
                    0.6f to Color(0xFF0B0B0B),
                    1f to Color(0xFF161616),
                    center = center,
                    radius = r,
                ),
                radius = r,
            )
            var g = r * 0.97f
            var i = 0
            while (g > r * 0.40f) {
                drawCircle(
                    color = Color.White.copy(alpha = if (i % 2 == 0) 0.06f else 0.03f),
                    radius = g,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f),
                )
                g -= r * 0.03f
                i++
            }
            drawCircle(
                Brush.sweepGradient(
                    0f to Color.Transparent,
                    0.10f to Color.White.copy(alpha = 0.12f),
                    0.18f to Color.Transparent,
                    0.55f to Color.Transparent,
                    0.62f to Color.White.copy(alpha = 0.08f),
                    0.70f to Color.Transparent,
                    1f to Color.Transparent,
                    center = center,
                ),
                radius = r,
            )
        }
        AsyncImage(
            model = coverUrl?.artworkAt(CARD_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(0.36f).clip(CircleShape).background(Color(0xFF333333)),
        )
        Box(Modifier.size(6.dp).clip(CircleShape).background(Color(0xFFDDDDDD)))
    }
}

/**
 * Play for a record in the record room, which turns into Pause — with a little
 * spring and a ring that pulses out — the moment the record starts, so a tap
 * plainly did something. A second tap pauses; a third carries on.
 */
@Composable
fun RecordPlayButton(
    recordId: String?,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onTogglePause: () -> Unit,
    size: androidx.compose.ui.unit.Dp,
    started: String?,
    onStarted: (String?) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
) {
    // From the tap until the player says it is playing: the songs may still be fetching.
    var pending by remember(recordId) { mutableStateOf(false) }
    LaunchedEffect(pending, isPlaying) {
        if (pending && isPlaying) pending = false
        if (pending) { kotlinx.coroutines.delay(8_000); pending = false }
    }
    val ours = recordId != null && started == recordId
    val showPause = ours && (isPlaying || pending)
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(showPause) {
        if (showPause) { pulse.snapTo(0f); pulse.animateTo(1f, androidx.compose.animation.core.tween(600)) }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        // The ring that pulses out as the record starts.
        Box(
            Modifier
                .matchParentSize()
                .graphicsLayer {
                    val p = pulse.value
                    scaleX = 1f + p * 0.35f; scaleY = 1f + p * 0.35f
                    alpha = if (p in 0.001f..0.999f) (1f - p) * 0.6f else 0f
                }
                .clip(CircleShape)
                .accentFill(CircleShape),
        )
        Row(
            Modifier
                .matchParentSize()
                .clip(CircleShape)
                .accentFill(CircleShape)
                .clickable {
                    when {
                        showPause -> onTogglePause()
                        ours && !isPlaying -> onTogglePause()
                        else -> { onStarted(recordId); pending = true; onPlay() }
                    }
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            androidx.compose.animation.AnimatedContent(
                targetState = showPause,
                transitionSpec = {
                    (androidx.compose.animation.scaleIn(spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium), initialScale = 0.4f) +
                        androidx.compose.animation.fadeIn()) togetherWith
                        (androidx.compose.animation.scaleOut(targetScale = 0.4f) + androidx.compose.animation.fadeOut())
                },
                label = "play-pause",
            ) { paused ->
                Icon(
                    if (paused) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(if (paused) R.string.widget_pause else R.string.play),
                    tint = Accent.OnFill,
                    modifier = Modifier.size(size * 0.48f),
                )
            }
            if (label != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    if (showPause) stringResource(R.string.widget_pause) else label,
                    color = Accent.OnFill,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}
