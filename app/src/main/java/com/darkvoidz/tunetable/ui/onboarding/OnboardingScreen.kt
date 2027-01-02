package com.darkvoidz.tunetable.ui.onboarding

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.ai.AiMusic
import com.darkvoidz.tunetable.data.settings.AccentMode
import com.darkvoidz.tunetable.data.settings.AppLayout
import com.darkvoidz.tunetable.data.settings.AppSettings
import com.darkvoidz.tunetable.sharedui.resources.Res
import com.darkvoidz.tunetable.sharedui.resources.ic_google_g
import com.darkvoidz.tunetable.sharedui.resources.ic_logo
import com.darkvoidz.tunetable.ui.components.IosSwitch
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons
import org.jetbrains.compose.resources.painterResource

/**
 * The welcome: a name for Listen Together, a short tour of the app with a few
 * choices, then the YouTube sign-in.
 *
 * Shown once to new installs. [tourOnly] shows just the tour: to people
 * updating who had the welcome before it had one, and from Settings → About.
 * The sign-in page is skipped for an account that is already signed in.
 *
 * Always drawn dark, whatever the theme, with the accent for what matters on
 * each page, the same as the rest of TuneTable. Picking an accent on the look
 * page recolours the welcome at once.
 */
@Composable
fun OnboardingScreen(
    signedIn: Boolean,
    initialName: String,
    /** Saves the party name. Called on Next, before the tour. */
    onNameChosen: (String) -> Unit,
    /** Opens the Google sign-in. The caller finishes onboarding once it lands. */
    onSignIn: () -> Unit,
    /** Done. [openImport]: "Import now" was pressed, so the Import page should open. */
    onFinish: (openImport: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    tourOnly: Boolean = false,
) {
    val first = if (tourOnly) PAGE_LOOK else PAGE_NAME
    var page by rememberSaveable { mutableIntStateOf(first) }
    var name by rememberSaveable { mutableStateOf(initialName) }
    var importAfter by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current

    val afterTour: () -> Unit = {
        if (tourOnly || signedIn) onFinish(importAfter) else page = PAGE_CONNECT
    }
    BackHandler(enabled = page > first) { page -= 1 }
    // "Sign in with Google" goes through the app's own sign-in WebView, raised
    // over this page; the account landing is what ends the welcome.
    LaunchedEffect(signedIn, page) {
        if (signedIn && page == PAGE_CONNECT) onFinish(importAfter)
    }

    val accent = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .fillMaxSize()
            .background(Color(0xFF111013))
            // Swallows every touch the pages don't, so nothing reaches the app
            // laid out underneath, and a tap on the backdrop puts the keyboard away.
            .pointerInput(Unit) { detectTapGestures { focusManager.clearFocus() } },
    ) {
        // A soft glow of the accent from the top corner.
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.28f), Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(0f, 0f),
                        radius = 1400f,
                    ),
                ),
        )
        AnimatedContent(
            targetState = page,
            transitionSpec = {
                val forward = targetState > initialState
                val slide = tween<IntOffset>(420)
                (slideInHorizontally(slide) { if (forward) it / 3 else -it / 3 } + fadeIn(tween(320, 100)))
                    .togetherWith(
                        slideOutHorizontally(slide) { if (forward) -it / 3 else it / 3 } + fadeOut(tween(200)),
                    )
            },
            label = "onboardingPage",
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
        ) { shown ->
            OnboardingPage {
                when (shown) {
                    PAGE_NAME -> NamePage(
                        name = name,
                        onNameChange = { name = it.take(NAME_LIMIT) },
                        onNext = next@{
                            val chosen = name.trim()
                            if (chosen.isEmpty()) return@next
                            focusManager.clearFocus()
                            onNameChosen(chosen)
                            page = PAGE_LOOK
                        },
                    )
                    PAGE_CONNECT -> ConnectPage(
                        onBack = { page = PAGE_SWITCHES },
                        onSignIn = onSignIn,
                        onSkip = { onFinish(importAfter) },
                    )
                    else -> TourPage(
                        page = shown,
                        canGoBack = shown > first,
                        onBack = { page = shown - 1 },
                        onSkip = afterTour,
                        onNext = { if (shown == PAGE_SWITCHES) afterTour() else page = shown + 1 },
                        importAfter = importAfter,
                        onImport = {
                            importAfter = true
                            page = PAGE_SWITCHES
                        },
                        lastLabel = stringResource(
                            if (tourOnly || signedIn) R.string.tour_done else R.string.tour_next_sign_in,
                        ),
                    )
                }
            }
        }
    }
}

