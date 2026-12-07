package com.darkvoidz.tunetable.desktop

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.ui.draw.shadow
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
    private const val KEY_LOOK = "desktop_look"
    private const val KEY_WINDOWS_ACCENT = "windows11_accent"

    /** What Panorama was saved as when it was one of the styles. */
    private const val PANORAMA_STYLE = "PANORAMA"

    /**
     * The desktop app's layouts — Settings → Appearance → Layout. TuneTable is the sidebar, page
     * and right rail, in any theme; Panorama has no sidebar and takes its colours from the playing
     * cover; Windows 11 is drawn the way Windows' own apps are, over Mica or Acrylic.
     */
    enum class Look(val label: String) { TUNETABLE("TuneTable"), PANORAMA("Panorama"), WINDOWS11("Windows 11") }

    private val _look = MutableStateFlow(storedLook())

    /** Which look is in force. */
    val look: StateFlow<Look> = _look

    /** The same, as Compose state, so whatever is drawn in one look redraws in the other at once. */
    private var lookState by mutableStateOf(_look.value)

    /** Whether the Windows 11 look is in force, for code that only needs to ask that. */
    val windows11: Boolean get() = lookState == Look.WINDOWS11

    /** Whether the TuneTable layout is in force: full sidebar, page and right rail. */
    val tunetable: Boolean get() = lookState == Look.TUNETABLE

    /** The layout in force, read as Compose state. */
    val current: Look get() = lookState

    /**
     * The saved layout. Panorama was once one of the styles rather than a layout, so a saved style
     * of Panorama, or nothing saved at all, opens in Panorama: the default until the new designs
     * are approved.
     */
    private fun storedLook(): Look {
        val persistence = DesktopPersistence()
        val saved = runCatching { Look.valueOf(persistence.string(KEY_LOOK, "")) }.getOrNull()
        val style = persistence.string(KEY_STYLE, "")
        val look = when {
            saved == Look.WINDOWS11 -> Look.WINDOWS11
            saved == Look.PANORAMA -> Look.PANORAMA
            style == PANORAMA_STYLE || style.isEmpty() -> Look.PANORAMA
            else -> saved ?: Look.TUNETABLE
        }
        // Windows 11's look needs the Windows 11 window to draw it in.
        return if (look == Look.WINDOWS11 && !DesktopWindowBackdrop.available) Look.PANORAMA else look
    }

    /**
     * Switches look. The TuneTable look paints its own ground in the chosen style and accent; the
     * Windows 11 look lets Windows' material (Mica or Acrylic) through and takes Windows' accent.
     */
    fun setLook(look: Look) {
        DesktopPersistence().saveString(KEY_LOOK, look.name)
        _look.value = look
        lookState = look
        applyAccent()
        DesktopWindowBackdrop.apply()
    }

    /**
     * The desktop's own themes, beyond the phone's: Graphite (neutral greys) and Ambient (the page
     * lit by the playing song's cover). TuneTable layout only. While one is picked the shared
     * pages draw in Subtle, and [Accent.style] stays SUBTLE.
     */
    enum class Extra(val label: String) { GRAPHITE("Graphite"), AMBIENT("Ambient") }

    private var extra: Extra? by mutableStateOf(null)

    val graphite: Boolean get() = tunetable && extra == Extra.GRAPHITE
    val ambient: Boolean get() = tunetable && extra == Extra.AMBIENT

    /**
     * Panorama, after the Zune desktop software: no sidebar, the sections as big lowercase words
     * across the top, huge page titles, the page near-black and lit by the playing cover, and the
     * full-art player.
     */
    val panorama: Boolean get() = lookState == Look.PANORAMA

    /** The page takes its colours from the playing song's cover: Ambient and Panorama. */
    val coverLit: Boolean get() = ambient || panorama

    /** The sidebar and player bar run edge to edge, not floating: every layout now. */
    val flush: Boolean get() = true

    /** Ambient's two colours, from the playing song's cover; set by [DesktopAmbientTracker]. */
    var ambientPrimary: Color by mutableStateOf(Color(0xFF3A2D5C))
    var ambientSecondary: Color by mutableStateOf(Color(0xFF1F3B5A))

    /** How much of the accent washes over menus and Settings cards: none in Graphite or Ambient. */
    val washScale: Float get() = if (graphite || ambient || panorama) 0f else Accent.washScale

    fun isExtra(e: Extra): Boolean = extra == e

    fun pickExtra(e: Extra) {
        extra = e
        Accent.style = AccentStyle.SUBTLE
        DesktopPersistence().saveString(KEY_STYLE, e.name)
    }

    /** Whether the TuneTable layout's theme is [style] (and not Graphite or Ambient). */
    fun isStyle(style: AccentStyle): Boolean = extra == null && Accent.style == style

    /**
     * Windows' accent, lightened as Windows itself shows it on a dark surface. Read on first use,
     * then again by [refreshWindowsAccent], so a change made in Windows' Settings arrives without
     * a restart.
     */
    private var cachedWindowsAccent: Color? = null
    private val windowsAccent: Color
        get() = cachedWindowsAccent ?: readWindowsAccent().also { cachedWindowsAccent = it }

    private fun readWindowsAccent(): Color {
        val fromRegistry = runCatching {
            val out = ProcessBuilder("reg", "query", "HKCU\\Software\\Microsoft\\Windows\\DWM", "/v", "AccentColor")
                .redirectErrorStream(true).start().inputStream.bufferedReader().readText()
            // REG_DWORD 0xAABBGGRR
            val hex = Regex("0x([0-9a-fA-F]{1,8})").find(out)?.groupValues?.get(1) ?: return@runCatching null
            val abgr = hex.toLong(16)
            Color(red = ((abgr and 0xFF)).toInt(), green = ((abgr shr 8) and 0xFF).toInt(), blue = ((abgr shr 16) and 0xFF).toInt())
        }.getOrNull()
        return (fromRegistry ?: Color(0xFF0078D4)).withLightness(0.70f)
    }

    /**
     * Reads Windows' accent again and, in the Windows 11 look, takes it up if it has changed.
     * Called whenever the window gets focus back: the accent is changed in Windows' own Settings,
     * so coming back from there is when a new one can have arrived. The registry is read off the
     * main thread; the colour is set back on the caller's.
     */
    suspend fun refreshWindowsAccent() {
        if (!windows11) return
        val fresh = withContext(Dispatchers.IO) { readWindowsAccent() }
        if (fresh == cachedWindowsAccent) return
        cachedWindowsAccent = fresh
        if (windows11 && windowsAccentPicked) Accent.colors = AccentColors(fresh, fresh)
    }

    /** Windows 11's accent choice: Windows' own colour, unless another is picked. */
    private val windowsAccentPicked: Boolean
        get() = DesktopPersistence().string(KEY_WINDOWS_ACCENT, WINDOWS_ACCENT) == WINDOWS_ACCENT

    private fun applyAccent() {
        val persistence = DesktopPersistence()
        val storedName = persistence.string(KEY_STYLE, AccentStyle.SUBTLE.name)
        // The theme is the TuneTable layout's alone; the other two draw the shared pages in Subtle.
        extra = Extra.entries.firstOrNull { it.name == storedName }.takeIf { tunetable }
        val stored = runCatching { AccentStyle.valueOf(storedName) }.getOrDefault(AccentStyle.SUBTLE)
        if (windows11) {
            Accent.none = false
            Accent.style = AccentStyle.SUBTLE
            val picked = persistence.string(KEY_WINDOWS_ACCENT, WINDOWS_ACCENT)
            Accent.colors = if (picked == WINDOWS_ACCENT) {
                AccentColors(windowsAccent, windowsAccent)
            } else {
                accentChoices.firstOrNull { it.first == picked && it.first != NONE }?.second ?: AccentColors(windowsAccent, windowsAccent)
            }
            return
        }
        val saved = persistence.string(KEY_ACCENT, DEFAULT_ACCENT)
        Accent.none = saved == NONE
        Accent.colors = accentChoices.firstOrNull { it.first == saved }?.second ?: AccentColors.Icon
        Accent.style = when {
            !tunetable || Accent.none || extra != null -> AccentStyle.SUBTLE
            else -> stored
        }
    }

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
        NONE to AccentColors.mono(dark = true),
        "TuneTable" to AccentColors.Icon,
        "Pink" to AccentColors.single(Color(0xFFF0517A)),
        "Coral" to AccentColors.single(Color(0xFFFF7A59)),
        "Amber" to AccentColors.single(Color(0xFFFFB020)),
        "Green" to AccentColors.single(Color(0xFF34C77B)),
        "Teal" to AccentColors.single(Color(0xFF22B8C9)),
        "Blue" to AccentColors.single(Color(0xFF4C8DFF)),
        "Purple" to AccentColors.single(Color(0xFF9B5CFF)),
    )

    /** Puts the saved look, style and accent in force. Called once, as the window opens. */
    fun load() {
        applyAccent()
    }

    fun setStyle(style: AccentStyle) {
        extra = null
        Accent.style = style
        DesktopPersistence().saveString(KEY_STYLE, style.name)
    }

    fun setAccent(name: String) {
        if (windows11) {
            DesktopPersistence().saveString(KEY_WINDOWS_ACCENT, name)
            applyAccent()
            return
        }
        if (accentChoices.none { it.first == name }) return
        DesktopPersistence().saveString(KEY_ACCENT, name)
        // None draws in Subtle, as on the phone: the other styles would put white on white.
        // The chosen style is kept, and comes back with any other accent.
        applyAccent()
    }

    /** The name of the accent in force, for Settings to mark. */
    val accentName: String get() = if (windows11) {
        DesktopPersistence().string(KEY_WINDOWS_ACCENT, WINDOWS_ACCENT)
    } else {
        accentChoices.firstOrNull { it.second == Accent.colors }?.first ?: DEFAULT_ACCENT
    }

    /** Windows 11's first accent choice: Windows' own colour, read from its settings. */
    const val WINDOWS_ACCENT = "Windows"

    /** The colour Windows' own accent swatch shows. */
    val windowsAccentSwatch: Color get() = windowsAccent

    /** The accent called None: BitChord's plain look, white on dark charcoal. */
    const val NONE = "None"

    /** The accent a first run starts on: the app icon's. */
    private const val DEFAULT_ACCENT = "TuneTable"

    /**
     * None in force, in TuneTable's own look and none of the desktop's own styles, which keep
     * their colours: a charcoal page and grey surfaces, as the phone's None in Dark.
     */
    val none: Boolean get() = Accent.none && tunetable && !graphite && !coverLit

    /** The page behind everything. */
    val page: Color get() = if (windows11) Color(0xFF202020) else if (graphite) Color(0xFF1B1B1D)
    else if (ambient) lerp(Color(0xFF0B0B0D), ambientPrimary, 0.16f)
    else if (panorama) lerp(Color(0xFF080708), ambientPrimary, 0.06f)
    else if (none) NONE_PAGE else when (Accent.style) {
        AccentStyle.NEON -> Color(0xFF000000)
        AccentStyle.DEEP -> Accent.Start.withLightness(0.055f)
        AccentStyle.DUOTONE -> lerp(Color(0xFF0E0E10), Accent.End, 0.07f)
        AccentStyle.GLOW -> lerp(Color(0xFF0C0C0E), Accent.Start, 0.03f)
        AccentStyle.SUBTLE -> lerp(Color(0xFF111113), Accent.Start, 0.03f)
    }

    /** The light across the top of the page, in the styles that have one. */
    val pageGlow: Brush? get() = if (windows11 || graphite) null
    else if (ambient) Brush.verticalGradient(listOf(ambientPrimary.copy(alpha = 0.38f), ambientSecondary.copy(alpha = 0.14f), Color.Transparent))
    else if (panorama) Brush.verticalGradient(listOf(ambientPrimary.copy(alpha = 0.30f), ambientSecondary.copy(alpha = 0.08f), Color.Transparent))
    else if (none) null
    else when (Accent.style) {
        AccentStyle.GLOW -> Brush.verticalGradient(listOf(Accent.Start.copy(alpha = 0.30f), Accent.End.copy(alpha = 0.10f), Color.Transparent))
        AccentStyle.DUOTONE -> Brush.verticalGradient(listOf(Accent.Start.copy(alpha = 0.22f), Accent.End.copy(alpha = 0.10f), Color.Transparent))
        AccentStyle.DEEP -> Brush.verticalGradient(listOf(Accent.Start.withLightness(0.28f).copy(alpha = 0.45f), Color.Transparent))
        else -> null
    }

    /** A menu's or dialog's fill: a step up from the page, in the style. */
    val menu: Color get() = if (graphite) Color(0xFF242427) else if (coverLit) lerp(page, Color.White, 0.09f) else if (none) NONE_SURFACE else when (Accent.style) {
        AccentStyle.NEON -> Color(0xFF0D0D0D)
        AccentStyle.DEEP -> Accent.Start.withLightness(0.13f)
        AccentStyle.DUOTONE -> lerp(Color(0xFF1E1E21), Accent.End, 0.16f)
        AccentStyle.GLOW -> lerp(Color(0xFF1E1E21), Accent.Start, 0.08f)
        AccentStyle.SUBTLE -> lerp(Color(0xFF1E1E21), Accent.Start, 0.05f)
    }

    /** The sidebar panel's fill. */
    val panel: Color get() = if (graphite) Color(0xFF151517) else if (panorama) Color.Transparent else if (ambient) Color.White.copy(alpha = 0.06f)
    else if (none) NONE_SURFACE.copy(alpha = 0.72f) else when (Accent.style) {
        AccentStyle.NEON -> Color(0xFF0D0D0D)
        AccentStyle.DEEP -> Accent.Start.withLightness(0.10f).copy(alpha = 0.85f)
        AccentStyle.DUOTONE -> lerp(Color(0xFF1A1A1D), Accent.End, 0.14f).copy(alpha = 0.85f)
        AccentStyle.GLOW -> lerp(Color(0xFF1A1A1D), Accent.Start, 0.06f).copy(alpha = 0.85f)
        AccentStyle.SUBTLE -> lerp(Color(0xFF19191B), Accent.Start, 0.03f)
    }

    /** The player bar's fill. */
    val barBrush: Brush get() = if (windows11) SolidColor(Color(0xEE1C1C1C))
    else if (graphite) SolidColor(Color(0xFF151517))
    else if (ambient) SolidColor(lerp(page, Color.White, 0.10f))
    else if (panorama) SolidColor(Color(0xF0080708))
    else if (none) SolidColor(NONE_SURFACE.copy(alpha = 0.82f))
    else when (Accent.style) {
        AccentStyle.NEON -> SolidColor(Color(0xFF0D0D0D))
        AccentStyle.DEEP -> SolidColor(Accent.Start.withLightness(0.30f))
        AccentStyle.GLOW, AccentStyle.DUOTONE -> Accent.brush
        AccentStyle.SUBTLE -> SolidColor(Accent.Start)
    }

    /** Glyphs and text on [barBrush]. */
    val onBar: Color get() = if (windows11 || graphite || coverLit || none) Color.White else when (Accent.style) {
        AccentStyle.NEON -> Accent.Icon
        AccentStyle.SUBTLE -> if (Accent.Start.luminance() > 0.6f) Color.Black else Color.White
        else -> Color.White
    }

    /** Neon's thin outline round the bar and panel; nothing in the other styles. */
    val outline: Color? get() = if (windows11 || graphite || coverLit) null else Accent.Outline

    /** Graphite's hairline between the sidebar, the page and the player bar. */
    val hairline: Color = Color(0xFF2B2B2F)
}

