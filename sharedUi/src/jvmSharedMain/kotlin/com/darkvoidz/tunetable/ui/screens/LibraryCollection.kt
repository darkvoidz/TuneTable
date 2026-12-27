package com.darkvoidz.tunetable.ui.screens

import com.darkvoidz.tunetable.ui.theme.glassCoverShape
import com.darkvoidz.tunetable.ui.theme.glassFill
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.settings.LibrarySort
import com.darkvoidz.tunetable.data.settings.LibraryViewType
import com.darkvoidz.tunetable.sharedui.resources.*
import com.darkvoidz.tunetable.ui.components.PAGE_GUTTER
import com.darkvoidz.tunetable.ui.components.longPressMenuClickable
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons
import com.darkvoidz.tunetable.ui.theme.LocalPanorama
import com.darkvoidz.tunetable.ui.theme.RoundedCornerShape
import com.darkvoidz.tunetable.data.model.artworkAt
import org.jetbrains.compose.resources.stringResource

/**
 * The Library as one collection, the way the big streaming apps lay theirs out:
 * filter chips over everything saved, a sort and a list/grid switch, then the
 * items themselves as rows or as a grid of covers. Under Panorama the chips are
 * words and the controls lowercase words, in its square, thin style.
 */

/** One choice in the chip row: a label and the items it narrows the page to. */
internal data class LibraryFilter(val key: String, val label: String)

