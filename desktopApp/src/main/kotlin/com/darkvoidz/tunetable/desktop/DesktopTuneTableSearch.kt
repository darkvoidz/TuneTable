package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.data.model.EntityType
import com.darkvoidz.tunetable.data.model.MoodGenre
import com.darkvoidz.tunetable.data.model.MoodGenreSection
import com.darkvoidz.tunetable.data.model.ROW_ART_PX
import com.darkvoidz.tunetable.data.model.SearchHistoryEntity
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Search in the TuneTable layout: a huge title and a big field over the page. With nothing typed
 * the page is your recent searches as chips and every Explore category as a colour tile; once
 * something is typed, [results] (the shared results list) takes the room below the field.
 * Outside the TuneTable layout it is [results] alone, as before.
 */
@Composable
internal fun TuneTableSearchFrame(
    on: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    focusRequested: Boolean,
    onFocusHandled: () -> Unit,
    landing: (@Composable () -> Unit)?,
    results: @Composable () -> Unit,
) {
    if (!on) {
        results()
        return
    }
    Column(Modifier.fillMaxSize()) {
        TuneTableSearchHeader(query, onQueryChange, onSearch, focusRequested, onFocusHandled)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (landing != null) landing() else results()
        }
    }
}

@Composable
private fun TuneTableSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    focusRequested: Boolean,
    onFocusHandled: () -> Unit,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(focusRequested) {
        if (focusRequested) {
            runCatching { focusRequester.requestFocus() }
            onFocusHandled()
        }
    }
    val gutter = DesktopPageGutter
    val shape = RoundedCornerShape(30.dp)
    Column(Modifier.fillMaxWidth().padding(start = gutter, end = gutter, top = 4.dp, bottom = 18.dp)) {
        Text("Search", fontWeight = FontWeight.Black, fontSize = 60.sp, lineHeight = 60.sp)
        Spacer(Modifier.height(18.dp))
        Box(
            Modifier
                .widthIn(max = 760.dp)
                .fillMaxWidth()
                .height(60.dp)
                .clip(shape)
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, DesktopLook.outline ?: Color.White.copy(alpha = 0.12f), shape)
                .clickable { focusRequester.requestFocus() }
                .padding(start = 22.dp, end = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown && event.key == Key.Enter) {
                            onSearch()
                            true
                        } else {
                            false
                        }
                    },
                singleLine = true,
                textStyle = MaterialTheme.typography.titleMedium.copy(color = Color.White),
                cursorBrush = SolidColor(DesktopAccent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { onSearch() }),
                decorationBox = { inner ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(TuneTableIcons.Search, contentDescription = null, tint = DesktopSecondary, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.size(14.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) {
                                Text("What do you want to hear?", color = DesktopSecondary, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                            }
                            inner()
                        }
                        if (query.isNotEmpty()) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Clear",
                                tint = DesktopSecondary,
                                modifier = Modifier.size(32.dp).clip(CircleShape).clickable { onQueryChange("") }.padding(6.dp),
                            )
                        } else {
                            Text(
                                "Ctrl K",
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color.White.copy(alpha = 0.08f))
                                    .padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                },
            )
        }
    }
}

/** The page before anything is typed: recent searches as chips, then every category as a tile. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TuneTableSearchLanding(
    history: List<SearchHistoryEntity>,
    sections: List<MoodGenreSection>,
    contentPadding: PaddingValues,
    onHistoryClick: (SearchHistoryEntity) -> Unit,
    onHistoryRemove: (String) -> Unit,
    onHistoryClear: () -> Unit,
    onCategoryClick: (MoodGenre) -> Unit,
) {
    val gutter = DesktopPageGutter
    val moods = remember(sections) { sections.flatMap { it.items }.distinctBy { "${it.browseId}|${it.params}" } }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = when {
            maxWidth > 1100.dp -> 5
            maxWidth > 760.dp -> 4
            else -> 3
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
            if (history.isNotEmpty()) {
                item(key = "recent") {
                    Column(Modifier.padding(start = gutter, end = gutter, bottom = 28.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Recent searches", fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, modifier = Modifier.weight(1f))
                            Text(
                                "Clear all",
                                color = DesktopSecondary,
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onHistoryClear).padding(6.dp),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            history.take(RECENT_CHIPS).forEachIndexed { index, entity ->
                                RecentChip(entity, index, onClick = { onHistoryClick(entity) }, onRemove = { onHistoryRemove(entity.id) })
                            }
                        }
                    }
                }
            }
            if (moods.isNotEmpty()) {
                item(key = "browseTitle") {
                    Text(
                        "Browse all",
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 20.sp,
                        modifier = Modifier.padding(start = gutter, end = gutter, bottom = 14.dp),
                    )
                }
                items(moods.chunked(columns), key = { row -> "browse:${row.first().browseId}|${row.first().params}" }) { row ->
                    Row(
                        Modifier.fillMaxWidth().padding(start = gutter, end = gutter, bottom = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        row.forEachIndexed { i, mood ->
                            ExplorePoster(mood, i + moods.indexOf(row.first()), height = 118.dp, big = false, modifier = Modifier.weight(1f), enter = 2 + i + moods.indexOf(row.first())) {
                                onCategoryClick(mood)
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentChip(entity: SearchHistoryEntity, index: Int, onClick: () -> Unit, onRemove: () -> Unit) {
    val shape = RoundedCornerShape(26.dp)
    val artShape = if (entity.entityType == EntityType.ARTIST) CircleShape else RoundedCornerShape(8.dp)
    Row(
        Modifier
            .desktopEnter(index)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.07f))
            .desktopHoverWash()
            .clickable(onClick = onClick)
            .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DesktopArtwork(entity.artworkUrl, Modifier.size(36.dp).clip(artShape), px = ROW_ART_PX)
        Spacer(Modifier.size(10.dp))
        Column(Modifier.widthIn(max = 200.dp)) {
            Text(entity.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
            Text(entity.subtitle, color = DesktopSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.size(4.dp))
        Icon(
            Icons.Rounded.Close,
            contentDescription = "Remove",
            tint = DesktopSecondary,
            modifier = Modifier.size(28.dp).clip(CircleShape).clickable(onClick = onRemove).padding(6.dp),
        )
    }
}

private const val RECENT_CHIPS = 12

/** Ctrl K (or Cmd K) from anywhere in the window: the app counts presses and opens Search. */
internal object DesktopSearchShortcut {
    private val pressed = MutableStateFlow(0)
    val requests: StateFlow<Int> = pressed

    fun onWindowKey(event: KeyEvent): Boolean {
        val modifier = event.isCtrlPressed || event.isMetaPressed
        if (event.type != KeyEventType.KeyDown || event.key != Key.K || !modifier) return false
        pressed.value++
        return true
    }
}
