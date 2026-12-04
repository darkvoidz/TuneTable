package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.LocalScrollbarStyle
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * A slim scroll bar for a long page, drawn in the look's colours: thin and faint until the
 * pointer is on it, and draggable like any Windows scroll bar.
 */
@Composable
internal fun DesktopScrollbar(state: LazyListState, modifier: Modifier = Modifier) {
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier.fillMaxHeight().padding(vertical = 8.dp),
        style = desktopScrollbarStyle(),
    )
}

/** The same bar for a plain scrolling column. */
@Composable
internal fun DesktopScrollbar(state: ScrollState, modifier: Modifier = Modifier) {
    VerticalScrollbar(
        adapter = rememberScrollbarAdapter(state),
        modifier = modifier.fillMaxHeight().padding(vertical = 8.dp),
        style = desktopScrollbarStyle(),
    )
}

/**
 * A column that scrolls, with [DesktopScrollbar] along its right edge: Settings pages longer
 * than the window, which a mouse without a wheel otherwise can't get to the end of.
 */
@Composable
internal fun DesktopScrollColumn(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Row(modifier) {
        Column(Modifier.weight(1f).verticalScroll(scroll), content = content)
        // Only when there is something to scroll to.
        if (scroll.maxValue > 0) DesktopScrollbar(scroll, Modifier.padding(start = 4.dp))
    }
}

@Composable
private fun desktopScrollbarStyle() = LocalScrollbarStyle.current.copy(
    thickness = 8.dp,
    shape = RoundedCornerShape(4.dp),
    unhoverColor = Color.White.copy(alpha = 0.18f),
    hoverColor = Color.White.copy(alpha = 0.42f),
)