@Composable
internal fun LibraryFilterChips(
    filters: List<LibraryFilter>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    val panorama = LocalPanorama.current.on
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(if (panorama) 18.dp else 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        filters.forEach { filter ->
            val on = filter.key == selected
            // Tapping the chosen one again lets go of it, back to everything.
            val click = { onSelect(if (on) null else filter.key) }
            if (panorama) {
                val ink = MaterialTheme.colorScheme.onBackground
                Text(
                    filter.label.lowercase(),
                    fontSize = 24.sp,
                    fontWeight = FontWeight.W300,
                    color = ink.copy(alpha = if (on || selected == null) 1f else 0.35f),
                    modifier = Modifier.clickable(onClick = click),
                )
            } else if (LocalPanorama.current.glass) {
                Text(
                    filter.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = androidx.compose.ui.graphics.Color.White,
                    modifier = Modifier
                        .glassFill(CircleShape, tinted = on)
                        .clickable(onClick = click)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            } else {
                Text(
                    filter.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(onClick = click)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}

/** The sort on the left (tap to go to the next order), list or grid on the right. */
@Composable
internal fun LibrarySortBar(
    sort: LibrarySort,
    onSort: (LibrarySort) -> Unit,
    view: LibraryViewType,
    onView: (LibraryViewType) -> Unit,
) {
    val panorama = LocalPanorama.current.on
    val ink = MaterialTheme.colorScheme.onBackground
    val label = when (sort) {
        LibrarySort.DEFAULT -> stringResource(Res.string.library_sort_default)
        LibrarySort.TITLE_ASC -> stringResource(Res.string.library_sort_title_ascending)
        LibrarySort.TITLE_DESC -> stringResource(Res.string.library_sort_title_descending)
    }
    val next = LibrarySort.entries[(sort.ordinal + 1) % LibrarySort.entries.size]
    val otherView = if (view == LibraryViewType.LIST) LibraryViewType.GRID else LibraryViewType.LIST
    val otherLabel = stringResource(
        if (otherView == LibraryViewType.GRID) Res.string.library_view_grid else Res.string.library_view_list,
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = PAGE_GUTTER, end = PAGE_GUTTER - 6.dp, top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clickable { onSort(next) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!panorama) {
                Icon(Icons.Rounded.SwapVert, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                if (panorama) label.lowercase() else label,
                style = if (panorama) {
                    MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W300)
                } else {
                    MaterialTheme.typography.titleSmall
                },
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (panorama) {
            Text(
                otherLabel.lowercase(),
                fontSize = 15.sp,
                color = ink,
                modifier = Modifier
                    .border(1.5.dp, ink.copy(alpha = 0.35f))
                    .clickable { onView(otherView) }
                    .padding(horizontal = 12.dp, vertical = 5.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable { onView(otherView) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    if (otherView == LibraryViewType.GRID) Icons.Rounded.GridView else Icons.Rounded.ViewAgenda,
                    contentDescription = otherLabel,
                    tint = ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

/** Artists are drawn round, as every library does; everything else square-ish. */
internal fun ShelfItem.isArtistLike(): Boolean = browseId?.startsWith("UC") == true

@Composable
private fun libraryArtShape(item: ShelfItem?, size: Int): Shape = when {
    LocalPanorama.current.on -> RectangleShape
    LocalPanorama.current.glass -> glassCoverShape(item?.browseId ?: item?.title, item?.isArtistLike() == true)
    item?.isArtistLike() == true -> CircleShape
    else -> RoundedCornerShape(if (size > 80) 10.dp else 6.dp)
}

/** One saved thing as a row: cover, name, and what it is. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun LibraryListRow(
    item: ShelfItem,
    onClick: () -> Unit,
    onLongPress: () -> Unit,
    isPinned: Boolean,
) {
    val panorama = LocalPanorama.current.on
    val shape = libraryArtShape(item, 56)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .longPressMenuClickable(onClick = onClick, onLongClick = onLongPress)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val glyph = item.browseId?.let(::localGlyph)
            if (glyph != null) {
                Icon(glyph, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            } else {
                AsyncImage(
                    model = item.thumbnailUrl.artworkAt(LIST_ART_PX),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (panorama) item.title.lowercase() else item.title,
                style = if (panorama) {
                    MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.W400)
                } else {
                    MaterialTheme.typography.titleMedium
                },
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val subtitle = localizeCardSubtitle(item.subtitle)
            if (subtitle.isNotBlank() || isPinned) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPinned) {
                        Icon(
                            TuneTableIcons.Pin,
                            contentDescription = stringResource(Res.string.pinned),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** New playlist and Add from link, as rows in the list. */
@Composable
internal fun LibraryActionRow(icon: ImageVector, label: String, subtitle: String, onClick: () -> Unit) {
    val panorama = LocalPanorama.current.on
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(56.dp)
                .clip(libraryArtShape(null, 56))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (panorama) label.lowercase() else label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * Downloads, Local music and the services as small tiles, two to a row, over
 * the collection: they are places to go, not things saved, so they keep out of
 * the list and its sort.
 */
@Composable
internal fun LibraryShortcutTiles(links: List<LibraryLink>, onClick: (ShelfItem) -> Unit) {
    val panorama = LocalPanorama.current.on
    val ink = MaterialTheme.colorScheme.onBackground
    Column(
        modifier = Modifier.padding(horizontal = PAGE_GUTTER, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        links.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pair.forEach { link ->
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .then(
                                if (panorama) {
                                    Modifier.border(1.5.dp, ink.copy(alpha = 0.3f))
                                } else {
                                    Modifier.clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                                },
                            )
                            .clickable { onClick(link.item) }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (link.logo != null) {
                            Icon(
                                org.jetbrains.compose.resources.painterResource(link.logo),
                                contentDescription = null,
                                tint = ink,
                                modifier = Modifier.size(22.dp),
                            )
                        } else {
                            Icon(link.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            if (panorama) link.item.title.lowercase() else link.item.title,
                            style = MaterialTheme.typography.titleSmall.let {
                                if (panorama) it.copy(fontWeight = FontWeight.W400) else it
                            },
                            color = ink,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** The glyph a device folder's card shows, for its row; null for anything with artwork. */
private fun localGlyph(browseId: String): ImageVector? = when (browseId) {
    "local:downloads" -> TuneTableIcons.Download
    else -> null
}

internal val NewPlaylistIcon: ImageVector get() = TuneTableIcons.Plus
internal val AddFromLinkIcon: ImageVector get() = Icons.Rounded.Link

/** Grid columns on a phone: three, the covers big enough to tell apart. */
internal const val LIBRARY_COLLECTION_COLUMNS = 3

private const val LIST_ART_PX = 168

/** The letter a title files under in the Library's A–Z list: a–z, or # for the rest. */
internal fun libraryLetter(title: String): Char {
    val c = title.trimStart().firstOrNull()?.lowercaseChar() ?: return '#'
    return if (c in 'a'..'z') c else '#'
}

/** The letters the jump grid shows, in order. */
internal val LIBRARY_LETTERS: List<Char> = listOf('#') + ('a'..'z')

/**
 * Panorama's letter header in the A–Z list: a small square outlined in the
 * accent with the letter in it, as on the old Zune. Tapping it opens the letter grid.
 */
@Composable
internal fun LibraryLetterHeader(letter: Char, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .padding(start = PAGE_GUTTER, top = 14.dp, bottom = 6.dp)
            .size(44.dp)
            .border(1.5.dp, MaterialTheme.colorScheme.primary)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.BottomStart,
    ) {
        Text(
            text = letter.toString(),
            fontSize = 26.sp,
            fontWeight = FontWeight.ExtraLight,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp, bottom = 2.dp),
        )
    }
}

/**
 * The letter grid over the whole Library: every letter as a square, the ones
 * with something under them in the accent, the rest dim and untappable.
 */
@Composable
internal fun LibraryLetterGrid(
    present: Set<Char>,
    onPick: (Char) -> Unit,
    onDismiss: () -> Unit,
) {
    com.darkvoidz.tunetable.ui.player.PlayerBackHandler(enabled = true, onBack = onDismiss)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(androidx.compose.ui.graphics.Color(0xF0080510))
            .clickable(
                interactionSource = null,
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = PAGE_GUTTER),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LIBRARY_LETTERS.chunked(LETTER_GRID_COLUMNS).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { letter ->
                        val on = letter in present
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .background(
                                    if (on) MaterialTheme.colorScheme.primary
                                    else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.08f),
                                )
                                .then(if (on) Modifier.clickable { onPick(letter) } else Modifier),
                            contentAlignment = Alignment.BottomStart,
                        ) {
                            Text(
                                text = letter.toString(),
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Light,
                                color = if (on) MaterialTheme.colorScheme.onPrimary
                                else androidx.compose.ui.graphics.Color.White.copy(alpha = 0.25f),
                                modifier = Modifier.padding(start = 8.dp, bottom = 2.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

private const val LETTER_GRID_COLUMNS = 4
