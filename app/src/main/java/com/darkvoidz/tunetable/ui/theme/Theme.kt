package com.darkvoidz.tunetable.ui.theme

import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.dp
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.settings.AppFont

// Apple Music's signature red. No longer the primary accent, but kept for the
// spots (Replay's rank badge) that want that specific red regardless of theme.
val AccentRed = Color(0xFFFA2D48)

private val DarkColors = darkColorScheme(
    primary = Color.White,
    onPrimary = Color.Black,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color(0xFF0D0D0F),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF1C1C1E),
    onSurfaceVariant = Color(0xFF8E8E93),
    outline = Color(0xFF2C2C2E),
)

/** [DarkColors] in charcoal greys: the page, cards a step lighter, and their edges. */
private val CharcoalColors = DarkColors.copy(
    background = Color(0xFF1E1E1E),
    surface = Color(0xFF242424),
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFF98989D),
    outline = Color(0xFF3A3A3C),
)

private val LightColors = lightColorScheme(
    primary = Color.Black,
    onPrimary = Color.White,
    background = Color.White,
    onBackground = Color.Black,
    surface = Color(0xFFF7F7F9),
    onSurface = Color.Black,
    surfaceVariant = Color(0xFFF2F2F7),
    onSurfaceVariant = Color(0xFF6E6E73),
    outline = Color(0xFFE5E5EA),
)

/**
 * SF Pro Display, the face Apple Music itself is set in, drawn one weight
 * lighter than it is asked for.
 *
 * Measured against Apple Music's own screens, every weight here came out a
 * cut heavier than the same text there: its titles are Semibold where these
 * asked for Bold, its metadata Medium where these asked for Semibold. The
 * shift is made once, in the family, so it reaches the type scale and every
 * weight set in place alike and keeps the steps between them: Heavy draws
 * Bold, Bold draws Semibold, Semibold draws Medium, Medium draws Regular.
 * Regular stays Regular — no lighter cut is bundled, and Apple's body text is
 * Regular too. A FontWeight in this app therefore names the step it sits at in
 * the scale, not the cut it draws.
 *
 * Compose synthesises nothing, so a weight outside these falls back to the
 * nearest one listed.
 */
val InterFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.W400),
    Font(R.font.inter_regular, FontWeight.W500),
    Font(R.font.inter_medium, FontWeight.W600),
    Font(R.font.inter_semibold, FontWeight.W700),
    Font(R.font.inter_bold, FontWeight.W800),
)

/*
 * Letter spacing measured off Apple Music's own screens: the spacing the
 * bundled Display cut needs, at the weight it draws, to set a line to the
 * width Apple sets it. Apple sets text under 20pt in SF Pro Text, which is
 * spaced looser than Display, so the small sizes open up — about +0.25 to
 * +0.4 at 12 to 14 — and the spacing closes as the size grows, to just under
 * nothing for semibold titles at 18 to 24. The large titles had nothing to
 * measure against and follow the same trend.
 */
private val TuneTableTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.5).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.4).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = 0.05.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, letterSpacing = 0.2.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, letterSpacing = 0.3.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp, letterSpacing = 0.25.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp, letterSpacing = 0.3.sp),
).withFamily(InterFamily)

/**
 * SF Pro Display as the app first shipped it, before [InterFamily] moved every
 * weight a cut lighter: each weight draws its own cut, Heavy included. Kept for
 * [AppFont.LEGACY].
 */
val InterLegacy = FontFamily(
    Font(R.font.inter_regular, FontWeight.W400),
    Font(R.font.inter_medium, FontWeight.W500),
    Font(R.font.inter_semibold, FontWeight.W600),
    Font(R.font.inter_bold, FontWeight.W700),
    Font(R.font.inter_extrabold, FontWeight.W800),
)

// Heavy, tight typography — the original scale [AppFont.LEGACY] restores.
private val LegacyTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 34.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W800, fontSize = 30.sp, letterSpacing = (-0.7).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W700, fontSize = 22.sp, letterSpacing = (-0.4).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W700, fontSize = 20.sp, letterSpacing = (-0.3).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 16.sp, letterSpacing = (-0.2).sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W600, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W600, fontSize = 11.sp),
).withFamily(InterLegacy)

/** Applies [family] to every style in the scale, so nothing is left on Roboto. */
private fun Typography.withFamily(family: FontFamily) = Typography(
    displayLarge = displayLarge.copy(fontFamily = family),
    displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family),
    headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family),
    headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family),
    titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family),
    bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family),
    bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family),
    labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family),
)

/**
 * The phone's own font on the app's scale. The scale names steps a cut
 * heavier than the weight Inter draws them at (see [InterFamily]); a system
 * font draws what it is asked for, so every step here asks a cut lighter, to
 * land on the same weight on screen.
 */
