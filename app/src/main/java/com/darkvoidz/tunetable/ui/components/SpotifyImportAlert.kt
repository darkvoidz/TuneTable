package com.darkvoidz.tunetable.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import com.darkvoidz.tunetable.ui.theme.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.playback.MusicLink
import com.darkvoidz.tunetable.playback.LinkRequest
import com.darkvoidz.tunetable.data.YtMusicRepository
import coil3.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.size
import android.net.Uri
import com.darkvoidz.tunetable.data.model.PlaylistPrivacy
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.apple.AppleMusicImporter
import com.darkvoidz.tunetable.data.spotify.SpotifyImportTrack
import com.darkvoidz.tunetable.data.spotify.SpotifyImporter
import com.darkvoidz.tunetable.data.importer.PlaylistFile
import com.darkvoidz.tunetable.data.importer.PlaylistLinks
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.materials.ExperimentalHazeMaterialsApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val IMPORT_LANGUAGES = listOf(
    "Tamil",
    "Telugu",
    "Kannada",
    "Malayalam",
    "Hindi",
    "English",
    "Multilingual",
    "No Preference",
    "Manual / Other",
)

/**
 * Paste a Spotify or Apple Music playlist link, match its songs on YouTube
 * Music, keep the result. An Apple Music link is read from its public page
 * ([AppleMusicImporter]): no Apple sign-in, and nothing plays from Apple.
 *
 * The same frosted card as the addon editor, rather than a Material dialog.
 * The "who can see it" row exists only for [signedIn]: it is a YouTube Music
 * setting, and a playlist kept on this device has no audience to choose.
 * Songs that matched nothing are listed once the playlist is made, instead of
 * being dropped without a word.
 */
