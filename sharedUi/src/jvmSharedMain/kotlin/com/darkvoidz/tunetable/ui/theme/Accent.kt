package com.darkvoidz.tunetable.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.SolidColor

/** An accent as two ends of a run: one colour for anything flat, both for a gradient. */
@Immutable
data class AccentColors(val start: Color, val end: Color) {
    companion object {
        /** The app icon's coral running to purple. */
        val Icon = AccentColors(Color(0xFFFF7A59), Color(0xFF7B2FF7))

        /**
         * One chosen colour, run into a deeper, slightly turned version of
         * itself so a gradient still has somewhere to go.
         */
        /** No accent: plain white for a dark theme, black for a light one. */
        fun mono(dark: Boolean): AccentColors =
            if (dark) AccentColors(Color.White, Color.White) else AccentColors(Color.Black, Color.Black)

        fun single(color: Color): AccentColors {
            val (h, s, v) = color.toHsv()
            return AccentColors(color, Color.hsv((h + 28f) % 360f, s, (v * 0.78f).coerceIn(0f, 1f)))
        }
    }
}

/**
 * How the accent colours the app — Settings → Appearance → Style.
 */
enum class AccentStyle {
    /** A hint of the accent in the backgrounds; the accent itself for highlights. */
    SUBTLE,

    /** Surfaces built from the accent's darkest shades, pale accent icons. */
    DEEP,

    /** A dark page under a soft glow of the accent; gradient fills, white icons. */
    GLOW,

    /** Surfaces in the accent's second colour, highlights in its first. */
    DUOTONE,

    /** A near-black page; highlights drawn as thin accent outlines. */
    NEON,
}

/**
 * TuneTable's accent, as chosen in Settings → Appearance → Accent colour.
 *
 * Held as Compose state, so everything drawn in it — a lit glyph, a switch,
 * the selected tab — follows a new choice at once. [Solid] is the colour for
 * anything drawn flat; [brush] and [sweep] are the full run, for the few marks
 * big enough to show a gradient. [style] decides how the accent is spent.
 */
object Accent {
    var colors: AccentColors by mutableStateOf(AccentColors.Icon)

    /** The style in force — see [AccentStyle]. */
    var style: AccentStyle by mutableStateOf(AccentStyle.SUBTLE)

    /**
     * No accent chosen (Settings → Accent colour → None): [colors] are plain
     * white or black, and nothing is washed with them.
     */
    var none: Boolean by mutableStateOf(false)

    /** The app's pages are dark. Set by the app; icons drawn on a light page darken to show. */
    var dark: Boolean by mutableStateOf(true)

    /**
     * The liked heart under None: red, as BitChord's was, since white or black
     * would say nothing about it being liked. Null to draw it in the accent.
     */
    val likedRed: Color? get() = if (none) LIKED_RED else null

    /** How much of the usual accent wash goes over cards, menus and drawers. */
    val washScale: Float get() = if (none) 0f else when (style) {
        AccentStyle.GLOW -> 1.4f
        AccentStyle.DUOTONE -> 1.8f
        AccentStyle.NEON -> 0f
        else -> 1f
    }

    /** The fill of a selected chip, segment or switch, as one colour. */
    val Fill: Color get() = if (style == AccentStyle.DEEP) Start.withLightness(DEEP_FILL_LIGHTNESS) else Start

    /** [Fill] as a brush: the full gradient under Glow. */
    val fillBrush: Brush get() = when (style) {
        AccentStyle.GLOW -> brush
        else -> SolidColor(Fill)
    }

    /** Neon draws a selected chip or segment as an outline rather than a fill. */
    val outlined: Boolean get() = style == AccentStyle.NEON

    /** Text or a glyph drawn on [Fill] (or inside Neon's outline). */
    val OnFill: Color get() = when (style) {
        AccentStyle.NEON -> Icon
        AccentStyle.DEEP, AccentStyle.GLOW -> Color.White
        else -> if (Fill.luminance() > 0.55f) Color.Black else Color.White
    }

    /** A plain icon drawn in the accent on a surface. */
    val Icon: Color get() = iconFor(style, onLight = !dark)

