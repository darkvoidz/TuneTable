package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Everything the account integrations can be told, on one panel.
 *
 * Android splits this across an Account screen and a Discord screen; a desktop
 * Settings sheet has no navigation stack to push onto, so it goes behind one
 * row the way the lyrics sources do. The content, the order and the wording are
 * Android's.
 */
@Composable
internal fun DesktopIntegrationsDialog(
    song: Song?,
    onOpenLastfm: () -> Unit,
    onOpenListenBrainz: () -> Unit,
    /** The Spotify Canvas page, where the sp_dc cookie can be pasted. */
    onOpenSpotifyToken: () -> Unit,
    /** The browsers a sign-in window can open in; empty off Windows. */
    browsers: List<DesktopBrowserSignIn.Browser>,
    spotifyCookie: String,
    onSpotifyCookieChange: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var choosing by remember { mutableStateOf<DiscordChoice?>(null) }
    var editing by remember { mutableStateOf<DiscordField?>(null) }
    val signIn = rememberBrowserSignIn()

    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 460) {
        DesktopScrollColumn(desktopPanelBody(cardMax = 620.dp)) {
            Text(
                DesktopStrings["account_integrations", "Account & integrations"],
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier.padding(start = panelInset(20.dp), end = panelInset(20.dp), top = 18.dp, bottom = 12.dp),
            )
            DiscordSection(song, onChoose = { choosing = it }, onEdit = { editing = it })
            SpotifySection(spotifyCookie, onSpotifyCookieChange, onOpenSpotifyToken, browsers, signIn)
            ScrobblingSection(onOpenLastfm, onOpenListenBrainz)
        }
        DesktopCardRule()
        Row(
            Modifier.fillMaxWidth().padding(horizontal = panelInset(16.dp), vertical = 10.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = onDismiss) { Text(DesktopStrings["done", "Done"], color = DesktopAccent) }
        }
    }

    choosing?.let { choice ->
        DesktopChoiceDialog(
            title = choice.title,
            message = choice.message,
            options = choice.options,
            selected = choice.selected(),
            onSelect = { choice.onSelect(it); choosing = null },
            onDismiss = { choosing = null },
        )
    }
    editing?.let { field ->
        DesktopTextValueDialog(
            title = field.title,
            message = field.message,
            initial = field.initial(),
            placeholder = field.placeholder,
            onSave = { field.onSave(it); editing = null },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun DiscordSection(
    song: Song?,
    onChoose: (DiscordChoice) -> Unit,
    onEdit: (DiscordField) -> Unit,
) {
    val local by DesktopDiscordRpc.localClient.collectAsState()
    val token by DesktopDiscordRpc.token.collectAsState()
    val username by DesktopDiscordRpc.username.collectAsState()
    val rpcEnabled by DesktopDiscordRpc.enabled.collectAsState()
    val useDetails by DesktopDiscordSettings.useDetails.collectAsState()
    val advanced by DesktopDiscordSettings.advancedMode.collectAsState()
    val status by DesktopDiscordSettings.status.collectAsState()
    val activityType by DesktopDiscordSettings.activityType.collectAsState()
    val activityName by DesktopDiscordSettings.activityName.collectAsState()
    val button1Text by DesktopDiscordSettings.button1Text.collectAsState()
    val button1Visible by DesktopDiscordSettings.button1Visible.collectAsState()
    val button2Text by DesktopDiscordSettings.button2Text.collectAsState()
    val button2Visible by DesktopDiscordSettings.button2Visible.collectAsState()
    LaunchedEffect(Unit) { DesktopDiscordRpc.refreshLocalClient() }

    val connected = local || token.isNotBlank()

    PanelGroup(
        header = "Rich presence",
        footer = "The card updates when the track, position or playback state changes. " +
            "It clears when playback stops.",
    ) {
        PanelSwitchRow(
            title = DesktopStrings["show_what_playing", "Show what I am playing"],
            subtitle = when {
                !connected -> "Connect an account first"
                local -> "Sharing through the Discord app on this computer"
                username.isNotBlank() -> "Sharing as @$username"
                else -> null
            },
            checked = rpcEnabled && connected,
            enabled = connected,
            onCheckedChange = DesktopDiscordRpc::setEnabled,
        )
        DesktopCardRule()
        PanelSwitchRow(
            title = DesktopStrings["lead_with_song", "Lead with the song"],
            subtitle = DesktopStrings["lead_with_song_subtitle", "Puts the title on the bold line instead of the artist"],
            checked = useDetails,
            enabled = connected && rpcEnabled,
            onCheckedChange = DesktopDiscordSettings::setUseDetails,
        )
        DesktopCardRule()
        PanelSwitchRow(
            title = DesktopStrings["customize_card", "Customize the card"],
            subtitle = DesktopStrings["customize_card_subtitle", "Status, wording and both buttons"],
            checked = advanced,
            enabled = connected && rpcEnabled,
            onCheckedChange = DesktopDiscordSettings::setAdvancedMode,
        )
    }

    if (connected && rpcEnabled && advanced) {
        PanelGroup(header = "Presence") {
            PanelValueRow("Status", DesktopDiscordSettings.statusLabel(status)) {
                onChoose(
                    DiscordChoice(
                        title = DesktopStrings["status", "Status"],
                        message = DesktopStrings["status_dialog_message", "What your account shows while presence is active."],
                        options = DesktopDiscordSettings.statuses,
                        selected = { status },
                        onSelect = DesktopDiscordSettings::setStatus,
                    ),
                )
            }
            DesktopCardRule()
            PanelValueRow("Activity", DesktopDiscordSettings.activityLabel(activityType)) {
                onChoose(
                    DiscordChoice(
                        title = DesktopStrings["activity", "Activity"],
                        message = DesktopStrings["activity_dialog_message", "The verb shown above the card."],
                        options = DesktopDiscordSettings.activities,
                        selected = { activityType },
                        onSelect = DesktopDiscordSettings::setActivityType,
                    ),
                )
            }
            DesktopCardRule()
            PanelValueRow("Name", activityName.ifEmpty { DesktopDiscordSettings.APP_NAME }) {
                onEdit(
                    DiscordField(
                        title = DesktopStrings["name", "Name"],
                        message = DesktopStrings.format(
                            "d_what_follows_the_verb_on_the_profile",
                            DesktopDiscordSettings.APP_NAME,
                            fallback = "What follows the verb on the profile. " +
                                "Leave it empty to use %1\$s.",
                        ),
                        placeholder = DesktopDiscordSettings.APP_NAME,
                        initial = { activityName },
                        onSave = DesktopDiscordSettings::setActivityName,
                    ),
                )
            }
        }

        PanelGroup(
            header = "Buttons",
            footer = "{song_name}, {artist_name} and {album_name} are replaced with the track. " +
                "The first button opens the song on YouTube Music and the second opens this project.",
        ) {
            PanelSwitchRow(
                title = DesktopStrings["first_button", "First button"],
                subtitle = button1Text.ifEmpty { DesktopDiscordSettings.DEFAULT_BUTTON_1 },
                checked = button1Visible,
                onCheckedChange = DesktopDiscordSettings::setButton1Visible,
                onClick = {
                    onEdit(
                        DiscordField(
                            title = DesktopStrings["first_button", "First button"],
                            message = DesktopStrings["discord_button_variables", "{song_name}, {artist_name} and {album_name} are replaced with the current track."],
                            placeholder = DesktopDiscordSettings.DEFAULT_BUTTON_1,
                            initial = { button1Text },
                            onSave = DesktopDiscordSettings::setButton1Text,
                        ),
                    )
                },
            )
            DesktopCardRule()
            PanelSwitchRow(
                title = DesktopStrings["second_button", "Second button"],
                subtitle = button2Text.ifEmpty { DesktopDiscordSettings.DEFAULT_BUTTON_2 },
                checked = button2Visible,
                onCheckedChange = DesktopDiscordSettings::setButton2Visible,
                onClick = {
                    onEdit(
                        DiscordField(
                            title = DesktopStrings["second_button", "Second button"],
                            message = DesktopStrings["discord_button_variables", "{song_name}, {artist_name} and {album_name} are replaced with the current track."],
                            placeholder = DesktopDiscordSettings.DEFAULT_BUTTON_2,
                            initial = { button2Text },
                            onSave = DesktopDiscordSettings::setButton2Text,
                        ),
                    )
                },
            )
        }
    }

    PanelGroup(
        header = "Preview",
        boxed = true,
        footer = if (song == null) "Play something to fill in the preview." else null,
    ) {
        RichPresencePreview(
            song = song,
            heading = activityName.ifEmpty { DesktopDiscordSettings.APP_NAME },
            verb = DesktopDiscordSettings.activityVerb(activityType),
            useDetails = useDetails,
            button1Text = button1Text,
            button1Visible = button1Visible,
            button2Text = button2Text,
            button2Visible = button2Visible,
        )
    }

    // The signed-in route: used only while no Discord app is answering on this computer (see
    // [DesktopDiscordRpc]), but always offered, so it can be set up ahead.
    val reauthorize by DesktopDiscordRpc.reauthorize.collectAsState()
    val scope = rememberCoroutineScope()
    var signingIn by remember { mutableStateOf<Job?>(null) }
    var signInError by remember { mutableStateOf<String?>(null) }
    PanelGroup(
        header = DesktopStrings["discord_account", "Discord account"],
        footer = signInError ?: buildString {
            if (reauthorize) append("Discord sign-in has changed. Connect again to keep sharing without the Discord app. ")
            if (local && token.isBlank()) append("Not needed while the Discord app is running on this computer. ")
            append("TuneTable only gets a key that can show what you're playing, never your account. ")
            append("You can remove it any time in Discord, under Settings → Authorized Apps.")
        },
    ) {
        if (token.isNotBlank()) {
            PanelActionRow(
                title = DesktopStrings["spotify_disconnect", "Disconnect"],
                subtitle = if (username.isNotBlank()) "Signed in as @$username" else "Signed in",
                destructive = true,
                onClick = DesktopDiscordRpc::signOut,
            )
        } else {
            val busy = signingIn != null
            Row(
                Modifier
                    .fillMaxWidth()
                    .desktopRowClickable(onClick = {
                        if (signingIn != null) return@desktopRowClickable
                        signInError = null
                        signingIn = scope.launch {
                            try {
                                DesktopDiscordRpc.signIn()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                signInError = (failure as? DesktopDiscordAuth.SignInFailed)?.message
                                    ?: "Couldn't finish the sign-in. Try again."
                            } finally {
                                signingIn = null
                            }
                        }
                    })
                    .padding(horizontal = panelInset(14.dp), vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(DesktopStrings["sign_in_discord", "Connect with Discord"], color = Color.White)
                    Text(
                        if (busy) "Press Authorize in your browser, then come back here" else "Opens Discord's Authorize page in your browser",
                        style = MaterialTheme.typography.bodySmall,
                        color = DesktopSecondary,
                    )
                }
                if (busy) {
                    CircularProgressIndicator(color = DesktopAccent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(10.dp))
                    TextButton(onClick = { signingIn?.cancel() }) {
                        Text(DesktopStrings["cancel", "Cancel"], color = DesktopAccent)
                    }
                }
            }
        }
    }
}

/** Spotify: the sp_dc cookie your playlists and Spotify Canvas load with, by signing in or by pasting it. */
@Composable
private fun SpotifySection(
    cookie: String,
    onCookieChange: (String) -> Unit,
    onOpenToken: () -> Unit,
    browsers: List<DesktopBrowserSignIn.Browser>,
    signIn: BrowserSignIn,
) {
    PanelGroup(
        header = DesktopStrings["spotify", "Spotify"],
        footer = signIn.error(SERVICE_SPOTIFY)
            ?: DesktopStrings["spotify_connect_subtitle", "Sign in to load your playlists. Playback uses YouTube Music."],
    ) {
        if (cookie.isNotBlank()) {
            PanelActionRow(
                title = DesktopStrings["spotify_disconnect", "Disconnect"],
                subtitle = "Signed in",
                destructive = true,
                onClick = {
                    DesktopSpotifyToken.setCookie("")
                    onCookieChange("")
                },
            )
        } else {
            browsers.firstOrNull()?.let { browser ->
                BrowserSignInRow(
                    title = DesktopStrings["spotify_sign_in", "Sign in with Spotify"],
                    service = SERVICE_SPOTIFY,
                    browser = browser,
                    signIn = signIn,
                    capture = { b ->
                        val found = DesktopBrowserSignIn.captureSpotify(b)
                        DesktopSpotifyToken.setCookie(found)
                        onCookieChange(found)
                    },
                )
                DesktopCardRule()
            }
            PanelActionRow(
                title = DesktopStrings["spotify_use_spdc_token", "Use sp_dc token"],
                subtitle = "Paste the cookie from a browser that is signed in to Spotify",
                destructive = false,
                onClick = onOpenToken,
            )
        }
    }
}

/** One sign-in through a browser window at a time, and the last error of each service. */
@Stable
private class BrowserSignIn(private val scope: CoroutineScope) {
    var running by mutableStateOf<String?>(null)
        private set
    private val errors = mutableStateMapOf<String, String>()
    private var job: Job? = null

    fun error(service: String): String? = errors[service]

    fun start(service: String, browser: DesktopBrowserSignIn.Browser, capture: suspend (DesktopBrowserSignIn.Browser) -> Unit) {
        if (running != null) return
        errors.remove(service)
        running = service
        job = scope.launch {
            try {
                capture(browser)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                errors[service] = failure.message ?: "Could not complete the sign-in."
            } finally {
                running = null
                job = null
            }
        }
    }
}

@Composable
private fun rememberBrowserSignIn(): BrowserSignIn {
    val scope = rememberCoroutineScope()
    return remember(scope) { BrowserSignIn(scope) }
}

/** "Sign in with …": opens a separate browser window, then Continue once signed in there. */
@Composable
private fun BrowserSignInRow(
    title: String,
    service: String,
    browser: DesktopBrowserSignIn.Browser,
    signIn: BrowserSignIn,
    capture: suspend (DesktopBrowserSignIn.Browser) -> Unit,
) {
    val busy = signIn.running == service
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable(onClick = { signIn.start(service, browser, capture) })
            .padding(horizontal = panelInset(14.dp), vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White)
            Text(
                if (busy) "Sign in in the ${browser.name} window, then press Continue" else "Opens a separate ${browser.name} window just for this",
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
            )
        }
        if (busy) {
            CircularProgressIndicator(color = DesktopAccent, strokeWidth = 2.dp, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(10.dp))
            TextButton(onClick = { DesktopBrowserSignIn.finish() }) {
                Text(DesktopStrings["continue_label", "Continue"], color = DesktopAccent)
            }
        }
    }
}