@OptIn(ExperimentalHazeMaterialsApi::class)
@Composable
fun SpotifyImportAlert(
    hazeState: HazeState,
    signedIn: Boolean,
    /** Called once the songs are matched; [privacy] is meaningful only when signed in. */
    onImported: (title: String, privacy: PlaylistPrivacy, songs: List<Song>) -> Unit,
    onDismiss: () -> Unit,
    /** A YouTube Music or YouTube link's page, opened. */
    onOpen: (browseId: String, title: String) -> Unit = { _, _ -> },
    /** A YouTube Music playlist or album saved to the library, by its playlist id. */
    onSaveToLibrary: (playlistId: String, title: String) -> Unit = { _, _ -> },
    /** A link pasted on the Import page: filled in and started at once. */
    initialLink: String? = null,
    /** A playlist file read on the Import page: its songs are matched at once. */
    preloaded: PlaylistFile.Parsed? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var link by remember { mutableStateOf(initialLink.orEmpty()) }
    var privacy by remember { mutableStateOf(PlaylistPrivacy.PRIVATE) }
    var selectedLanguage by remember { mutableStateOf("No Preference") }
    var customLanguageInput by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var unmatched by remember { mutableStateOf<List<SpotifyImportTrack>?>(null) }
    /** Songs an Apple Music page counted but didn't list, so they couldn't be imported. */
    var notListed by remember { mutableStateOf(0) }
    var found by remember { mutableStateOf<LinkedRelease?>(null) }

    fun language(): String? = if (selectedLanguage == "Manual / Other") {
        customLanguageInput.trim().ifBlank { null }
    } else {
        selectedLanguage
    }

    /**
     * Matches [tracks] on YouTube Music and keeps them as [name]. Closes when
     * every song made it; otherwise lists what didn't ([skipped] counts songs
     * the link's page never listed).
     */
    suspend fun matchAndKeep(name: String, tracks: List<SpotifyImportTrack>, skipped: Int, note: String? = null) {
        val (songs, missed) = SpotifyImporter.resolveToSongs(tracks, language()) { done, total ->
            status = context.getString(R.string.spotify_import_matching, done, total)
        }
        if (songs.isEmpty()) error(context.getString(R.string.spotify_import_none))
        onImported(name, privacy, songs)
        if (missed.isEmpty() && skipped == 0 && note == null) {
            onDismiss()
        } else {
            notListed = skipped
            status = note
            unmatched = missed
        }
    }

    fun start() {
        val apple = AppleMusicImporter.parse(link)
        if (apple != null) {
            working = true
            failed = false
            status = context.getString(R.string.apple_import_fetching)
            scope.launch {
                try {
                    val page = AppleMusicImporter.fetch(apple)
                    if (page.tracks.isEmpty()) error(context.getString(R.string.spotify_import_empty_playlist))
                    matchAndKeep(page.title, page.tracks, page.notListed)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = context.getString(R.string.spotify_import_failed, e.message.orEmpty())
                    failed = true
                }
                working = false
            }
            return
        }
        // Deezer and Tidal: their song names, then matched as Spotify's are.
        PlaylistLinks.serviceOf(link)?.let { service ->
            working = true
            failed = false
            status = context.getString(R.string.import_reading_from, service)
            scope.launch {
                try {
                    val linked = PlaylistLinks.fetch(link)
                    if (linked.tracks.isEmpty()) error(context.getString(R.string.spotify_import_empty_playlist))
                    matchAndKeep(
                        linked.title,
                        linked.tracks,
                        skipped = 0,
                        note = if (linked.partial) context.getString(R.string.import_tidal_partial, linked.tracks.size) else null,
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = context.getString(R.string.spotify_import_failed, e.message.orEmpty())
                    failed = true
                }
                working = false
            }
            return
        }
        val albumId = SpotifyImporter.extractAlbumId(link)
        val id = SpotifyImporter.extractPlaylistId(link) ?: albumId
        if (id == null) {
            // Not Spotify: a YouTube Music or YouTube playlist or album link,
            // looked up so it can be shown before it is opened or saved.
            val browseId = youTubeReleaseId(link)
            if (browseId == null) {
                status = context.getString(R.string.spotify_import_invalid)
                failed = true
                return
            }
            working = true
            failed = false
            status = context.getString(R.string.link_import_looking)
            scope.launch {
                try {
                    val page = YtMusicRepository.browseSongs(browseId).getOrThrow()
                    found = LinkedRelease(
                        browseId = browseId,
                        title = page.header?.title.orEmpty().ifBlank { context.getString(R.string.playlist) },
                        subtitle = page.header?.subtitle.orEmpty(),
                        artworkUrl = page.header?.thumbnailUrl ?: page.songs.firstOrNull()?.thumbnailUrl,
                        playlistId = page.library?.playlistId,
                    )
                    status = null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = context.getString(R.string.spotify_import_failed, e.message.orEmpty())
                    failed = true
                }
                working = false
            }
            return
        }
        working = true
        failed = false
        status = context.getString(R.string.spotify_import_fetching)
        scope.launch {
            try {
                val (name, tracks) = SpotifyImporter.fetchPlaylistTracks(id, if (id == albumId) "album" else "playlist")
                matchAndKeep(name, tracks, skipped = 0)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = context.getString(R.string.spotify_import_failed, e.message.orEmpty())
                failed = true
            }
            working = false
        }
    }

    // Opened from the Import page with a link or a file already in hand.
    androidx.compose.runtime.LaunchedEffect(Unit) {
        when {
            preloaded != null -> {
                status = context.getString(R.string.spotify_import_matching, 0, preloaded.tracks.size)
                working = true
                failed = false
                try {
                    matchAndKeep(preloaded.title, preloaded.tracks, skipped = 0)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = context.getString(R.string.spotify_import_failed, e.message.orEmpty())
                    failed = true
                }
                working = false
            }
            !initialLink.isNullOrBlank() -> start()
        }
    }

    AlertScaffold(hazeState = hazeState, onDismiss = { if (!working) onDismiss() }) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 520.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = stringResource(R.string.spotify_import_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            val missed = unmatched
            val release = found
            if (release != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AsyncImage(
                        model = release.artworkUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)),
                    )
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(
                            text = release.title,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.W600),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                        )
                        if (release.subtitle.isNotBlank()) {
                            Text(
                                text = release.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                            )
                        }
                    }
                }
                status?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(top = 10.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
            } else if (missed != null) {
                if (notListed > 0) {
                    Text(
                        text = stringResource(R.string.apple_import_not_listed, notListed),
                        modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                    )
                }
                status?.let {
                    Text(
                        text = it,
                        modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                        color = MaterialTheme.colorScheme.primary,
                        textAlign = TextAlign.Center,
                    )
                }
                if (missed.isNotEmpty()) Text(
                    text = stringResource(R.string.spotify_import_unmatched, missed.size),
                    modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center,
                )
                if (missed.isNotEmpty()) Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 200.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    missed.forEach { track ->
                        Text(
                            text = if (track.artist.isBlank()) track.title else "${track.title} · ${track.artist}",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                Text(
                    text = status ?: stringResource(
                        if (signedIn) R.string.spotify_import_description
                        else R.string.spotify_import_description_local,
                    ),
                    modifier = Modifier.padding(top = 4.dp, bottom = 14.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                    color = when {
                        status == null -> MaterialTheme.colorScheme.onSurface
                        failed -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.primary
                    },
                    textAlign = TextAlign.Center,
                )
                PillTextField(
                    value = link,
                    onValueChange = {
                        link = it
                        if (failed) {
                            status = null
                            failed = false
                        }
                    },
                    placeholder = stringResource(R.string.spotify_import_hint),
                    enabled = !working,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (link.isNotBlank() && !working) start() }),
                )
                Text(
                    text = stringResource(R.string.spotify_import_language_preference),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp, bottom = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    IMPORT_LANGUAGES.forEach { lang ->
                        val selected = lang == selectedLanguage
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(percent = 50))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                )
                                .clickable(enabled = !working) {
                                    selectedLanguage = lang
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = lang,
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 11.sp),
                                color = if (selected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                if (selectedLanguage == "Manual / Other") {
                    Spacer(Modifier.height(8.dp))
                    PillTextField(
                        value = customLanguageInput,
                        onValueChange = { customLanguageInput = it },
                        placeholder = stringResource(R.string.spotify_import_language_hint),
                        enabled = !working,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Text, imeAction = ImeAction.Done),
                    )
                }
                if (signedIn) {
                    Text(
                        text = stringResource(R.string.who_can_see_it),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 14.dp, bottom = 6.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        PlaylistPrivacy.entries.forEach { option ->
                            val selected = option == privacy
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(percent = 50))
                                    .background(
                                        if (selected) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.surfaceVariant,
                                    )
                                    .clickable(enabled = !working) { privacy = option }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        AlertRule()
        val release = found
        if (release != null) {
            AlertAction(
                label = stringResource(R.string.add_to_library),
                emphasised = true,
                enabled = !working,
                onClick = {
                    val playlistId = release.playlistId
                    if (signedIn && playlistId != null) {
                        onSaveToLibrary(playlistId, release.title)
                        onDismiss()
                    } else {
                        // Signed out: a copy kept on this device, the way a
                        // Spotify playlist is.
                        working = true
                        status = context.getString(R.string.spotify_import_fetching)
                        scope.launch {
                            val songs = YtMusicRepository.allSongs(release.browseId).getOrNull().orEmpty()
                            working = false
                            if (songs.isEmpty()) {
                                status = context.getString(R.string.spotify_import_empty_playlist)
                                failed = true
                            } else {
                                onImported(release.title, privacy, songs)
                                onDismiss()
                            }
                        }
                    }
                },
            )
            AlertRule()
            AlertAction(
                label = stringResource(R.string.open),
                emphasised = false,
                enabled = !working,
                onClick = {
                    onOpen(release.browseId, release.title)
                    onDismiss()
                },
            )
            AlertRule()
            AlertAction(label = stringResource(R.string.cancel), emphasised = false, onClick = onDismiss, enabled = !working)
        } else if (unmatched != null) {
            AlertAction(label = stringResource(R.string.done), emphasised = true, onClick = onDismiss)
        } else {
            AlertAction(
                label = stringResource(R.string.spotify_import_button),
                emphasised = true,
                onClick = ::start,
                enabled = link.isNotBlank() && !working,
            )
            AlertRule()
            AlertAction(
                label = stringResource(R.string.cancel),
                emphasised = false,
                onClick = onDismiss,
                enabled = !working,
            )
        }
    }
}

/** A YouTube Music release a pasted link pointed at. */
private data class LinkedRelease(
    val browseId: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String?,
    /** What saving it to the library is done by; null when it can't be saved. */
    val playlistId: String?,
)

/**
 * The playlist or album a YouTube Music or YouTube link points at, as the
 * browse id its page is fetched by — or null for anything else. A link pasted
 * without its https:// is read as if it had one.
 */
private fun youTubeReleaseId(input: String): String? {
    val raw = input.trim().takeIf { it.isNotEmpty() } ?: return null
    val url = if ("://" in raw) raw else "https://$raw"
    val page = runCatching { MusicLink.parse(Uri.parse(url)) }.getOrNull() as? LinkRequest.Page ?: return null
    return page.browseId.takeIf { it.startsWith("VL") || it.startsWith("MPREb") }
}
