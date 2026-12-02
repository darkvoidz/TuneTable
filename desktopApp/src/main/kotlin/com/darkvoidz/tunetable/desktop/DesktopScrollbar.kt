package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.LocalScrollbarStyle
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
        style = LocalScrollbarStyle.current.copy(
            thickness = 8.dp,
            shape = RoundedCornerShape(4.dp),
            unhoverColor = Color.White.copy(alpha = 0.18f),
            hoverColor = Color.White.copy(alpha = 0.42f),
        ),
    )
}