private const val SERVICE_SPOTIFY = "spotify"

@Composable
private fun ScrobblingSection(onOpenLastfm: () -> Unit, onOpenListenBrainz: () -> Unit) {
    val lastfmEnabled by DesktopScrobbleSettings.lastfmEnabled.collectAsState()
    val lastfmUser by DesktopScrobbleSettings.lastfmUsername.collectAsState()
    val lastfmSession by DesktopScrobbleSettings.lastfmSessionKey.collectAsState()
    val lbEnabled by DesktopScrobbleSettings.listenBrainzEnabled.collectAsState()
    val lbToken by DesktopScrobbleSettings.listenBrainzToken.collectAsState()
    val signedIn = DesktopFeatures.LASTFM && lastfmSession.isNotBlank()

    PanelGroup(
        header = "Scrobbling",
        footer = if (DesktopFeatures.LASTFM) "Scrobble your listens to Last.fm and ListenBrainz." else "Scrobble your listens to ListenBrainz.",
    ) {
        PanelSwitchRow(
            title = "ListenBrainz",
            subtitle = if (lbEnabled && lbToken.isNotBlank()) "Connected" else "Enter a token to enable",
            checked = lbEnabled,
            onCheckedChange = { checked ->
                if (checked && lbToken.isBlank()) onOpenListenBrainz()
                else DesktopScrobbleSettings.setListenBrainzEnabled(checked)
            },
            onClick = onOpenListenBrainz,
        )
        if (lbEnabled && lbToken.isNotBlank()) {
            DesktopCardRule()
            val primaryOnly by DesktopScrobbleSettings.listenBrainzPrimaryArtistOnly.collectAsState()
            PanelSwitchRow(
                title = DesktopStrings["scrobble_primary_artist_only", "Only scrobble primary artist"],
                subtitle = DesktopStrings["scrobble_primary_artist_only_subtitle", "Use the first artist when a track credits multiple artists"],
                checked = primaryOnly,
                onCheckedChange = DesktopScrobbleSettings::setListenBrainzPrimaryArtistOnly,
            )
        }
        if (DesktopFeatures.LASTFM) {
        DesktopCardRule()
        PanelSwitchRow(
            title = "Last.fm",
            subtitle = when {
                !DesktopScrobbling.canSignInToLastFm -> "This build has no Last.fm API key"
                signedIn -> "Signed in as $lastfmUser"
                else -> "Tap to sign in"
            },
            checked = lastfmEnabled,
            enabled = DesktopScrobbling.canSignInToLastFm,
            onCheckedChange = { checked ->
                if (checked && !signedIn) onOpenLastfm() else DesktopScrobbleSettings.setLastfmEnabled(checked)
            },
            onClick = { if (signedIn) DesktopScrobbleSettings.signOutOfLastfm() else onOpenLastfm() },
        )
        }
        if (lastfmEnabled && signedIn) {
            val scrobble by DesktopScrobbleSettings.lastfmScrobble.collectAsState()
            val nowPlaying by DesktopScrobbleSettings.lastfmNowPlaying.collectAsState()
            val primaryOnly by DesktopScrobbleSettings.lastfmPrimaryArtistOnly.collectAsState()
            DesktopCardRule()
            PanelSwitchRow(
                title = DesktopStrings["scrobble_tracks", "Scrobble tracks"],
                subtitle = DesktopStrings["scrobble_tracks_subtitle", "Log plays to your Last.fm timeline"],
                checked = scrobble,
                onCheckedChange = DesktopScrobbleSettings::setLastfmScrobble,
            )
            DesktopCardRule()
            PanelSwitchRow(
                title = DesktopStrings["scrobble_primary_artist_only", "Only scrobble primary artist"],
                subtitle = DesktopStrings["scrobble_primary_artist_only_subtitle", "Use the first artist when a track credits multiple artists"],
                checked = primaryOnly,
                onCheckedChange = DesktopScrobbleSettings::setLastfmPrimaryArtistOnly,
            )
            DesktopCardRule()
            PanelSwitchRow(
                title = DesktopStrings["now_playing", "Now playing"],
                subtitle = DesktopStrings["lastfm_now_playing_subtitle", "Update Last.fm with what you are listening to"],
                checked = nowPlaying,
                onCheckedChange = DesktopScrobbleSettings::setLastfmNowPlaying,
            )
        }
    }

    if (lastfmEnabled && signedIn) {
        val minDuration by DesktopScrobbleSettings.minDuration.collectAsState()
        val delayPercent by DesktopScrobbleSettings.delayPercent.collectAsState()
        val delaySeconds by DesktopScrobbleSettings.delaySeconds.collectAsState()
        PanelGroup(header = "Scrobble timing") {
            PanelSliderRow(
                "Minimum song duration",
                "Shorter songs will not scrobble",
                "${minDuration}s",
                minDuration.toFloat(),
                15f..120f,
                20,
            ) { DesktopScrobbleSettings.setMinDuration(it.roundToInt()) }
            DesktopCardRule()
            PanelSliderRow(
                "Scrobble delay",
                "How far into a song to scrobble it",
                "${(delayPercent * 100).roundToInt()}%",
                delayPercent,
                0.1f..1.0f,
                8,
            ) { DesktopScrobbleSettings.setDelayPercent(it) }
            DesktopCardRule()
            PanelSliderRow(
                "Maximum delay",
                "Maximum scrobble delay in seconds",
                "${delaySeconds}s",
                delaySeconds.toFloat(),
                30f..300f,
                26,
            ) { DesktopScrobbleSettings.setDelaySeconds(it.roundToInt()) }
        }
    }
}