/** A selected sidebar item, chip or segment, as the style draws it. */
internal fun Modifier.desktopSelected(selected: Boolean, shape: androidx.compose.ui.graphics.Shape = DesktopLook.ItemShape): Modifier =
    if (selected) clip(shape).accentFill(shape) else clip(shape)

/** The text or glyph on a selected item. */
internal fun desktopOnSelected(selected: Boolean): Color = if (selected) Accent.OnFill else DesktopSecondary

/** Settings → Appearance: the layout, the TuneTable layout's theme, and the accent colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopStyleSettings() {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        Text("Layout", fontWeight = FontWeight.Medium)
        Text("How the window is laid out", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        FlowRow(Modifier.padding(top = 10.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            DesktopLook.Look.entries
                .filter { it != DesktopLook.Look.WINDOWS11 || DesktopWindowBackdrop.available }
                .forEach { look ->
                    DesktopStyleChip(look.label, DesktopLook.current == look) { DesktopLook.setLook(look) }
                }
        }
        if (DesktopLook.tunetable) {
            Text("Theme", fontWeight = FontWeight.Medium)
            Text("How the accent colours the app", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            FlowRow(Modifier.padding(top = 10.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val phoneThemes = listOf(
                    AccentStyle.SUBTLE to "Subtle",
                    AccentStyle.DUOTONE to "Duotone",
                    AccentStyle.DEEP to "Deep",
                    AccentStyle.GLOW to "Glow",
                    AccentStyle.NEON to "Neon",
                ).map { (style, label) -> Triple(label, { DesktopLook.isStyle(style) }, { DesktopLook.setStyle(style) }) }
                val desktopThemes = DesktopLook.Extra.entries.map { e ->
                    Triple(e.label, { DesktopLook.isExtra(e) }, { DesktopLook.pickExtra(e) })
                }
                // Under None the phone's themes have no colour to spend but Subtle's plain one.
                val offered = if (Accent.none) phoneThemes.take(1) + desktopThemes else phoneThemes + desktopThemes
                offered.forEach { (label, isOn, pick) -> DesktopStyleChip(label, isOn(), pick) }
            }
        } else {
            Text(
                if (DesktopLook.windows11) "Windows 11 draws over Mica or Acrylic, so it has no theme to choose."
                else "Panorama takes its colours from the playing cover, so it has no theme to choose.",
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .padding(bottom = 18.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.05f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            )
        }
        Text("Accent colour", fontWeight = FontWeight.Medium)
        Text(
            when {
                DesktopLook.windows11 -> "Windows' own accent, or pick one"
                DesktopLook.panorama -> "Highlights, the progress bar and buttons"
                else -> "Every layout"
            },
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val current = DesktopLook.accentName
            val swatches: List<Pair<String, Brush>> = buildList {
                if (DesktopLook.windows11) add(DesktopLook.WINDOWS_ACCENT to SolidColor(DesktopLook.windowsAccentSwatch))
                DesktopLook.accentChoices.forEach { (name, colors) ->
                    // None is the TuneTable layout's plain look: Windows 11 has its own grey.
                    if (name == DesktopLook.NONE && DesktopLook.windows11) return@forEach
                    add(
                        name to if (name == DesktopLook.NONE) {
                            Brush.linearGradient(0.5f to Color.White, 0.5f to Color(0xFF111111))
                        } else {
                            Brush.linearGradient(listOf(colors.start, colors.end))
                        },
                    )
                }
            }
            swatches.forEach { (name, brush) ->
                val on = name == current
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .then(if (on) Modifier.border(2.dp, Color.White, CircleShape) else Modifier)
                        .padding(if (on) 4.dp else 0.dp)
                        .clip(CircleShape)
                        .background(brush)
                        .clickable { DesktopLook.setAccent(name) },
                )
            }
        }
        Box(Modifier.height(4.dp))
    }
}

@Composable
private fun DesktopStyleChip(label: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .desktopSelected(on)
            .background(if (on) Color.Transparent else Color.White.copy(alpha = 0.07f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
    ) {
        Text(label, color = if (on) Accent.OnFill else Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The corners of a menu or dialog in the look in force. */
