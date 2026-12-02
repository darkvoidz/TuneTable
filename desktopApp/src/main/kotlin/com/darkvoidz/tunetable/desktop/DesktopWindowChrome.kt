package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowScope
import java.awt.MouseInfo

// The window's own frame, drawn by the application rather than by the system.

/** The strip where the system's title bar would have been. */
@Composable
internal fun DesktopTitleBar() {
    // Collected rather than read: [DesktopTitleBarSetting.active] is a plain call, so a composable
    // that only asks it never learns the answer changed.
    val enabled by DesktopTitleBarSetting.enabled.collectAsState()
    if (!DesktopPlatform.drawsOwnWindowFrame || !enabled) return
    DesktopTitleBarDragArea(
        Modifier
            .fillMaxWidth()
            .height(CAPTION_HEIGHT)
            .desktopWindowGlass(),
    ) {
        Box(Modifier.fillMaxSize()) {
            DesktopWindowButtons(Modifier.align(Alignment.TopEnd))
        }
    }
}

/** Whether there is a title bar at all. */
internal object DesktopTitleBarSetting {

    internal const val KEY = "window_title_bar"

    private val _enabled = MutableStateFlow(DesktopPersistence().boolean(KEY, false))

    /** What Settings shows and writes. */
    val enabled: StateFlow<Boolean> = _enabled

    fun set(value: Boolean) {
        DesktopPersistence().saveBoolean(KEY, value)
        _enabled.value = value
    }
}

/** What the caption buttons act on. */
internal class DesktopWindowActions(
    val minimize: () -> Unit,
    val toggleMaximize: () -> Unit,
    val close: () -> Unit,
)

internal val LocalDesktopWindowActions = staticCompositionLocalOf<DesktopWindowActions?> { null }

/** The window, for the drag area. */
internal val LocalDesktopWindowScope = staticCompositionLocalOf<WindowScope?> { null }

/** A region that moves the window, and maximizes it on a double click. */
@Composable
internal fun DesktopTitleBarDragArea(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit = {},
) {
    val scope = LocalDesktopWindowScope.current
    val actions = LocalDesktopWindowActions.current
    if (!DesktopPlatform.drawsOwnWindowFrame || scope == null) {
        Box(modifier) { content() }
        return
    }
    // Behind the content rather than around it. Wrapped around it, the drag area saw every press
    // in the toolbar too — dragging the volume slider moved the window with it. As a sibling
    // underneath, anything with its own pointer input (buttons, sliders) is hit first and the
    // press never reaches here; only empty toolbar falls through to move the window.
    Box(modifier) {
        Box(Modifier.matchParentSize().captionPress(scope, actions))
        content()
    }
}

/** The caption buttons. In the title bar when there is one, otherwise on the toolbar. */
@Composable
internal fun DesktopWindowButtons(modifier: Modifier = Modifier) {
    if (!DesktopPlatform.drawsOwnWindowFrame) return
    val actions = LocalDesktopWindowActions.current ?: return
    val maximized by DesktopWindowMode.maximized.collectAsState()
    // Windows 11's own caption buttons: three 46×32 tiles in the top-right corner, flat until
    // hovered, the close one red under the pointer; thin glyphs in the system's weight.
    Row(modifier.height(CAPTION_BUTTON_HEIGHT), verticalAlignment = Alignment.Top) {
        CaptionButton("Minimize", onClick = actions.minimize) { glyph ->
            val half = GLYPH_HALF.toPx()
            drawLine(glyph, Offset(center.x - half, center.y), Offset(center.x + half, center.y), HAIRLINE.toPx())
        }
        CaptionButton(if (maximized) "Restore" else "Maximize", onClick = actions.toggleMaximize) { glyph ->
            val half = GLYPH_HALF.toPx()
            val line = HAIRLINE.toPx()
            val stroke = Stroke(line)
            if (maximized) {
                // Restore: a square with another behind it, up and to the right.
                val step = 2.dp.toPx()
                val front = half * 2 - step
                drawRect(glyph, Offset(center.x - half, center.y - half + step), Size(front, front), style = stroke)
                drawLine(glyph, Offset(center.x - half + step, center.y - half), Offset(center.x + half, center.y - half), line)
                drawLine(glyph, Offset(center.x + half, center.y - half), Offset(center.x + half, center.y + half - step), line)
            } else {
                drawRect(glyph, Offset(center.x - half, center.y - half), Size(half * 2, half * 2), style = stroke)
            }
        }
        CaptionButton("Close", close = true, onClick = actions.close) { glyph ->
            val half = GLYPH_HALF.toPx()
            val line = HAIRLINE.toPx()
            drawLine(glyph, Offset(center.x - half, center.y - half), Offset(center.x + half, center.y + half), line)
            drawLine(glyph, Offset(center.x + half, center.y - half), Offset(center.x - half, center.y + half), line)
        }
    }
}

