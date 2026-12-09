package com.darkvoidz.tunetable.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Whether every rounded corner in the app is drawn square: on in the phone's
 * Panorama layout, whose look has no rounded corners anywhere. Set once by the
 * app (see MainActivity) and read as each shape is drawn, so the shapes kept in
 * plain values keep up with it too. Off everywhere else, the desktop included.
 */
object SquareCorners {
    var on: Boolean by mutableStateOf(false)
}

/**
 * Compose's rounded rectangle, unchanged — until [SquareCorners] is on, when it
 * draws as a plain rectangle. The app's files import this in place of
 * `androidx.compose.foundation.shape.RoundedCornerShape`, with the same
 * overloads, so a call site reads exactly as it always did.
 */
class AppRoundedCornerShape internal constructor(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        AppRoundedCornerShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline = if (SquareCorners.on || topStart + topEnd + bottomEnd + bottomStart == 0f) {
        Outline.Rectangle(size.toRect())
    } else {
        val ltr = layoutDirection == LayoutDirection.Ltr
        Outline.Rounded(
            RoundRect(
                rect = size.toRect(),
                topLeft = CornerRadius(if (ltr) topStart else topEnd),
                topRight = CornerRadius(if (ltr) topEnd else topStart),
                bottomRight = CornerRadius(if (ltr) bottomEnd else bottomStart),
                bottomLeft = CornerRadius(if (ltr) bottomStart else bottomEnd),
            ),
        )
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is AppRoundedCornerShape) return false
        return topStart == other.topStart && topEnd == other.topEnd &&
            bottomEnd == other.bottomEnd && bottomStart == other.bottomStart
    }

    override fun hashCode(): Int {
        var result = topStart.hashCode()
        result = 31 * result + topEnd.hashCode()
        result = 31 * result + bottomEnd.hashCode()
        result = 31 * result + bottomStart.hashCode()
        return result
    }

    override fun toString() = "AppRoundedCornerShape(topStart=$topStart, topEnd=$topEnd, bottomEnd=$bottomEnd, bottomStart=$bottomStart)"
}

fun RoundedCornerShape(corner: CornerSize) = AppRoundedCornerShape(corner, corner, corner, corner)

fun RoundedCornerShape(size: Dp) = RoundedCornerShape(CornerSize(size))

fun RoundedCornerShape(size: Float) = RoundedCornerShape(CornerSize(size))

fun RoundedCornerShape(percent: Int) = RoundedCornerShape(CornerSize(percent))

fun RoundedCornerShape(
    topStart: Dp = 0.dp,
    topEnd: Dp = 0.dp,
    bottomEnd: Dp = 0.dp,
    bottomStart: Dp = 0.dp,
) = AppRoundedCornerShape(CornerSize(topStart), CornerSize(topEnd), CornerSize(bottomEnd), CornerSize(bottomStart))

fun RoundedCornerShape(
    topStart: Float = 0.0f,
    topEnd: Float = 0.0f,
    bottomEnd: Float = 0.0f,
    bottomStart: Float = 0.0f,
) = AppRoundedCornerShape(CornerSize(topStart), CornerSize(topEnd), CornerSize(bottomEnd), CornerSize(bottomStart))

fun RoundedCornerShape(
    topStartPercent: Int = 0,
    topEndPercent: Int = 0,
    bottomEndPercent: Int = 0,
    bottomStartPercent: Int = 0,
) = AppRoundedCornerShape(
    CornerSize(topStartPercent),
    CornerSize(topEndPercent),
    CornerSize(bottomEndPercent),
    CornerSize(bottomStartPercent),
)
