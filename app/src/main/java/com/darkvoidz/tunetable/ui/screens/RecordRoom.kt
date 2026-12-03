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
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
                                    step(by)
                                    drag.snapTo(if (by == 1) away * 0.55f else -away * 0.55f)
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
                    SleeveWithRecord(coverUrl = current.thumbnailUrl, size = side, spinning = spinningThis, sharp = true, out = out)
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
 * Your most played albums, all time, as record spines on shelves. Tapping a
 * spine pulls it out: it rises off the shelf and its sleeve shows below.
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
     * back in" — pulled out first when the shelf opens. Null when there is none.
     */
    jumpBackIn: RankedEntry? = null,
    /** The release the player is playing from, so its Play shows Pause. */
    playingFrom: String? = null,
) {
    var albums by remember { mutableStateOf<List<RankedEntry>?>(null) }
    LaunchedEffect(Unit) {
        albums = runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME).albums }
            .getOrDefault(emptyList())
            .filter { it.browseId != null }
            .take(SHELF_MAX)
    }
    val list = albums
    if (list == null) {
        Box(Modifier.fillMaxSize().padding(contentPadding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    if (list.isEmpty() && jumpBackIn == null) {
        Box(Modifier.fillMaxSize().padding(contentPadding).padding(32.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.shelf_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    // Opens on where you left off: that record if it is on the shelf, else
    // pulled out on its own; the most played otherwise.
    val resume = jumpBackIn?.let { jb -> list.firstOrNull { it.browseId == jb.browseId } ?: jb }
    var picked by remember { mutableStateOf(resume ?: list.first()) }
    var started by remember { mutableStateOf<String?>(null) }
    // The top three stand face out on the first shelf; the rest go edge on,
    // grouped once per list, not on every tap that raises a spine.
    val faceOut = remember(list) { list.take(FACE_OUT) }
    val shelves = remember(list) { list.drop(FACE_OUT).chunked(SPINES_PER_SHELF) }
    val shelvesList: @Composable (Modifier, PaddingValues) -> Unit = { m, padding ->
    LazyColumn(m, contentPadding = padding) {
        if (faceOut.isNotEmpty()) item {
            FaceOutShelf(faceOut, picked = picked, onPick = { picked = it })
        }
        items(shelves) { shelf ->
            Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 24.dp).height(150.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    shelf.forEach { entry ->
                        Spine(
                            entry = entry,
                            raised = entry == picked,
                            onClick = { picked = entry },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(SPINES_PER_SHELF - shelf.size) { Spacer(Modifier.weight(1f)) }
                }
                ShelfPlank()
            }
        }
        // The most played, with how often.
        if (list.isNotEmpty()) item {
            Text(
                stringResource(R.string.top_albums),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 18.dp, end = 18.dp, top = 28.dp, bottom = 4.dp),
            )
        }
        items(list.take(TOP_LIST)) { entry ->
            TopAlbumRow(entry, picked = entry == picked, onClick = { picked = entry })
        }
    }
    }
    val playButton: @Composable (Dp) -> Unit = { size ->
        RecordPlayButton(
            recordId = picked.browseId,
            isPlaying = isPlaying,
            onPlay = { onPlay(picked) },
            onTogglePause = onTogglePause,
            size = size,
            started = if (playingFrom == picked.browseId) picked.browseId else started,
            onStarted = { started = it },
            modifier = Modifier.size(size),
        )
    }
    val playsLine: @Composable () -> String = {
        if (picked.browseId == jumpBackIn?.browseId) {
            stringResource(R.string.jump_back_in)
        } else {
            stringResource(R.string.shelf_plays, picked.plays)
        }
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onBackground) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
    val top = contentPadding.calculateTopPadding()
    if (maxWidth > maxHeight) {
        // Sideways: the picked record in a panel on the left, the shelves on the right.
        val bottom = minOf(contentPadding.calculateBottomPadding(), CRATE_LANDSCAPE_BOTTOM)
        Row(Modifier.fillMaxSize().padding(top = top - TopBarContentGap, bottom = bottom)) {
            BoxWithConstraints(
                Modifier
                    .padding(start = 16.dp, end = 14.dp, top = 4.dp, bottom = 12.dp)
                    .width(minOf(this@BoxWithConstraints.maxWidth * 0.38f, 320.dp))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onOpen(picked) }
                    .padding(14.dp),
            ) {
                // The sleeve as big as the panel's height leaves room for under it.
                val sleeve = minOf((maxWidth - 8.dp) / 1.45f, maxHeight - 96.dp).coerceAtLeast(64.dp)
                Column(Modifier.fillMaxSize()) {
                    SleeveWithRecord(coverUrl = picked.artworkUrl, size = sleeve, spinning = true)
                    Spacer(Modifier.weight(1f))
                    Text(picked.title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                    picked.subtitle?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            playsLine(),
                            color = Accent.Icon,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f),
                        )
                        playButton(44.dp)
                    }
                }
            }
            shelvesList(Modifier.weight(1f).fillMaxHeight(), PaddingValues(end = 8.dp, bottom = 12.dp))
        }
    } else {
    Column(Modifier.fillMaxSize().padding(top = top)) {
            Text(
                stringResource(R.string.shelf_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp),
            )
        // The chosen record's sleeve, held at the top while the shelves scroll under it.
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onOpen(picked) }
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SleeveWithRecord(coverUrl = picked.artworkUrl, size = 84.dp, spinning = true)
                Spacer(Modifier.width(30.dp))
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(picked.title, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
                    picked.subtitle?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        playsLine(),
                        color = Accent.Icon,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                playButton(48.dp)
            }
        shelvesList(Modifier.weight(1f), PaddingValues(bottom = contentPadding.calculateBottomPadding()))
    }
    }
    }
    }
}

