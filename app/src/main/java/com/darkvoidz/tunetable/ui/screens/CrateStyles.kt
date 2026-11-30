package com.darkvoidz.tunetable.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Shuffle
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
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.model.CARD_ART_PX
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.artworkAt
import com.darkvoidz.tunetable.data.settings.CrateStyle
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentFill
import com.darkvoidz.tunetable.ui.theme.rememberArtworkPalette
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Room the style picker takes at the top of the crate. */
internal val CRATE_PICKER_HEIGHT = 52.dp

/**
 * The crate's style, chosen at the top of the page while the styles are being
 * tried out: Classic, Crate or Carousel, and a shuffle for the records.
 */
@Composable
internal fun CrateStylePicker(
    style: CrateStyle,
    onStyle: (CrateStyle) -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(CRATE_PICKER_HEIGHT)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        listOf(
            CrateStyle.CLASSIC to R.string.crate_style_classic,
            CrateStyle.CRATE to R.string.crate_style_crate,
            CrateStyle.CAROUSEL to R.string.crate_style_carousel,
        ).forEach { (s, label) ->
            val selected = s == style
            Text(
                stringResource(label),
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
                color = if (selected) Accent.OnFill else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .clip(CircleShape)
                    .then(
                        if (selected) Modifier.accentFill(CircleShape)
                        else Modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    .clickable { onStyle(s) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Box(
            Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .clickable(onClick = onShuffle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Shuffle,
                contentDescription = stringResource(R.string.crate_shuffle),
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Where you are in the crate, remembered for the session — see [CrateMemory]. */
@Composable
private fun rememberCrateIndex(items: List<ShelfItem>) = remember(items) {
    mutableIntStateOf(
        if (CrateMemory.forItems == items.map { it.browseId }) CrateMemory.index.coerceIn(0, items.lastIndex) else 0,
    )
}

/** The page behind the crate, glowing in the current cover's colour. */
@Composable
private fun CoverGlow(coverUrl: String?) {
    val palette = rememberArtworkPalette(coverUrl)
    val glow by animateColorAsState(palette.wash, tween(600), label = "crate glow")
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

/** Title, artist, and the heart, Play and open buttons under the record. */
@Composable
private fun CrateDetails(
    current: ShelfItem,
    isPlaying: Boolean,
    onTogglePause: () -> Unit,
    onPlay: (ShelfItem) -> Unit,
    onOpen: (ShelfItem) -> Unit,
    saved: Boolean?,
    onToggleSaved: (String) -> Unit,
    hint: String,
) {
    var started by remember { mutableStateOf<String?>(null) }
    Text(
        current.title,
        style = MaterialTheme.typography.titleLarge,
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
    Spacer(Modifier.height(16.dp))
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RoundIcon(
            icon = if (saved == true) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
            contentDescription = stringResource(if (saved == true) R.string.remove_from_library else R.string.add_to_library),
            tint = if (saved == true) Accent.Icon else MaterialTheme.colorScheme.onSurface,
            onClick = { current.browseId?.let(onToggleSaved) },
        )
        RecordPlayButton(
            recordId = current.browseId,
            isPlaying = isPlaying,
            onPlay = { onPlay(current) },
            onTogglePause = onTogglePause,
            size = 68.dp,
            started = started,
            onStarted = { started = it },
        )
        RoundIcon(
            icon = Icons.AutoMirrored.Rounded.OpenInNew,
            contentDescription = stringResource(R.string.open),
            tint = MaterialTheme.colorScheme.onSurface,
            onClick = { onOpen(current) },
        )
    }
    Spacer(Modifier.height(12.dp))
    Text(hint, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun RoundIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(24.dp))
    }
}

/** A cover with its record rising out of the top of the sleeve, turning. */
@Composable
private fun SleeveRecordUp(coverUrl: String?, size: Dp) {
    val turn = androidx.compose.animation.core.rememberInfiniteTransition(label = "crate record")
    val angle = turn.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(8_000, easing = androidx.compose.animation.core.LinearEasing),
        ),
        label = "crate record angle",
    )
    Box(Modifier.size(width = size, height = size * 1.22f), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .size(size * 0.86f)
                .graphicsLayer { rotationZ = angle.value },
        ) { VinylDisc(coverUrl) }
        AsyncImage(
            model = coverUrl?.artworkAt(com.darkvoidz.tunetable.data.model.HEADER_ART_PX),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .shadow(20.dp, RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF2A2A2A)),
        )
    }
}

/**
 * Style A: records standing in a wooden crate, the next few tipped back
 * inside it; the one you're on lifted out above, its record rising from the
 * sleeve. Flick up for the next, down for the one before.
 */
@Composable
internal fun RealCrateBody(
    items: List<ShelfItem>,
    onOpen: (ShelfItem) -> Unit,
    onPlay: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    isPlaying: Boolean,
    onTogglePause: () -> Unit,
    saved: (String) -> Boolean?,
    onLoadSaved: (String) -> Unit,
    onToggleSaved: (String) -> Unit,
) {
    var index by rememberCrateIndex(items)
    LaunchedEffect(index, items) {
        CrateMemory.forItems = items.map { it.browseId }
        CrateMemory.index = index
    }
    val current = items[index.coerceIn(0, items.lastIndex)]
    LaunchedEffect(current.browseId) { current.browseId?.let(onLoadSaved) }
    val drag = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val step: (Int) -> Unit = { by -> index = (index + by).coerceIn(0, items.lastIndex) }

    Box(Modifier.fillMaxSize()) {
        CoverGlow(current.thumbnailUrl)
        BoxWithConstraints(Modifier.fillMaxSize().padding(contentPadding)) {
            val side = minOf(maxWidth - 140.dp, (maxHeight - 400.dp) / 1.22f, 260.dp).coerceAtLeast(140.dp)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .pointerInput(items.size) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                scope.launch {
                                    val d = drag.value
                                    when {
                                        d < -110f && index < items.lastIndex -> step(1)
                                        d > 110f && index > 0 -> step(-1)
                                    }
                                    drag.animateTo(0f)
                                }
                            },
                            onDragCancel = { scope.launch { drag.animateTo(0f) } },
                        ) { change, amount ->
                            change.consume()
                            scope.launch { drag.snapTo(drag.value + amount) }
                        }
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier
                        .graphicsLayer {
                            translationY = drag.value * 0.5f
                            alpha = 1f - (abs(drag.value) / 900f).coerceAtMost(0.5f)
                        }
                        .clickable { onOpen(current) },
                ) { SleeveRecordUp(current.thumbnailUrl, side) }
                Spacer(Modifier.height(10.dp))
                CrateBox(items, index)
                Spacer(Modifier.height(18.dp))
                CrateDetails(
                    current, isPlaying, onTogglePause, onPlay, onOpen,
                    saved = current.browseId?.let(saved),
                    onToggleSaved = onToggleSaved,
                    hint = stringResource(R.string.crate_hint_crate, index + 1, items.size),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** The crate: the next records tipped back inside it, behind its wooden front. */
@Composable
private fun CrateBox(items: List<ShelfItem>, index: Int) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp)
            .height(132.dp),
        contentAlignment = Alignment.BottomCenter,
    ) {
        for (ahead in 3 downTo 1) {
            val item = items.getOrNull(index + ahead) ?: continue
            AsyncImage(
                model = item.thumbnailUrl?.artworkAt(CARD_ART_PX),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = ((3 - ahead) * 16).dp)
                    .padding(horizontal = 14.dp)
                    .fillMaxWidth()
                    .height(120.dp)
                    .graphicsLayer {
                        cameraDistance = 12f * density
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)
                        rotationX = 38f + ahead * 6f
                    }
                    .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                    .background(Color(0xFF2A2A2A)),
            )
        }
        // The front of the crate: planks, with how far in you are.
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .shadow(10.dp, RoundedCornerShape(8.dp))
                .clip(RoundedCornerShape(8.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF8A5A37), Color(0xFF5B3A22)))),
        ) {
            Column(Modifier.fillMaxSize()) {
                Spacer(Modifier.height(21.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Black.copy(alpha = 0.22f)))
                Spacer(Modifier.height(19.dp))
                Box(Modifier.fillMaxWidth().height(2.dp).background(Color.Black.copy(alpha = 0.22f)))
            }
        }
    }
}

