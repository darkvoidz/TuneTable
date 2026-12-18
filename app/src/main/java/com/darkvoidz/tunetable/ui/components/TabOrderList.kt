package com.darkvoidz.tunetable.ui.components

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.darkvoidz.tunetable.R

/**
 * The main tabs, one row each: a handle to drag it up or down, its name, and a
 * switch. Home can't be switched off. Short enough (five rows) to need no
 * scrolling, so a drag only has to swap rows as it crosses their middles.
 */
@Composable
fun TabOrderList(
    order: List<Int>,
    hidden: Set<Int>,
    label: @Composable (Int) -> String,
    onReorder: (List<Int>) -> Unit,
    onHidden: (Int, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    var liveOrder by remember(order) { mutableStateOf(order) }
    var dragged by remember { mutableIntStateOf(-1) }
    var startIndex by remember { mutableIntStateOf(0) }
    var totalDrag by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }

    fun advance(delta: Float) {
        if (pitch <= 0f || dragged < 0) return
        var index = liveOrder.indexOf(dragged)
        totalDrag = (totalDrag + delta).coerceIn(-startIndex * pitch, (liveOrder.lastIndex - startIndex) * pitch)
        while (true) {
            val travelled = totalDrag / pitch
            val moved = (index - startIndex).toFloat()
            if (travelled > moved + 0.5f && index < liveOrder.lastIndex) {
                liveOrder = liveOrder.toMutableList().apply { add(index + 1, removeAt(index)) }
                index++
            } else if (travelled < moved - 0.5f && index > 0) {
                liveOrder = liveOrder.toMutableList().apply { add(index - 1, removeAt(index)) }
                index--
            } else {
                break
            }
        }
    }

    Column(modifier) {
        liveOrder.forEach { tab ->
            key(tab) {
                val isDragged = tab == dragged
                val home = tab == 0
                val on = home || tab !in hidden
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .zIndex(if (isDragged) 1f else 0f)
                        .onSizeChanged { pitch = it.height.toFloat() }
                        .graphicsLayer {
                            translationY = if (isDragged) {
                                totalDrag - (liveOrder.indexOf(tab) - startIndex) * pitch
                            } else {
                                0f
                            }
                            alpha = if (isDragged) 0.85f else 1f
                        }
                        .padding(end = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DragHandle,
                        contentDescription = stringResource(R.string.drag_to_reorder),
                        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                        modifier = Modifier
                            .padding(horizontal = 14.dp)
                            .size(20.dp)
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        dragged = tab
                                        startIndex = liveOrder.indexOf(tab)
                                        totalDrag = 0f
                                    },
                                    onDrag = { change, delta ->
                                        change.consume()
                                        advance(delta.y)
                                    },
                                    onDragEnd = {
                                        dragged = -1
                                        totalDrag = 0f
                                        if (liveOrder != order) onReorder(liveOrder)
                                    },
                                    onDragCancel = {
                                        dragged = -1
                                        totalDrag = 0f
                                        if (liveOrder != order) onReorder(liveOrder)
                                    },
                                )
                            },
                    )
                    Text(
                        label(tab),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (on) 1f else 0.5f),
                        modifier = Modifier.weight(1f),
                    )
                    if (home) {
                        Text(
                            stringResource(R.string.tab_always),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                        )
                    } else {
                        IosSwitch(checked = on, onCheckedChange = { onHidden(tab, !it) })
                    }
                }
            }
        }
    }
}