/** The column every page is laid out in, capped so a tablet doesn't stretch it. */
@Composable
private fun OnboardingPage(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier
                .fillMaxSize()
                .widthIn(max = 520.dp)
                .padding(horizontal = 24.dp),
            content = content,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.NamePage(
    name: String,
    onNameChange: (String) -> Unit,
    onNext: () -> Unit,
) {
    // With the keyboard up there is room for the title or the logo, not both;
    // the title is the one that says where you are.
    val keyboardUp = WindowInsets.isImeVisible
    AnimatedVisibility(
        visible = !keyboardUp,
        enter = fadeIn() + expandVertically(),
        exit = fadeOut() + shrinkVertically(),
    ) {
        Column {
            Spacer(Modifier.height(56.dp))
            Image(
                painter = painterResource(Res.drawable.ic_logo),
                contentDescription = null,
                modifier = Modifier.size(width = 46.dp, height = 30.dp),
            )
        }
    }
    Spacer(Modifier.height(24.dp))
    Title(stringResource(R.string.onboarding_welcome))

    Spacer(Modifier.weight(1f))

    Text(
        text = stringResource(R.string.onboarding_name_prompt),
        style = MaterialTheme.typography.titleMedium,
        fontSize = 17.sp,
        color = Color.White.copy(alpha = 0.78f),
        modifier = Modifier.padding(start = 4.dp),
    )
    Spacer(Modifier.height(12.dp))
    NameField(value = name, onValueChange = onNameChange, onDone = onNext)
    Spacer(Modifier.height(10.dp))
    Text(
        text = stringResource(R.string.onboarding_name_footer),
        style = MaterialTheme.typography.bodyMedium,
        color = Color.White.copy(alpha = 0.55f),
        modifier = Modifier.padding(horizontal = 4.dp),
    )
    Spacer(Modifier.height(28.dp))
    PillButton(
        label = stringResource(R.string.onboarding_next),
        onClick = onNext,
        enabled = name.isNotBlank(),
        primary = true,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.TourPage(
    page: Int,
    canGoBack: Boolean,
    onBack: () -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
    importAfter: Boolean,
    onImport: () -> Unit,
    lastLabel: String,
) {
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (canGoBack) BackButton(onBack) else Spacer(Modifier.size(40.dp))
        Spacer(Modifier.weight(1f))
        if (page != PAGE_SWITCHES) {
            Text(
                stringResource(R.string.tour_skip),
                color = Color.White.copy(alpha = 0.65f),
                fontSize = 15.sp,
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onSkip)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
    Spacer(Modifier.height(18.dp))
    Column(
        Modifier
            .weight(1f)
            .verticalScroll(rememberScrollState()),
    ) {
        when (page) {
            PAGE_LOOK -> LookPage()
            PAGE_LISTEN -> {
                TourTitle(stringResource(R.string.tour_listen_title), stringResource(R.string.tour_listen_body))
                FeatureRow(Icons.Rounded.AutoAwesome, stringResource(R.string.tour_automix), stringResource(R.string.tour_automix_body))
                FeatureRow(Icons.Rounded.GraphicEq, stringResource(R.string.tour_visualisers), stringResource(R.string.tour_visualisers_body))
                FeatureRow(Icons.Rounded.Lyrics, stringResource(R.string.tour_lyrics), stringResource(R.string.tour_lyrics_body))
                FeatureRow(Icons.Rounded.Groups, stringResource(R.string.tour_together), stringResource(R.string.tour_together_body))
            }
            PAGE_MUSIC -> {
                TourTitle(stringResource(R.string.tour_music_title), stringResource(R.string.tour_music_body))
                FeatureRow(Icons.Rounded.PlaylistAdd, stringResource(R.string.tour_import), stringResource(R.string.tour_import_body))
                FeatureRow(Icons.Rounded.Restore, stringResource(R.string.tour_move_in), stringResource(R.string.tour_move_in_body))
                FeatureRow(Icons.Rounded.BarChart, stringResource(R.string.tour_replay), stringResource(R.string.tour_replay_body))
                Spacer(Modifier.height(6.dp))
                PillButton(
                    label = stringResource(if (importAfter) R.string.tour_import_after else R.string.tour_import_now),
                    onClick = onImport,
                    primary = false,
                )
            }
            else -> SwitchesPage()
        }
        Spacer(Modifier.height(16.dp))
    }
    PageDots(page - PAGE_LOOK, PAGE_SWITCHES - PAGE_LOOK + 1)
    Spacer(Modifier.height(16.dp))
    PillButton(
        label = if (page == PAGE_SWITCHES) lastLabel else stringResource(R.string.onboarding_next),
        onClick = onNext,
        primary = true,
    )
    Spacer(Modifier.height(16.dp))
}

@Composable
private fun ColumnScope.LookPage() {
    TourTitle(stringResource(R.string.tour_look_title), stringResource(R.string.tour_look_body))
    val layout by AppSettings.appLayout.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().height(210.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(AppLayout.TUNETABLE to "TuneTable", AppLayout.PANORAMA to "Panorama", AppLayout.MINIMAL to "Minimal").forEach { (l, label) ->
            LayoutCard(
                layout = l,
                label = label,
                selected = layout == l || (layout == AppLayout.GLASS && l == AppLayout.TUNETABLE),
                onClick = { AppSettings.setAppLayout(l) },
                modifier = Modifier.weight(1f),
            )
        }
    }
    Spacer(Modifier.height(20.dp))
    Text(
        stringResource(R.string.tour_accent),
        color = Color.White.copy(alpha = 0.7f),
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(10.dp))
    val mode by AppSettings.accentMode.collectAsStateWithLifecycle()
    val colour by AppSettings.accentColor.collectAsStateWithLifecycle()
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        AccentDot(
            brush = Brush.linearGradient(listOf(Color(0xFFFF6B6B), Color(0xFF9B5CFF))),
            selected = mode == AccentMode.ICON,
            onClick = AppSettings::setAccentIcon,
        )
        TOUR_ACCENTS.forEach { argb ->
            AccentDot(
                brush = SolidColor(Color(argb)),
                selected = mode == AccentMode.COLOR && colour == argb,
                onClick = { AppSettings.setAccentColor(argb) },
            )
        }
    }
}

/** A small drawing of each layout, tapped to switch the app to it at once. */
@Composable
private fun LayoutCard(layout: AppLayout, label: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    val edge by animateColorAsState(if (selected) accent else Color.White.copy(alpha = 0.12f), label = "layoutEdge")
    Box(
        modifier
            .fillMaxSize()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .border(2.dp, edge, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(10.dp),
    ) {
        val faint = Color.White.copy(alpha = 0.22f)
        when (layout) {
            AppLayout.PANORAMA -> Column {
                Text("music", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light, maxLines = 1, softWrap = false)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(54.dp).clip(RoundedCornerShape(4.dp)).background(accent.copy(alpha = 0.55f)))
                Spacer(Modifier.height(6.dp))
                Box(Modifier.fillMaxWidth(0.7f).height(6.dp).clip(CircleShape).background(faint))
            }
            AppLayout.MINIMAL -> Column(Modifier.padding(top = 6.dp)) {
                listOf("music", "library", "radio", "search").forEach {
                    Text(it, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Light, lineHeight = 20.sp, maxLines = 1)
                }
                Text("visualiser", color = accent, fontSize = 14.sp, fontWeight = FontWeight.Light, lineHeight = 20.sp, maxLines = 1)
            }
            else -> Column {
                Box(Modifier.fillMaxWidth().height(58.dp).clip(RoundedCornerShape(10.dp)).background(accent.copy(alpha = 0.55f)))
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth(0.75f).height(6.dp).clip(CircleShape).background(faint))
                Spacer(Modifier.height(5.dp))
                Box(Modifier.fillMaxWidth(0.5f).height(6.dp).clip(CircleShape).background(faint.copy(alpha = 0.14f)))
            }
        }
        if (layout == AppLayout.TUNETABLE) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 26.dp)
                    .fillMaxWidth()
                    .height(18.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.4f)),
            )
        }
        Text(
            label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        )
    }
}