    /**
     * [Icon] as [style] would draw it. Deep's and Neon's pale accent and Glow's
     * white are made for their dark pages; [onLight], on a light page, they take
     * a deep shade of the accent instead, so they don't vanish into it.
     */
    fun iconFor(style: AccentStyle, onLight: Boolean = false): Color =
        if (onLight && style != AccentStyle.SUBTLE) Start.withLightness(LIGHT_PAGE_ICON_LIGHTNESS) else when (style) {
        AccentStyle.SUBTLE -> Start
        AccentStyle.DEEP -> Start.withLightness(0.80f)
        AccentStyle.GLOW -> Color.White
        AccentStyle.DUOTONE -> Start.withLightness(0.68f)
        AccentStyle.NEON -> Start.withLightness(0.66f)
    }

    /** Accent-coloured headline text, such as Home's greeting. */
    val headlineBrush: Brush get() = if (style == AccentStyle.NEON) brush else SolidColor(Icon)

    /** The round tile behind a Settings icon. */
    val tileBrush: Brush get() = if (none) SolidColor(Start.copy(alpha = NONE_TILE_ALPHA)) else when (style) {
        AccentStyle.DEEP -> SolidColor(Start.withLightness(0.30f))
        AccentStyle.DUOTONE -> SolidColor(Start)
        AccentStyle.NEON -> SolidColor(Color.Transparent)
        else -> brush
    }

    /** The glyph on [tileBrush]. */
    val TileGlyph: Color get() = if (none) Start else when (style) {
        AccentStyle.DEEP -> Start.withLightness(0.82f)
        AccentStyle.DUOTONE -> OnSolid
        AccentStyle.NEON -> Icon
        else -> Color.White
    }

    /**
     * A glyph drawn on [brush], as the selected tab's is: white, but black on
     * None's white in the dark theme, where white would vanish.
     */
    val OnBrush: Color get() = if (none && Start.luminance() > 0.5f) Color.Black else Color.White

    /** How thick Neon's outlines are drawn. */
    val OutlineWidth: Dp = 0.75.dp

    /** An outline drawn round tiles, the mini player and menus, if the style has one. */
    val Outline: Color? get() = if (style == AccentStyle.NEON) Start else null

    /**
     * The mini player's second line (the artist), given the [default] colour
     * and the plain [container]: a soft white on a dark bar, a little brighter
     * on Glow's gradient; [default] on a light one.
     */
    fun barSubtitle(default: Color, container: Color): Color = when {
        container.luminance() > 0.5f -> default
        style == AccentStyle.GLOW -> Color.White.copy(alpha = 0.82f)
        // A soft white rather than the theme's grey, which sinks into the
        // accent-tinted bar of every style but Neon's near-black.
        else -> Color.White.copy(alpha = 0.72f)
    }

    /** The mini player's fill, given the plain [container] it would otherwise have. */
    fun barBrush(container: Color): Brush = when {
        container.luminance() > 0.5f -> SolidColor(container)
        style == AccentStyle.GLOW -> brush
        style == AccentStyle.DUOTONE -> SolidColor(lerp(container, Start, 0.28f))
        else -> SolidColor(container)
    }

    val Start: Color get() = colors.start
    val End: Color get() = colors.end
    val Solid: Color get() = colors.start

    /** Text or a glyph drawn on [Solid]: black on a light accent, white on a dark one. */
    val OnSolid: Color get() = if (Solid.luminance() > 0.55f) Color.Black else Color.White

    /** The run, corner to corner across whatever it fills. */
    val brush: Brush get() = Brush.linearGradient(listOf(Start, End))

    /** The same run as an angle sweep, for a ring. */
    val sweep: Brush get() = Brush.sweepGradient(listOf(Start, End, Start))
}

/**
 * The accent as the player draws it — Settings → Appearance → Player style.
 * The player can take a style of its own; otherwise it follows [Accent.style].
 */
object PlayerAccent {
    /** The style picked for the player alone; null to follow the app's. */
    var override: AccentStyle? by mutableStateOf(null)

    /** Simple: every glyph plain white over the blurred cover, the accent nowhere. */
    var plain: Boolean by mutableStateOf(false)

    val style: AccentStyle get() = override ?: Accent.style
    val outlined: Boolean get() = style == AccentStyle.NEON
    // Under None the player keeps to white whatever the app's theme: it is
    // drawn over the cover, where None's black for the light theme would vanish.
    val Icon: Color get() = if (plain || Accent.none) Color.White else Accent.iconFor(style)
    val Start: Color get() = if (Accent.none) Color.White else Accent.Start
    val End: Color get() = if (Accent.none) Color.White else Accent.End
    val Solid: Color get() = if (Accent.none) Color.White else Accent.Solid
    val OnSolid: Color get() = if (Accent.none) Color.Black else Accent.OnSolid
    val OutlineWidth: Dp get() = Accent.OutlineWidth
    val brush: Brush get() = Accent.brush
}