/**
 * Style B: big covers side by side, swiped sideways; the ones either side
 * lean back in 3D, and the one in the middle has its record out.
 */
@Composable
internal fun CarouselCrateBody(
    items: List<ShelfItem>,
    onOpen: (ShelfItem) -> Unit,
    onPlay: (ShelfItem) -> Unit,
    contentPadding: PaddingValues,
    isPlaying: Boolean,
    onTogglePause: () -> Unit,
    saved: (String) -> Boolean?,
    onLoadSaved: (String) -> Unit,
    onToggleSaved: (String) -> Unit,
) {
    val start by rememberCrateIndex(items)
    val pager = rememberPagerState(initialPage = start) { items.size }
    LaunchedEffect(pager, items) {
        snapshotFlow { pager.settledPage }.collect { page ->
            CrateMemory.forItems = items.map { it.browseId }
            CrateMemory.index = page
        }
    }
    val current = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    LaunchedEffect(current.browseId) { current.browseId?.let(onLoadSaved) }

    Box(Modifier.fillMaxSize()) {
        CoverGlow(current.thumbnailUrl)
        BoxWithConstraints(Modifier.fillMaxSize().padding(contentPadding)) {
            val side = minOf(maxWidth - 150.dp, maxHeight - 380.dp, 270.dp).coerceAtLeast(150.dp)
            val sidePad = (maxWidth - side) / 2
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(24.dp))
                HorizontalPager(
                    state = pager,
                    contentPadding = PaddingValues(horizontal = sidePad),
                    pageSpacing = 8.dp,
                    beyondViewportPageCount = 2,
                    modifier = Modifier.fillMaxWidth().height(side + 24.dp),
                ) { page ->
                    val item = items[page]
                    val settled = page == pager.settledPage
                    Box(
                        Modifier
                            .size(side)
                            .graphicsLayer {
                                val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
                                val o = offset.coerceIn(-1.5f, 1.5f)
                                cameraDistance = 14f * density
                                rotationY = o * 42f
                                val scale = 1f - abs(o) * 0.16f
                                scaleX = scale
                                scaleY = scale
                                alpha = 1f - abs(o) * 0.3f
                            }
                            .clickable { onOpen(item) },
                    ) {
                        if (settled) {
                            SleeveWithRecord(coverUrl = item.thumbnailUrl, size = side, spinning = true, sharp = true)
                        } else {
                            AsyncImage(
                                model = item.thumbnailUrl?.artworkAt(CARD_ART_PX),
                                contentDescription = null,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .shadow(16.dp, RoundedCornerShape(12.dp))
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF2A2A2A)),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                CarouselDots(count = items.size, current = pager.currentPage)
                Spacer(Modifier.height(18.dp))
                CrateDetails(
                    current, isPlaying, onTogglePause, onPlay, onOpen,
                    saved = current.browseId?.let(saved),
                    onToggleSaved = onToggleSaved,
                    hint = stringResource(R.string.crate_hint_carousel, pager.currentPage + 1, items.size),
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Where you are among the covers: a few dots, the current one drawn long. */
@Composable
private fun CarouselDots(count: Int, current: Int) {
    val shown = minOf(count, 7)
    val first = (current - shown / 2).coerceIn(0, (count - shown).coerceAtLeast(0))
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in first until first + shown) {
            val on = i == current
            Box(
                Modifier
                    .height(6.dp)
                    .width(if (on) 18.dp else 6.dp)
                    .clip(CircleShape)
                    .background(
                        if (on) MaterialTheme.colorScheme.onSurface
                        else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.3f),
                    ),
            )
        }
    }
}