@Composable
private fun AccentDot(brush: Brush, selected: Boolean, onClick: () -> Unit) {
    val ring by animateDpAsState(if (selected) 3.dp else 0.dp, label = "accentRing")
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .border(ring, Color.White, CircleShape)
            .padding(if (selected) 4.dp else 0.dp)
            .clip(CircleShape)
            .background(brush)
            .clickable(onClick = onClick),
    )
}

@Composable
private fun ColumnScope.SwitchesPage() {
    val context = LocalContext.current
    TourTitle(stringResource(R.string.tour_switches_title), stringResource(R.string.tour_switches_body))
    val automix by AppSettings.smartFadeEnabled.collectAsStateWithLifecycle()
    val hideAi by AiMusic.enabled.collectAsStateWithLifecycle()
    val lock by AppSettings.visualiserLockScreen.collectAsStateWithLifecycle()
    val dock by AppSettings.visualiserCharging.collectAsStateWithLifecycle()
    SwitchRow(Icons.Rounded.AutoAwesome, stringResource(R.string.tour_automix), stringResource(R.string.tour_automix_switch), automix) {
        AppSettings.setSmartFadeEnabled(it)
    }
    SwitchRow(Icons.Rounded.Block, stringResource(R.string.tour_hide_ai), stringResource(R.string.tour_hide_ai_body), hideAi) {
        AppSettings.setHideAiMusic(it)
    }
    SwitchRow(Icons.Rounded.Lock, stringResource(R.string.tour_lock_visualiser), stringResource(R.string.tour_asks_permission), lock) {
        AppSettings.setVisualiserLockScreen(it)
        if (it && !com.darkvoidz.tunetable.visualiser.VisualiserLockTrigger.allowed(context)) {
            com.darkvoidz.tunetable.visualiser.VisualiserLockTrigger.askFullScreen(context)
        }
    }
    SwitchRow(Icons.Rounded.BatteryChargingFull, stringResource(R.string.dock_mode), stringResource(R.string.dock_mode_subtitle), dock != "off") {
        AppSettings.setVisualiserCharging(if (it) "any" else "off")
        if (it && !com.darkvoidz.tunetable.visualiser.VisualiserLockTrigger.allowed(context)) {
            com.darkvoidz.tunetable.visualiser.VisualiserLockTrigger.askFullScreen(context)
        }
    }
}