internal fun desktopMenuShape(): androidx.compose.ui.graphics.Shape =
    RoundedCornerShape(if (DesktopLook.windows11) 8.dp else 16.dp)

/**
 * A menu or dialog's own surface, in the look in force — never the frosted glass of the floating
 * bars, which sampled whatever was behind and read as a different app.
 *
 * TuneTable: a solid card in the style, tinted and washed with the accent, outlined under Neon,
 * as the phone's menus are. Windows 11: a WinUI flyout — dark grey, an 8dp corner, a one-pixel
 * light edge and a soft shadow.
 */
internal fun Modifier.desktopMenuSurface(shape: androidx.compose.ui.graphics.Shape): Modifier =
    if (DesktopLook.windows11) {
        shadow(16.dp, shape)
            .clip(shape)
            .background(Color(0xFF2C2C2C))
            .border(1.dp, Color.White.copy(alpha = 0.08f), shape)
    } else {
        val wash = 0.07f * DesktopLook.washScale
        shadow(20.dp, shape)
            .clip(shape)
            .background(DesktopLook.menu)
            .background(Brush.linearGradient(listOf(Accent.Start.copy(alpha = wash), Accent.End.copy(alpha = wash * 0.85f))))
            .then(DesktopLook.outline?.let { Modifier.border(1.dp, it, shape) } ?: Modifier)
    }

/** None's page: the phone's dark charcoal. */
private val NONE_PAGE = Color(0xFF1E1E1E)

/** None's cards, menus, sidebar and player bar: a step up from [NONE_PAGE]. */
private val NONE_SURFACE = Color(0xFF2C2C2E)