@Composable
private fun CaptionButton(
    label: String,
    close: Boolean = false,
    onClick: () -> Unit,
    glyph: androidx.compose.ui.graphics.drawscope.DrawScope.(Color) -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val hovered by interaction.collectIsHoveredAsState()
    val pressed by interaction.collectIsPressedAsState()
    val fill = when {
        close && pressed -> CLOSE_PRESSED
        close && hovered -> CLOSE_HOVER
        pressed -> Color.White.copy(alpha = 0.04f)
        hovered -> Color.White.copy(alpha = 0.08f)
        else -> Color.Transparent
    }
    val ink = if (close && (hovered || pressed)) Color.White else Color.White.copy(alpha = if (pressed) 0.6f else 0.9f)
    Box(
        Modifier
            .size(width = CAPTION_BUTTON_WIDTH, height = CAPTION_BUTTON_HEIGHT)
            .hoverable(interaction)
            // The arrow, not the hand: this is window furniture.
            .pointerHoverIcon(PointerIcon.Default)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .semantics { contentDescription = label }
            .drawBehind {
                drawRect(fill)
                glyph(ink)
            },
    )
}

/** Windows 11's caption metrics. */
private val CAPTION_BUTTON_WIDTH = 46.dp
private val CAPTION_BUTTON_HEIGHT = 32.dp
private val CAPTION_HEIGHT = 32.dp

/** Half the width of a glyph (10px at 100%), and the weight every one is drawn at. */
private val GLYPH_HALF = 5.dp
private val HAIRLINE = 1.dp

private val CLOSE_HOVER = Color(0xFFC42B1C)
private val CLOSE_PRESSED = Color(0xFFC83C31)

/**
 * A press on empty caption: moves the window, and a second one in quick succession maximizes it,
 * the way the system caption always has.
 *
 * On Windows the move is handed to the system ([DesktopWindowsFrame.startDrag]), which runs its own
 * move loop — DWM slides the window, Aero Snap works, and no edge is left exposed to paint white.
 * The double click is counted here rather than left to Windows: the area is client area as far as
 * Windows knows, so it never sends the caption's own double click. Without the native frame the
 * window is moved from the pointer, as WindowDraggableArea did.
 */
private fun Modifier.captionPress(scope: WindowScope, actions: DesktopWindowActions?): Modifier =
    pointerInput(scope, actions) {
        var lastPressAt = 0L
        var lastPressPosition = Offset.Zero
        awaitEachGesture {
            val down = awaitFirstDown()
            val double = down.uptimeMillis - lastPressAt <= viewConfiguration.doubleTapTimeoutMillis &&
                (down.position - lastPressPosition).getDistance() <= viewConfiguration.touchSlop
            if (double) {
                lastPressAt = 0L
                down.consume()
                actions?.toggleMaximize()
                return@awaitEachGesture
            }
            lastPressAt = down.uptimeMillis
            lastPressPosition = down.position
            if (DesktopWindowsFrame.startDrag()) return@awaitEachGesture
            val window = scope.window
            val windowAtStart = window.location
            val pointerAtStart = MouseInfo.getPointerInfo()?.location ?: return@awaitEachGesture
            drag(down.id) {
                val pointer = MouseInfo.getPointerInfo()?.location ?: return@drag
                window.setLocation(
                    windowAtStart.x + pointer.x - pointerAtStart.x,
                    windowAtStart.y + pointer.y - pointerAtStart.y,
                )
            }
        }
    }