@Composable
private fun TourTitle(title: String, body: String) {
    Title(title)
    Spacer(Modifier.height(10.dp))
    Text(
        body,
        fontSize = 16.sp,
        lineHeight = 22.sp,
        color = Color.White.copy(alpha = 0.68f),
    )
    Spacer(Modifier.height(20.dp))
}

@Composable
private fun FeatureRow(icon: ImageVector, title: String, body: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = Color.White.copy(alpha = 0.6f), fontSize = 13.5.sp, lineHeight = 18.sp)
        }
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, body: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.06f))
            .clickable { onChange(!on) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            Text(body, color = Color.White.copy(alpha = 0.6f), fontSize = 13.5.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        IosSwitch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun IconTile(icon: ImageVector) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(accent.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = accent, modifier = Modifier.size(22.dp))
    }
}

@Composable
private fun PageDots(index: Int, count: Int) {
    val accent = MaterialTheme.colorScheme.primary
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        repeat(count) { i ->
            val w by animateDpAsState(if (i == index) 20.dp else 7.dp, label = "dot")
            Box(
                Modifier
                    .padding(horizontal = 3.5.dp)
                    .size(width = w, height = 7.dp)
                    .clip(CircleShape)
                    .background(if (i == index) accent else Color.White.copy(alpha = 0.25f)),
            )
        }
    }
}