private val SystemTypography = TuneTableTypography.let { t ->
    fun TextStyle.lighter() = copy(
        fontFamily = FontFamily.Default,
        fontWeight = fontWeight?.let { FontWeight((it.weight - 100).coerceAtLeast(400)) },
    )
    t.copy(
        displayLarge = t.displayLarge.lighter(), displayMedium = t.displayMedium.lighter(), displaySmall = t.displaySmall.lighter(),
        headlineLarge = t.headlineLarge.lighter(), headlineMedium = t.headlineMedium.lighter(), headlineSmall = t.headlineSmall.lighter(),
        titleLarge = t.titleLarge.lighter(), titleMedium = t.titleMedium.lighter(), titleSmall = t.titleSmall.lighter(),
        bodyLarge = t.bodyLarge.lighter(), bodyMedium = t.bodyMedium.lighter(), bodySmall = t.bodySmall.lighter(),
        labelLarge = t.labelLarge.lighter(), labelMedium = t.labelMedium.lighter(), labelSmall = t.labelSmall.lighter(),
    )
}

/**
 * Outfit, the Panorama layout's face: round and geometric, made for big thin lowercase
 * words. One variable file draws every weight, each step of the scale a cut or two lighter
 * than Inter draws it, so the layout reads light the way Panorama should.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val OutfitFamily: FontFamily = FontFamily(
    listOf(
        200 to 200, 300 to 260, 400 to 330, 500 to 400, 600 to 460, 700 to 520, 800 to 600, 900 to 680,
    ).map { (step, drawn) ->
        Font(
            R.font.outfit_variable,
            FontWeight(step),
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(
                androidx.compose.ui.text.font.FontVariation.weight(drawn),
            ),
        )
    },
)

/** The Panorama type scale: the app's sizes in [OutfitFamily], spaced a touch tighter. */
private val PanoramaShapes = androidx.compose.material3.Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(0.dp),
)

private val PanoramaTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.W300, fontSize = 40.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.W300, fontSize = 32.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 24.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.W500, fontSize = 20.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.W500, fontSize = 16.sp, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.W400, fontSize = 16.sp, letterSpacing = 0.1.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.W400, fontSize = 14.sp, letterSpacing = 0.15.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.W500, fontSize = 12.sp, letterSpacing = 0.2.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.W500, fontSize = 11.sp, letterSpacing = 0.25.sp),
).withFamily(OutfitFamily)

@Composable
fun TuneTableTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    font: AppFont = AppFont.DEFAULT,
    /**
     * The accent, as the theme's primary: every highlight the app draws in
     * primary — a check mark, a link, a progress bar, the cursor — takes it.
     */
    accent: Color? = null,
    /** The accent's other end, for the styles that use both. */
    accentEnd: Color? = null,
    /** How [accent] colours the page and its surfaces. */
    style: AccentStyle = AccentStyle.SUBTLE,
    /**
     * A dark charcoal page rather than pure black, for the dark theme with no
     * accent (Accent colour → None), where nothing else lifts it off black.
     */
    charcoal: Boolean = false,
    /** The Panorama layout: Outfit throughout, on a page all but black (or white). */
    panorama: Boolean = false,
    content: @Composable () -> Unit,
) {
    // Accent icons darken on light pages; the frosted bars follow suit.
    androidx.compose.runtime.SideEffect { Accent.dark = darkTheme }
    // The font file picked in Settings → Font → Custom, reloaded when a new one is imported.
    val customFontVersion by com.darkvoidz.tunetable.data.settings.AppSettings.customFontVersion
        .collectAsState()
    val customFamily = androidx.compose.runtime.remember(customFontVersion, font) {
        if (font != AppFont.CUSTOM) {
            null
        } else {
            com.darkvoidz.tunetable.data.settings.AppSettings.customFontFile()?.let {
                runCatching { FontFamily(androidx.compose.ui.text.font.Font(it)) }.getOrNull()
            }
        }
    }
    val base = when {
        darkTheme && charcoal -> CharcoalColors
        darkTheme -> DarkColors
        else -> LightColors
    }
    MaterialTheme(
        colorScheme = when {
            accent == null -> base
            panorama -> accentScheme(base, accent, accentEnd ?: accent, AccentStyle.NEON, darkTheme)
            else -> accentScheme(base, accent, accentEnd ?: accent, style, darkTheme)
        },
        // Panorama: no rounded corners on menus, dialogs, sheets or fields either.
        shapes = if (panorama) PanoramaShapes else androidx.compose.material3.Shapes(),
        typography = when {
            // Panorama keeps its own sizes and thin weights in whichever face is
            // picked; Outfit is its default (Legacy has no meaning there).
            panorama -> when (font) {
                AppFont.DEFAULT, AppFont.LEGACY -> PanoramaTypography
                AppFont.SYSTEM -> PanoramaTypography.withFamily(FontFamily.Default)
                AppFont.CUSTOM -> customFamily?.let { PanoramaTypography.withFamily(it) } ?: PanoramaTypography
            }
            else -> when (font) {
            AppFont.DEFAULT -> TuneTableTypography
            AppFont.LEGACY -> LegacyTypography
            AppFont.SYSTEM -> SystemTypography
            AppFont.CUSTOM -> customFamily?.let { TuneTableTypography.withFamily(it) } ?: TuneTableTypography
            }
        },
        content = content,
    )
}