/** One record on the shelf, edge on: a slice of its cover, its title down the spine. */
@Composable
private fun Spine(entry: RankedEntry, raised: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // Raised by moving it, not by padding: the spring overshoots, and a
    // padding taken below zero on the way is a crash.
    val lift by animateDpAsState(if (raised) -20.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "spine")
    Box(
        modifier
            .height(150.dp)
            .graphicsLayer { translationY = lift.toPx() }
            .clip(RoundedCornerShape(3.dp))
            .clickable(onClick = onClick),
    ) {
        AsyncImage(
            model = entry.artworkUrl?.artworkAt(CARD_ART_PX),
            contentDescription = entry.title,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().background(Color(0xFF333333)),
        )
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (raised) 0.25f else 0.45f)))
        Text(
            entry.title.uppercase(),
            color = Color.White,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer { rotationZ = -90f }
                // Its own width, not the spine's, so it runs the spine's length.
                .requiredWidth(140.dp),
        )
    }
}

/** The plank a shelf's records stand on. */
@Composable
private fun ShelfPlank() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(12.dp)
            .shadow(6.dp, RoundedCornerShape(3.dp))
            .clip(RoundedCornerShape(3.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF7A5638), Color(0xFF4A321F)))),
    )
}

/** The first shelf: the most played records face out, the third leaning on the second. */
@Composable
private fun FaceOutShelf(entries: List<RankedEntry>, picked: RankedEntry, onPick: (RankedEntry) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        val cover = minOf((maxWidth - 32.dp - 16.dp) / 3.3f, 132.dp)
        Column {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(top = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                entries.forEachIndexed { i, entry ->
                    val raised = entry == picked
                    val lift by animateDpAsState(if (raised) -14.dp else 0.dp, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow), label = "face out")
                    AsyncImage(
                        model = entry.artworkUrl?.artworkAt(CARD_ART_PX),
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(cover)
                            .graphicsLayer {
                                translationY = lift.toPx()
                                if (i == 2) {
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)
                                    rotationZ = -5f
                                }
                            }
                            .shadow(8.dp, RoundedCornerShape(4.dp))
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF333333))
                            .clickable { onPick(entry) },
                    )
                }
            }
            ShelfPlank()
        }
    }
}

/** A row in the most played list: cover, title, and how many times it was played. */
@Composable
private fun TopAlbumRow(entry: RankedEntry, picked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (picked) Accent.Fill.copy(alpha = 0.10f) else Color.Transparent)
            .padding(horizontal = 18.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(
            model = entry.artworkUrl?.artworkAt(CARD_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(44.dp).clip(RoundedCornerShape(4.dp)).background(Color(0xFF333333)),
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(entry.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurface)
            entry.subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            stringResource(R.string.shelf_plays, entry.plays),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = Accent.Icon,
        )
    }
}

private const val SHELF_MAX = 40
private const val SPINES_PER_SHELF = 12
/** How many of the most played stand face out on the first shelf. */
private const val FACE_OUT = 3
/** How many go in the most played list under the shelves. */
private const val TOP_LIST = 5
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
                .offset(x = size * (0.38f - 0.045f * out))
                .size(size * 0.96f)
                .align(Alignment.Center)
                .graphicsLayer { rotationZ = angle.floatValue },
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