/** What Discord will draw, so the switches above can be judged without leaving. */
@Composable
private fun RichPresencePreview(
    song: Song?,
    heading: String,
    verb: String,
    useDetails: Boolean,
    button1Text: String,
    button1Visible: Boolean,
    button2Text: String,
    button2Visible: Boolean,
) {
    val title = song?.title ?: "Song title"
    val artist = song?.artist ?: "Artist"
    Column(Modifier.fillMaxWidth().padding(16.dp)) {
        Text(
            "$verb $heading".uppercase(Locale.ROOT),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.W700,
            color = Color.White,
        )
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.Top) {
            val shape = RoundedCornerShape(6.dp)
            if (song?.thumbnailUrl != null) {
                DesktopArtwork(song.thumbnailUrl, Modifier.size(84.dp).clip(shape), px = 240)
            } else {
                Box(Modifier.size(84.dp).clip(shape).background(DesktopDivider))
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                // Discord bolds whichever line the display type names, which is
                // the whole point of "Lead with the song".
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp),
                    fontWeight = if (useDetails) FontWeight.W700 else FontWeight.W400,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    artist,
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                    fontWeight = if (useDetails) FontWeight.W400 else FontWeight.W700,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                song?.albumName?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = DesktopSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (button1Visible || button2Visible) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (button1Visible) {
                    PreviewButton(
                        DesktopDiscordSettings.resolveVariables(
                            button1Text.ifEmpty { DesktopDiscordSettings.DEFAULT_BUTTON_1 },
                            title, artist, song?.albumName,
                        ),
                    )
                }
                if (button2Visible) {
                    PreviewButton(
                        DesktopDiscordSettings.resolveVariables(
                            button2Text.ifEmpty { DesktopDiscordSettings.DEFAULT_BUTTON_2 },
                            title, artist, song?.albumName,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewButton(label: String) {
    Box(
        Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(horizontal = 12.dp, vertical = 7.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private class DiscordChoice(
    val title: String,
    val message: String,
    val options: List<DesktopDiscordSettings.Choice>,
    val selected: () -> String,
    val onSelect: (String) -> Unit,
)

private class DiscordField(
    val title: String,
    val message: String,
    val placeholder: String,
    val initial: () -> String,
    val onSave: (String) -> Unit,
)

@Composable
private fun PanelGroup(
    header: String? = null,
    footer: String? = null,
    /** Keeps its box on a page too — the preview, which is a picture of a card. */
    boxed: Boolean = false,
    content: @Composable () -> Unit,
) {
    val page = LocalDesktopPanelIsPage.current
    Column(Modifier.fillMaxWidth().padding(horizontal = panelInset(16.dp))) {
        header?.let {
            Text(
                it.uppercase(Locale.ROOT),
                style = MaterialTheme.typography.labelSmall,
                color = DesktopSecondary,
                modifier = Modifier.padding(start = panelInset(6.dp), top = 14.dp, bottom = 6.dp),
            )
        }
        Column(
            if (page && !boxed) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().desktopCardInset(RoundedCornerShape(12.dp)),
        ) { content() }
        footer?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
                modifier = Modifier.padding(start = panelInset(6.dp), end = panelInset(6.dp), top = 6.dp),
            )
        }
    }
}

@Composable
private fun PanelSwitchRow(
    title: String,
    subtitle: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .desktopRowClickable(enabled = enabled) { onClick?.invoke() ?: onCheckedChange(!checked) }
            .padding(horizontal = panelInset(14.dp), vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (enabled) Color.White else DesktopSecondary)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
            }
        }
        Spacer(Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, colors = desktopSwitchColors())
    }
}

@Composable
private fun PanelValueRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().desktopRowClickable(onClick = onClick).padding(horizontal = panelInset(14.dp), vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = Color.White, modifier = Modifier.weight(1f))
        Text(value, color = DesktopSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun PanelActionRow(title: String, subtitle: String, destructive: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().desktopRowClickable(onClick = onClick).padding(horizontal = panelInset(14.dp), vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = if (destructive) DesktopDestructive else Color.White)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
        }
    }
}

@Composable
private fun PanelSliderRow(
    title: String,
    subtitle: String,
    readout: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onValueChange: (Float) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = panelInset(14.dp), vertical = 9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, color = Color.White)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
            }
            Text(readout, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall)
        }
        DesktopBareSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            steps = steps,
            modifier = Modifier.fillMaxWidth().height(26.dp),
        )
    }
}

/** One-of-several, the shape Android's `ChoiceAlert` has. */
@Composable
internal fun DesktopChoiceDialog(
    title: String,
    message: String,
    options: List<DesktopDiscordSettings.Choice>,
    selected: String,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    DesktopDialogPanel(onDismiss = onDismiss, maxWidth = 380, popup = true) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = Color.White)
            Text(
                message,
                modifier = Modifier.padding(top = 5.dp),
                style = MaterialTheme.typography.bodySmall,
                color = DesktopSecondary,
            )
        }
        options.forEach { option ->
            DesktopCardRule()
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onSelect(option.id) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(option.label, color = Color.White)
                    Text(option.detail, style = MaterialTheme.typography.bodySmall, color = DesktopSecondary)
                }
                if (option.id == selected) {
                    Icon(TuneTableIcons.Check, DesktopStrings["selected", "Selected"], tint = DesktopAccent, modifier = Modifier.size(18.dp))
                }
            }
        }
        DesktopCardRule()
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onDismiss) { Text(DesktopStrings["cancel", "Cancel"], color = DesktopSecondary) }
        }
    }
}