/**
 * [base] coloured by [accent] (and [second], the accent's other end) in
 * [style]. Subtle gives the page a breath of the accent — a very dark shade
 * of it in the dark theme, a faint wash in the light one, each step up a
 * little more coloured. Deep builds the surfaces from the accent's own darkest
 * shades. Glow keeps the page dark (the glow itself is drawn over it) with
 * cards in a hint of the second colour. Duotone builds the surfaces from the
 * second colour. Neon stays near black.
 */
private fun accentScheme(
    base: androidx.compose.material3.ColorScheme,
    accent: Color,
    second: Color,
    style: AccentStyle,
    dark: Boolean,
): androidx.compose.material3.ColorScheme {
    // Background, surface, surfaceVariant, the three containers, outline.
    val subtleDark = floatArrayOf(0.07f, 0.09f, 0.12f, 0.10f, 0.12f, 0.14f, 0.12f)
    val subtleLight = floatArrayOf(0.04f, 0.05f, 0.07f, 0.05f, 0.06f, 0.07f, 0.12f)
    val (source, amounts) = when (style) {
        AccentStyle.SUBTLE, AccentStyle.DEEP -> accent to if (dark) subtleDark else subtleLight
        AccentStyle.GLOW -> second to if (dark) {
            floatArrayOf(0.03f, 0.06f, 0.10f, 0.08f, 0.10f, 0.12f, 0.14f)
        } else {
            subtleLight
        }
        AccentStyle.DUOTONE -> second to if (dark) {
            floatArrayOf(0.12f, 0.16f, 0.22f, 0.18f, 0.22f, 0.26f, 0.26f)
        } else {
            floatArrayOf(0.06f, 0.08f, 0.11f, 0.08f, 0.10f, 0.12f, 0.18f)
        }
        AccentStyle.NEON -> accent to if (dark) {
            floatArrayOf(0.015f, 0.02f, 0.025f, 0.02f, 0.025f, 0.03f, 0.10f)
        } else {
            subtleLight
        }
    }
    fun pick(index: Int, baseColor: Color, deepDark: Float, deepLight: Float): Color = when {
        style == AccentStyle.DEEP && dark -> accent.withLightness(deepDark)
        style == AccentStyle.DEEP -> lerp(baseColor, accent.withLightness(0.42f), deepLight)
        else -> tinted(baseColor, source, amounts[index])
    }
    // Neon's page goes all the way to black, the surfaces just off it.
    val neonBase = if (style == AccentStyle.NEON && dark) {
        base.copy(background = Color(0xFF060606), surface = Color(0xFF0C0C0E), surfaceVariant = Color(0xFF141416))
    } else {
        base
    }
    return neonBase.copy(
        primary = accent,
        onPrimary = if (accent.luminance() > 0.55f) Color.Black else Color.White,
        background = pick(0, neonBase.background, 0.055f, 0.05f),
        surface = pick(1, neonBase.surface, 0.08f, 0.06f),
        surfaceVariant = pick(2, neonBase.surfaceVariant, 0.13f, 0.09f),
        surfaceContainer = pick(3, neonBase.surfaceContainer, 0.10f, 0.06f),
        surfaceContainerHigh = pick(4, neonBase.surfaceContainerHigh, 0.13f, 0.08f),
        surfaceContainerHighest = pick(5, neonBase.surfaceContainerHighest, 0.16f, 0.09f),
        outline = pick(6, neonBase.outline, 0.22f, 0.16f),
    )
}

/** [base] with [amount] of [accent] mixed into it. */
private fun tinted(base: Color, accent: Color, amount: Float): Color = lerp(base, accent, amount)

/**
 * Draws the status and navigation bar glyphs dark or light.
 *
 * `enableEdgeToEdge()` decides this from the *system* dark-mode setting, which
 * is the wrong input the moment the in-app theme disagrees with it: Light theme
 * on a phone in dark mode left white icons on a white bar, invisible. The bars
 * have to follow the content the app is actually painting. The player supplies
 * its own stable light-icon value and paints contrast behind it; every other
 * surface follows the theme. Hence a parameter rather than reading it here.
 */
@Composable
fun SystemBarIcons(dark: Boolean) {
    val view = LocalView.current
    if (view.isInEditMode) return
    val window = findWindow(view) ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, view).apply {
            isAppearanceLightStatusBars = dark
            isAppearanceLightNavigationBars = dark
        }
    }
}