/** Deep's fills: the accent's hue at this lightness. */
private const val DEEP_FILL_LIGHTNESS = 0.42f

/** This colour's hue and saturation at another lightness (0–1), as HSL has it. */
fun Color.withLightness(lightness: Float): Color {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val (hue, _, _) = toHsv()
    val l = (max + min) / 2f
    val d = max - min
    val saturation = if (d == 0f) 0f else d / (1f - kotlin.math.abs(2f * l - 1f))
    return Color.hsl(hue, saturation.coerceIn(0f, 1f), lightness.coerceIn(0f, 1f))
}

/** Hue (0–360), saturation and value (0–1) of an opaque colour. */
fun Color.toHsv(): Triple<Float, Float, Float> {
    val max = maxOf(red, green, blue)
    val min = minOf(red, green, blue)
    val delta = max - min
    val hue = when {
        delta == 0f -> 0f
        max == red -> 60f * (((green - blue) / delta) % 6f)
        max == green -> 60f * (((blue - red) / delta) + 2f)
        else -> 60f * (((red - green) / delta) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    val saturation = if (max == 0f) 0f else delta / max
    return Triple(hue, saturation, max)
}

/**
 * A selected chip, segment or button in the accent, as the style draws it:
 * filled with [Accent.fillBrush], or outlined under Neon.
 */
fun Modifier.accentFill(shape: Shape): Modifier =
    if (Accent.outlined) {
        border(Accent.OutlineWidth, Accent.Start, shape)
    } else {
        background(Accent.fillBrush, shape)
    }

/**
 * A round icon tile (already clipped to its circle) as the style draws it —
 * the same tile Settings uses: [Accent.tileBrush], ringed under Neon.
 */
fun Modifier.accentTile(): Modifier =
    // Panorama (see [SquareCorners]): the glyph alone, no badge behind it.
    if (SquareCorners.on) this else background(Accent.tileBrush).then(
        Accent.Outline?.let { border(Accent.OutlineWidth, it, CircleShape) } ?: Modifier,
    )

/** The outline round the selected card in a list: the gradient, or Neon's thin line. */
fun Modifier.accentSelectedBorder(shape: Shape): Modifier =
    // Panorama marks the chosen row with a thin bar of the accent down its leading edge.
    if (SquareCorners.on) {
        drawBehind {
            val bar = 3.dp.toPx()
            val x = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) 0f else size.width - bar
            drawRect(Accent.Start, topLeft = androidx.compose.ui.geometry.Offset(x, 0f), size = androidx.compose.ui.geometry.Size(bar, size.height))
        }
    } else Accent.Outline?.let { border(Accent.OutlineWidth, it, shape) } ?: border(1.dp, Accent.brush, shape)

/** Glow's soft light of the accent across the top of the page; nothing in any other style. */
fun Modifier.accentGlow(dark: Boolean): Modifier =
    if (Accent.style != AccentStyle.GLOW || !dark) {
        this
    } else {
        drawBehind { drawRect(accentGlowBrush(size.width, size.height, centreY = 0f)) }
    }

/**
 * The light [accentGlow] draws, for a page [pageWidth] by [pageHeight] whose
 * top edge is at [centreY] in the caller's coordinates — so a strip laid over
 * part of the page can draw the very same light where it covers it.
 */
fun accentGlowBrush(pageWidth: Float, pageHeight: Float, centreY: Float): Brush =
    Brush.radialGradient(
        0f to Accent.Start.copy(alpha = 0.42f),
        0.45f to Accent.End.copy(alpha = 0.20f),
        1f to Color.Transparent,
        center = Offset(pageWidth / 2f, centreY),
        radius = maxOf(pageWidth * 1.05f, pageHeight * 0.55f),
    )

/** Whether [accentGlow] draws anything on a page of [pageColor]. */
fun accentGlowOn(pageColor: Color): Boolean =
    Accent.style == AccentStyle.GLOW && pageColor.luminance() < 0.5f

/** The liked heart under None — see [Accent.likedRed]. */
private val LIKED_RED = Color(0xFFFA2D48)

/** None's icon tiles: a grey of the page's own ink rather than a solid disc of it. */
private const val NONE_TILE_ALPHA = 0.16f

/** How light an accent icon is drawn on a light page, in the styles made for dark ones. */
private const val LIGHT_PAGE_ICON_LIGHTNESS = 0.38f