@Composable
private fun ColumnScope.ConnectPage(
    onBack: () -> Unit,
    onSignIn: () -> Unit,
    onSkip: () -> Unit,
) {
    Spacer(Modifier.height(16.dp))
    BackButton(onBack)
    Spacer(Modifier.height(20.dp))
    Title(stringResource(R.string.onboarding_connect_title))
    Spacer(Modifier.height(14.dp))
    Text(
        text = stringResource(R.string.onboarding_connect_body),
        style = MaterialTheme.typography.bodyLarge,
        fontSize = 17.sp,
        lineHeight = 23.sp,
        color = Color.White.copy(alpha = 0.72f),
    )

    Spacer(Modifier.weight(1f))

    PillButton(
        label = stringResource(R.string.onboarding_sign_in_google),
        onClick = onSignIn,
        primary = true,
        light = true,
        leading = {
            Image(
                painter = painterResource(Res.drawable.ic_google_g),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        },
    )
    Spacer(Modifier.height(12.dp))
    PillButton(
        label = stringResource(R.string.onboarding_skip_sign_in),
        onClick = onSkip,
        primary = false,
    )
    Spacer(Modifier.height(16.dp))
}

/**
 * The page's heading. The last word takes the accent, where the language
 * separates words with spaces; a title with none stays white.
 */
@Composable
private fun Title(text: String) {
    val accent = MaterialTheme.colorScheme.primary
    val cut = text.trimEnd().lastIndexOf(' ')
    Text(
        text = buildAnnotatedString {
            if (cut > 0) {
                append(text.substring(0, cut + 1))
                withStyle(SpanStyle(color = accent)) { append(text.substring(cut + 1)) }
            } else {
                append(text)
            }
        },
        fontSize = 36.sp,
        lineHeight = 40.sp,
        letterSpacing = (-0.8).sp,
        fontWeight = FontWeight.ExtraBold,
        color = Color.White,
    )
}

@Composable
private fun NameField(value: String, onValueChange: (String) -> Unit, onDone: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val style = MaterialTheme.typography.titleLarge.copy(
        fontSize = 24.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        color = Color.White,
    )
    Box(
        Modifier
            .fillMaxWidth()
            .height(62.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Color.White.copy(alpha = 0.07f))
            .border(1.5.dp, if (value.isNotBlank()) accent else Color.White.copy(alpha = 0.14f), RoundedCornerShape(20.dp))
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) {
            Text(
                text = stringResource(R.string.onboarding_name_hint),
                style = style,
                color = Color.White.copy(alpha = 0.35f),
                maxLines = 1,
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = style,
            cursorBrush = SolidColor(accent),
            keyboardOptions = KeyboardOptions(
                capitalization = KeyboardCapitalization.Words,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Next,
            ),
            keyboardActions = KeyboardActions(onNext = { onDone() }),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * A full-width capsule. Primary is the accent; [light] is white, for Google's
 * own sign-in button; secondary is an outline in the accent.
 */
@Composable
private fun PillButton(
    label: String,
    onClick: () -> Unit,
    primary: Boolean,
    enabled: Boolean = true,
    light: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
) {
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, spring(stiffness = 900f), label = "pillScale")
    val alpha by animateFloatAsState(if (enabled) 1f else 0.4f, tween(180), label = "pillAlpha")
    val fill = when {
        light -> Color.White
        primary -> accent
        else -> Color.Transparent
    }
    val text = when {
        light -> Color.Black
        primary -> onAccent
        else -> accent
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .clip(CircleShape)
            .background(fill)
            .then(if (!primary && !light) Modifier.border(1.5.dp, accent, CircleShape) else Modifier)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = label,
            fontSize = 17.sp,
            fontWeight = FontWeight.W700,
            color = text,
            textAlign = TextAlign.Center,
            maxLines = 1,
        )
    }
}

@Composable
private fun BackButton(onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = TuneTableIcons.ChevronRight,
            contentDescription = stringResource(R.string.onboarding_back),
            tint = Color.White,
            modifier = Modifier
                .size(18.dp)
                .graphicsLayer { scaleX = -1f },
        )
    }
}

private const val PAGE_NAME = 0
private const val PAGE_LOOK = 1
private const val PAGE_LISTEN = 2
private const val PAGE_MUSIC = 3
private const val PAGE_SWITCHES = 4
private const val PAGE_CONNECT = 5

/** Long enough for a full name; the party server keeps the first 80. */
private const val NAME_LIMIT = 40

/** The accents offered on the look page, beside the icon's own gradient. */
private val TOUR_ACCENTS = listOf(
    0xFFFF4F7E.toInt(),
    0xFF5B8CFF.toInt(),
    0xFF35C27A.toInt(),
    0xFFFFB020.toInt(),
)

/** Settings → Take the tour asks for the tour here; the app shows it and clears this. */
object TourRequest {
    val asked = kotlinx.coroutines.flow.MutableStateFlow(false)
}
