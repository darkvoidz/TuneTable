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

    /** The two looks the desktop app has — Settings → Appearance → Look. */
    enum class Look { TUNETABLE, WINDOWS11 }

    private val _look = MutableStateFlow(
        runCatching { Look.valueOf(DesktopPersistence().string(KEY_LOOK, Look.TUNETABLE.name)) }
            .getOrDefault(Look.TUNETABLE)
            // Windows 11's look needs the Windows 11 window to draw it in.
            .let { if (it == Look.WINDOWS11 && !DesktopWindowBackdrop.available) Look.TUNETABLE else it },
    )

    /** Which look is in force. */
    val look: StateFlow<Look> = _look

    /** The same, as Compose state, so whatever is drawn in one look redraws in the other at once. */
    private var lookState by mutableStateOf(_look.value)

    /** Whether the Windows 11 look is in force, for code that only needs to ask that. */
    val windows11: Boolean get() = lookState == Look.WINDOWS11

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
     * The desktop's own styles, beyond the phone's: Graphite (neutral greys, the sidebar and player
     * bar flush against the window's edges) and Ambient (the page lit by the playing song's cover).
     * While one is picked the shared pages draw in Subtle, and [Accent.style] stays SUBTLE.
     */
    enum class Extra(val label: String) { GRAPHITE("Graphite"), AMBIENT("Ambient"), PANORAMA("Panorama") }

    private var extra: Extra? by mutableStateOf(null)

    val graphite: Boolean get() = !windows11 && extra == Extra.GRAPHITE
    val ambient: Boolean get() = !windows11 && extra == Extra.AMBIENT

    /**
     * Panorama, after the Zune desktop software: no sidebar, the sections as big lowercase words
     * across the top, huge page titles, the page near-black and lit by the playing cover, and the
     * full-art player.
     */
    val panorama: Boolean get() = !windows11 && extra == Extra.PANORAMA

    /** The page takes its colours from the playing song's cover: Ambient and Panorama. */
    val coverLit: Boolean get() = ambient || panorama

    /** The sidebar and player bar run edge to edge, not floating: Windows 11 and Graphite. */
    val flush: Boolean get() = windows11 || graphite || panorama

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
        if (windows11) Accent.colors = AccentColors(fresh, fresh)
    }

    private fun applyAccent() {
        // Panorama until another style is picked: the desktop's own, and the only one finished.
        val storedName = DesktopPersistence().string(KEY_STYLE, Extra.PANORAMA.name)
        extra = Extra.entries.firstOrNull { it.name == storedName }
        if (windows11) {
            Accent.none = false
            Accent.style = AccentStyle.SUBTLE
            Accent.colors = AccentColors(windowsAccent, windowsAccent)
        } else {
            val persistence = DesktopPersistence()
            val stored = runCatching { AccentStyle.valueOf(storedName) }
                .getOrDefault(AccentStyle.SUBTLE)
            // Neon isn't offered on the desktop; anyone who had it moves to Subtle.
            Accent.style = if (stored == AccentStyle.NEON) AccentStyle.SUBTLE else stored
            if (stored == AccentStyle.NEON) persistence.saveString(KEY_STYLE, AccentStyle.SUBTLE.name)
            val saved = persistence.string(KEY_ACCENT, DEFAULT_ACCENT)
            Accent.none = saved == NONE
            Accent.colors = accentChoices.firstOrNull { it.first == saved }?.second ?: AccentColors.Icon
            if (Accent.none) Accent.style = AccentStyle.SUBTLE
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
        val colors = accentChoices.firstOrNull { it.first == name }?.second ?: return
        Accent.none = name == NONE
        Accent.colors = colors
        // None draws in Subtle, as on the phone: the other styles would put white on white.
        // The chosen style is kept, and comes back with any other accent.
        val stored = runCatching { AccentStyle.valueOf(DesktopPersistence().string(KEY_STYLE, AccentStyle.SUBTLE.name)) }
            .getOrDefault(AccentStyle.SUBTLE)
        Accent.style = if (Accent.none) AccentStyle.SUBTLE else stored
        DesktopPersistence().saveString(KEY_ACCENT, name)
    }

    /** The name of the accent in force, for Settings to mark. */
    val accentName: String get() = accentChoices.firstOrNull { it.second == Accent.colors }?.first ?: DEFAULT_ACCENT

    /** The accent called None: BitChord's plain look, white on dark charcoal. */
    const val NONE = "None"

    /** The accent a first run starts on: the app icon's. */
    private const val DEFAULT_ACCENT = "TuneTable"

    /**
     * None in force, in TuneTable's own look and none of the desktop's own styles, which keep
     * their colours: a charcoal page and grey surfaces, as the phone's None in Dark.
     */
    val none: Boolean get() = Accent.none && !windows11 && !graphite && !coverLit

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

/** Settings → Appearance: the styles (the phone's, less Neon) and the accent colour. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DesktopStyleSettings() {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        if (DesktopWindowBackdrop.available) {
            Text("Look", fontWeight = FontWeight.Medium)
            Text("TuneTable's own style, or Windows 11's", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
            FlowRow(Modifier.padding(top = 10.dp, bottom = 18.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(DesktopLook.Look.TUNETABLE to "TuneTable", DesktopLook.Look.WINDOWS11 to "Windows 11").forEach { (look, label) ->
                    val on = (look == DesktopLook.Look.WINDOWS11) == DesktopLook.windows11
                    Box(
                        Modifier
                            .desktopSelected(on)
                            .background(if (on) Color.Transparent else Color.White.copy(alpha = 0.07f))
                            .clickable { DesktopLook.setLook(look) }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                    ) {
                        Text(label, color = if (on) Accent.OnFill else Color.White, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        // Windows decides the colours in its own look.
        if (DesktopLook.windows11) return@Column
        Text("Style", fontWeight = FontWeight.Medium)
        Text("How the accent colours the app — Graphite, Ambient and Panorama are made for the desktop", color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        FlowRow(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val phoneStyles = listOf(
                AccentStyle.SUBTLE to "Subtle",
                AccentStyle.DUOTONE to "Duotone",
                AccentStyle.DEEP to "Deep",
                AccentStyle.GLOW to "Glow",
            ).map { (style, label) ->
                Triple(label, { !DesktopLook.graphite && !DesktopLook.coverLit && Accent.style == style }, { DesktopLook.setStyle(style) })
            }
            val desktopStyles = DesktopLook.Extra.entries.map { e ->
                Triple(e.label, { DesktopLook.isExtra(e) }, { DesktopLook.pickExtra(e) })
            }
            // Under None the phone's styles have no colour to spend but Subtle's plain one.
            val offered = if (Accent.none) phoneStyles.take(1) + desktopStyles else phoneStyles.take(1) + desktopStyles + phoneStyles.drop(1)
            offered.forEach { (label, isOn, pick) ->
                val on = isOn()
                Box(
                    Modifier
                        .desktopSelected(on)
                        .background(if (on) Color.Transparent else Color.White.copy(alpha = 0.07f))
                        .clickable { pick() }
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
                        .background(
                            if (name == DesktopLook.NONE) {
                                Brush.linearGradient(0.5f to Color.White, 0.5f to Color(0xFF111111))
                            } else {
                                Brush.linearGradient(listOf(colors.start, colors.end))
                            },
                        )
                        .clickable { DesktopLook.setAccent(name) },
                )
            }
        }
        Box(Modifier.height(4.dp))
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
