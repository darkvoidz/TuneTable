package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.AccentColors
import com.darkvoidz.tunetable.ui.theme.AccentStyle
import com.darkvoidz.tunetable.ui.theme.accentFill
import com.darkvoidz.tunetable.ui.theme.withLightness

/**
 * TuneTable's own look on the desktop: the phone's five styles (Settings → Appearance → Style)
 * and its accent, drawn with rounded-square corners rather than the phone's pills.
 *
 * The style and accent live in the shared [Accent] object, so the player and every shared page
 * follow them too; this file only remembers them between runs and says what the desktop's own
 * chrome — the sidebar, the player bar, the page behind them — looks like in each.
 */
internal object DesktopLook {
    private const val KEY_STYLE = "tunetable_style"
    private const val KEY_ACCENT = "tunetable_accent"

    /** The floating sidebar panel. */
    val SidebarShape = RoundedCornerShape(15.dp)

    /** The player bar along the bottom. */
    val BarShape = RoundedCornerShape(16.dp)

    /** A sidebar item, a chip, a segment. */
    val ItemShape = RoundedCornerShape(9.dp)

    /** A card. */
    val CardShape = RoundedCornerShape(14.dp)

    /** A song row. */
    val RowShape = RoundedCornerShape(10.dp)

    /** The accents offered in Settings: the app icon's run first, then single colours. */
    val accentChoices: List<Pair<String, AccentColors>> = listOf(
        "TuneTable" to AccentColors.Icon,
        "Pink" to AccentColors.single(Color(0xFFF0517A)),
        "Coral" to AccentColors.single(Color(0xFFFF7A59)),
        "Amber" to AccentColors.single(Color(0xFFFFB020)),
        "Green" to AccentColors.single(Color(0xFF34C77B)),
        "Teal" to AccentColors.single(Color(0xFF22B8C9)),
        "Blue" to AccentColors.single(Color(0xFF4C8DFF)),
        "Purple" to AccentColors.single(Color(0xFF9B5CFF)),
    )

    /** Puts the saved style and accent in force. Called once, as the window opens. */
    fun load() {
        val persistence = DesktopPersistence()
        Accent.style = runCatching { AccentStyle.valueOf(persistence.string(KEY_STYLE, AccentStyle.SUBTLE.name)) }
            .getOrDefault(AccentStyle.SUBTLE)
        val saved = persistence.string(KEY_ACCENT, accentChoices.first().first)
        Accent.colors = accentChoices.firstOrNull { it.first == saved }?.second ?: AccentColors.Icon
    }

    fun setStyle(style: AccentStyle) {
        Accent.style = style
        DesktopPersistence().saveString(KEY_STYLE, style.name)
    }

    fun setAccent(name: String) {
        val colors = accentChoices.firstOrNull { it.first == name }?.second ?: return
        Accent.colors = colors
        DesktopPersistence().saveString(KEY_ACCENT, name)
    }

    /** The name of the accent in force, for Settings to mark. */
    val accentName: String get() = accentChoices.firstOrNull { it.second == Accent.colors }?.first ?: accentChoices.first().first

    /** The page behind everything. */
    val page: Color get() = when (Accent.style) {
        AccentStyle.NEON -> Color(0xFF000000)
        AccentStyle.DEEP -> Accent.Start.withLightness(0.055f)
        AccentStyle.DUOTONE -> lerp(Color(0xFF0E0E10), Accent.End, 0.07f)
        AccentStyle.GLOW -> lerp(Color(0xFF0C0C0E), Accent.Start, 0.03f)
        AccentStyle.SUBTLE -> lerp(Color(0xFF111113), Accent.Start, 0.03f)
    }

    /** The light across the top of the page, in the styles that have one. */
    val pageGlow: Brush? get() = when (Accent.style) {
        AccentStyle.GLOW -> Brush.verticalGradient(listOf(Accent.Start.copy(alpha = 0.30f), Accent.End.copy(alpha = 0.10f), Color.Transparent))
        AccentStyle.DUOTONE -> Brush.verticalGradient(listOf(Accent.Start.copy(alpha = 0.22f), Accent.End.copy(alpha = 0.10f), Color.Transparent))
        AccentStyle.DEEP -> Brush.verticalGradient(listOf(Accent.Start.withLightness(0.28f).copy(alpha = 0.45f), Color.Transparent))
        else -> null
    }

    /** The sidebar panel's fill. */
    val panel: Color get() = when (Accent.style) {
        AccentStyle.NEON -> Color(0xFF0D0D0D)
        AccentStyle.DEEP -> Accent.Start.withLightness(0.10f).copy(alpha = 0.85f)
        AccentStyle.DUOTONE -> lerp(Color(0xFF1A1A1D), Accent.End, 0.14f).copy(alpha = 0.85f)
        AccentStyle.GLOW -> lerp(Color(0xFF1A1A1D), Accent.Start, 0.06f).copy(alpha = 0.85f)
        AccentStyle.SUBTLE -> lerp(Color(0xFF19191B), Accent.Start, 0.03f)
    }

    /** The player bar's fill. */
    val barBrush: Brush get() = when (Accent.style) {
        AccentStyle.NEON -> SolidColor(Color(0xFF0D0D0D))
        AccentStyle.DEEP -> SolidColor(Accent.Start.withLightness(0.30f))
        AccentStyle.GLOW, AccentStyle.DUOTONE -> Accent.brush
        AccentStyle.SUBTLE -> SolidColor(Accent.Start)
    }

    /** Glyphs and text on [barBrush]. */
    val onBar: Color get() = when (Accent.style) {
        AccentStyle.NEON -> Accent.Icon
        AccentStyle.SUBTLE -> if (Accent.Start.luminance() > 0.6f) Color.Black else Color.White
        else -> Color.White
    }

    /** Neon's thin outline round the bar and panel; nothing in the other styles. */
    val outline: Color? get() = Accent.Outline
}

/** A selected sidebar item, chip or segment, as the style draws it. */
internal fun Modifier.desktopSelected(selected: Boolean, shape: androidx.compose.ui.graphics.Shape = DesktopLook.ItemShape): Modifier =
    if (selected) clip(shape).accentFill(shape) else clip(shape)

/** The text or glyph on a selected item. */
internal fun desktopOnSelected(selected: Boolean): Color = if (selected) Accent.OnFill else DesktopSecondary

/** Settings → Appearance: the five styles and the accent colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopStyleSettings() {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text("Style", fontWeight = FontWeight.Medium)
        Text("How the accent colours the app — the same five styles as the phone", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                AccentStyle.SUBTLE to "Subtle",
                AccentStyle.NEON to "Neon",
                AccentStyle.DUOTONE to "Duotone",
                AccentStyle.DEEP to "Deep",
                AccentStyle.GLOW to "Glow",
            ).forEach { (style, label) ->
                val on = Accent.style == style
                Box(
                    Modifier
                        .desktopSelected(on)
                        .background(if (on) Color.Transparent else Color.White.copy(alpha = 0.07f))
                        .clickable { DesktopLook.setStyle(style) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Text(label, color = if (on) Accent.OnFill else Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Text("Accent colour", fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 18.dp))
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val current = DesktopLook.accentName
            DesktopLook.accentChoices.forEach { (name, colors) ->
                val on = name == current
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
                        .padding(if (on) 4.dp else 0.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(colors.start, colors.end)))
                        .clickable { DesktopLook.setAccent(name) },
                )
            }
        }
        Box(Modifier.height(4.dp))
    }
}
