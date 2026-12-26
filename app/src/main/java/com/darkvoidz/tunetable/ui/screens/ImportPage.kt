package com.darkvoidz.tunetable.ui.screens

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.importer.ForeignLibrary
import com.darkvoidz.tunetable.data.importer.ForeignSong
import com.darkvoidz.tunetable.data.importer.LibraryImport
import com.darkvoidz.tunetable.data.importer.PlaylistFile
import com.darkvoidz.tunetable.data.importer.UnsupportedBackupException
import com.darkvoidz.tunetable.data.model.PlaylistPrivacy
import com.darkvoidz.tunetable.ui.MainViewModel
import com.darkvoidz.tunetable.ui.components.IosSwitch
import com.darkvoidz.tunetable.ui.components.PillTextField
import com.darkvoidz.tunetable.ui.components.SpotifyImportAlert
import com.darkvoidz.tunetable.ui.icons.SfIcons
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

/**
 * Settings › Your data › Import, and the Library's "Import" card: everything
 * that brings music in from somewhere else, on one page.
 *
 * A playlist from a link or a file, matched song by song in the same dialog
 * "Add from link" always used; or a whole library from another app's backup,
 * shown first and brought in once the person has chosen what to take.
 */
@Composable
fun ImportPage(
    viewModel: MainViewModel,
    hazeState: HazeState,
    signedIn: Boolean,
    contentPadding: PaddingValues,
    showNotice: (String) -> Unit,
    onDone: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var link by remember { mutableStateOf("") }
    // What the link dialog is opened with: a link, or a file's songs.
    var openLink by remember { mutableStateOf<String?>(null) }
    var openFile by remember { mutableStateOf<PlaylistFile.Parsed?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    var stage by remember { mutableStateOf<Stage>(Stage.Start) }
    var message by remember { mutableStateOf<String?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            message = null
            val parsed = runCatching {
                withContext(Dispatchers.IO) {
                    val text = context.contentResolver.openInputStream(uri)?.use {
                        readCapped(it, MAX_PLAYLIST_FILE_BYTES).decodeToString()
                    } ?: error("")
                    PlaylistFile.parse(displayName(context, uri), text)
                }
            }
            parsed.fold(
                onSuccess = {
                    if (it.tracks.isEmpty()) {
                        message = context.getString(R.string.import_file_empty)
                    } else {
                        openLink = null
                        openFile = it
                        showDialog = true
                    }
                },
                onFailure = { message = context.getString(R.string.import_file_failed, it.message.orEmpty()) },
            )
        }
    }

    val backupPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        stage = Stage.Reading
        message = null
        scope.launch {
            stage = try {
                val library = LibraryImport.open(context, uri)
                Stage.Preview(library, displayName(context, uri))
            } catch (e: CancellationException) {
                throw e
            } catch (e: UnsupportedBackupException) {
                message = context.getString(R.string.import_unsupported)
                Stage.Start
            } catch (e: Exception) {
                message = context.getString(R.string.import_file_failed, e.message.orEmpty())
                Stage.Start
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        when (val s = stage) {
            Stage.Start, Stage.Reading -> StartContent(
                link = link,
                onLink = { link = it },
                reading = s == Stage.Reading,
                message = message,
                onGo = {
                    if (link.isNotBlank()) {
                        openFile = null
                        openLink = link.trim()
                        showDialog = true
                    }
                },
                onOpenFile = { filePicker.launch(arrayOf("text/*", "audio/x-mpegurl", "application/*", "*/*")) },
                onOpenBackup = { backupPicker.launch(arrayOf("*/*")) },
            )
            is Stage.Preview -> PreviewContent(
                library = s.library,
                fileName = s.fileName,
                signedIn = signedIn,
                onImport = { choices ->
                    stage = Stage.Working(s.library, null)
                    scope.launch {
                        val likedTitle = context.getString(R.string.import_liked_from, s.library.source.appName)
                        val outcome = runCatching {
                            LibraryImport.apply(
                                library = s.library,
                                choices = choices,
                                signedIn = signedIn,
                                likedTitle = likedTitle,
                                createPlaylist = { title, songs -> viewModel.createPlaylistAndWait(title, songs) },
                                onProgress = { step, done, total ->
                                    stage = Stage.Working(s.library, progressText(context, step, done, total))
                                },
                                memory = java.io.File(context.filesDir, "import/playlists-made.txt"),
                                titleExists = { title ->
                                    viewModel.playlists.value.any { it.title.equals(title, ignoreCase = true) } ||
                                        com.darkvoidz.tunetable.data.OfflinePlaylists.playlists.value.any { it.title.equals(title, ignoreCase = true) }
                                },
                            )
                        }
                        if (signedIn) viewModel.loadLibrary()
                        stage = outcome.fold(
                            onSuccess = { Stage.Done(s.library, it) },
                            onFailure = {
                                if (it is CancellationException) throw it
                                message = context.getString(R.string.import_file_failed, it.message.orEmpty())
                                Stage.Preview(s.library, s.fileName)
                            },
                        )
                    }
                },
                message = message,
            )
            is Stage.Working -> {
                SettingsPageTitle(stringResource(R.string.import_backup_from, s.library.source.appName))
                SettingsGroup(topSpacing = 0.dp) {
                    SettingsRow(icon = SfIcons.FileDownload, title = s.status ?: stringResource(R.string.import_reading_backup))
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
                        strokeCap = StrokeCap.Round,
                    )
                }
            }
            is Stage.Done -> DoneContent(s.library, s.outcome, onDone = onDone)
        }
    }

    if (showDialog) {
        SpotifyImportAlert(
            hazeState = hazeState,
            signedIn = signedIn,
            initialLink = openLink,
            preloaded = openFile,
            onImported = { title, privacy, songs ->
                viewModel.createPlaylistWithVideoIds(title, privacy, songs.map { it.videoId }, songs) { browseId, pTitle, savedLocally ->
                    showNotice(
                        context.getString(
                            if (savedLocally && signedIn) R.string.spotify_import_local_fallback else R.string.spotify_import_done,
                            pTitle,
                        ),
                    )
                    browseId?.let { id ->
                        viewModel.openDetail(id, pTitle, "${songs.size} songs", songs.firstOrNull()?.thumbnailUrl)
                    }
                }
            },
            onOpen = { browseId, title -> viewModel.openDetail(browseId, title) },
            onSaveToLibrary = { playlistId, title ->
                scope.launch {
                    val saved = YtMusicRepository.setSaved(playlistId, true).isSuccess
                    showNotice(
                        if (saved) context.getString(R.string.link_import_added, title)
                        else context.getString(R.string.spotify_import_failed, ""),
                    )
                    if (saved) viewModel.loadLibrary()
                }
            },
            onDismiss = {
                showDialog = false
                link = ""
            },
        )
    }
}

private sealed interface Stage {
    data object Start : Stage
    data object Reading : Stage
    data class Preview(val library: ForeignLibrary, val fileName: String) : Stage
    data class Working(val library: ForeignLibrary, val status: String?) : Stage
    data class Done(val library: ForeignLibrary, val outcome: LibraryImport.Outcome) : Stage
}

@Composable
private fun StartContent(
    link: String,
    onLink: (String) -> Unit,
    reading: Boolean,
    message: String?,
    onGo: () -> Unit,
    onOpenFile: () -> Unit,
    onOpenBackup: () -> Unit,
) {
    SettingsPageTitle(stringResource(R.string.import_title))
    Text(
        text = stringResource(R.string.import_intro),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp),
    )
    SettingsGroup(
        header = stringResource(R.string.import_link_header),
        footer = stringResource(R.string.import_link_services),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            PillTextField(
                value = link,
                onValueChange = onLink,
                placeholder = stringResource(R.string.import_link_hint),
                modifier = Modifier.weight(1f),
                container = MaterialTheme.colorScheme.surface,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { onGo() }),
            )
            SmallButton(text = stringResource(R.string.import_link_go), enabled = link.isNotBlank(), onClick = onGo)
        }
        RowDivider()
        SettingsRow(
            icon = SfIcons.PlaylistPlay,
            title = stringResource(R.string.import_file),
            subtitle = stringResource(R.string.import_file_subtitle),
            onClick = onOpenFile,
        )
    }
    SettingsGroup(
        header = stringResource(R.string.import_library_header),
        footer = message ?: stringResource(R.string.import_backup_footer),
    ) {
        SettingsRow(
            icon = SfIcons.FileDownload,
            title = stringResource(if (reading) R.string.import_reading_backup else R.string.import_backup),
            subtitle = stringResource(R.string.import_backup_subtitle),
            enabled = !reading,
            onClick = onOpenBackup,
        )
        if (reading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                strokeCap = StrokeCap.Round,
            )
        }
    }
}

@Composable
private fun PreviewContent(
    library: ForeignLibrary,
    fileName: String,
    signedIn: Boolean,
    message: String?,
    onImport: (LibraryImport.Choices) -> Unit,
) {
    val context = LocalContext.current
    val playlists = library.usablePlaylists
    val playlistSongs = remember(library) { playlists.flatMap { it.songIds }.toSet().size }
    val likes = library.likedSongs.size
    val plays = library.playCount
    val savedCount = library.savedAlbums.size + library.followedArtists.size
    val likedTitle = stringResource(R.string.import_liked_from, library.source.appName)

    var takePlaylists by remember(library) { mutableStateOf(playlists.isNotEmpty()) }
    var takeLikes by remember(library) { mutableStateOf(likes > 0) }
    var takePlays by remember(library) { mutableStateOf(plays > 0) }
    var takeSaved by remember(library) { mutableStateOf(false) }

    Text(
        text = stringResource(R.string.import_backup_from, library.source.appName),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 8.dp),
    )
    SettingsPageTitle(stringResource(R.string.import_choose_header))
    Text(
        text = fileName,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp),
    )

    SettingsGroup {
        ChoiceRow(
            stringResource(R.string.import_playlists),
            stringResource(R.string.import_playlists_count, playlists.size, playlistSongs),
            takePlaylists, playlists.isNotEmpty(), { takePlaylists = it }, SfIcons.LibraryMusic,
        )
        RowDivider()
        ChoiceRow(
            stringResource(R.string.import_likes),
            stringResource(if (signedIn) R.string.import_likes_account else R.string.import_likes_device, likes, likedTitle),
            takeLikes, likes > 0, { takeLikes = it }, SfIcons.Heart,
        )
        RowDivider()
        ChoiceRow(
            stringResource(R.string.import_plays),
            library.firstPlayAt?.let {
                stringResource(R.string.import_plays_since, plays, DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it)))
            } ?: stringResource(R.string.import_plays_since, 0, "—"),
            takePlays, plays > 0, { takePlays = it }, SfIcons.BarChart,
        )
        if (signedIn && savedCount > 0) {
            RowDivider()
            ChoiceRow(
                stringResource(R.string.import_saved),
                stringResource(R.string.import_saved_count, library.savedAlbums.size, library.followedArtists.size),
                takeSaved, true, { takeSaved = it }, SfIcons.Album,
            )
        }
    }

    if (playlists.isNotEmpty()) {
        SettingsGroup(header = stringResource(R.string.import_playlists)) {
            playlists.take(PREVIEW_PLAYLISTS).forEachIndexed { i, list ->
                if (i > 0) RowDivider()
                SettingsRow(
                    title = list.name,
                    subtitle = context.resources.getQuantityString(R.plurals.song_count_plural, list.songIds.size, list.songIds.size),
                )
            }
            if (playlists.size > PREVIEW_PLAYLISTS) {
                RowDivider()
                SettingsRow(title = stringResource(R.string.import_and_more, playlists.size - PREVIEW_PLAYLISTS))
            }
        }
    }

    val anything = (takePlaylists && playlists.isNotEmpty()) || (takeLikes && likes > 0) || (takePlays && plays > 0) ||
        (takeSaved && savedCount > 0)
    Text(
        text = message ?: stringResource(if (signedIn) R.string.import_goes_account else R.string.import_goes_device),
        style = MaterialTheme.typography.bodySmall,
        color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp),
    )
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 24.dp)) {
        PrimaryButton(
            text = stringResource(if (anything) R.string.spotify_import_button else R.string.import_nothing),
            enabled = anything,
            onClick = {
                onImport(
                    LibraryImport.Choices(
                        playlists = takePlaylists && playlists.isNotEmpty(),
                        likes = takeLikes && likes > 0,
                        plays = takePlays && plays > 0,
                        saved = takeSaved && signedIn && savedCount > 0,
                    ),
                )
            },
        )
    }
}

@Composable
private fun DoneContent(library: ForeignLibrary, outcome: LibraryImport.Outcome, onDone: () -> Unit) {
    var showAll by remember { mutableStateOf(false) }
    SettingsPageTitle(stringResource(R.string.import_done_title, library.source.appName))
    val keptLocallyNote = outcome.keptLocally.takeIf { it > 0 }?.let { stringResource(R.string.import_kept_locally, it) }
    val alreadyHereNote = outcome.alreadyHere.takeIf { it > 0 }?.let { stringResource(R.string.import_already_here, it) }
    SettingsGroup(topSpacing = 0.dp, footer = listOfNotNull(alreadyHereNote, keptLocallyNote).joinToString("\n\n").ifEmpty { null }) {
        SettingsRow(icon = SfIcons.LibraryMusic, title = stringResource(R.string.import_playlists), value = outcome.playlists.toString())
        RowDivider()
        SettingsRow(icon = SfIcons.Heart, title = stringResource(R.string.import_likes), value = outcome.likes.toString())
        RowDivider()
        SettingsRow(icon = SfIcons.BarChart, title = stringResource(R.string.import_done_plays), value = outcome.plays.toString())
        if (outcome.saved > 0) {
            RowDivider()
            SettingsRow(icon = SfIcons.Album, title = stringResource(R.string.import_done_saved), value = outcome.saved.toString())
        }
    }
    val missing = outcome.missing
    if (missing.isNotEmpty()) {
        SettingsGroup(
            header = stringResource(R.string.import_missing_title, missing.size),
            footer = stringResource(R.string.import_missing_subtitle),
        ) {
            val shown = if (showAll) missing.take(MAX_MISSING_SHOWN) else missing.take(PREVIEW_MISSING)
            shown.forEachIndexed { i, song ->
                if (i > 0) RowDivider()
                SettingsRow(title = song.title.ifBlank { song.id }, subtitle = song.label())
            }
            if (!showAll && missing.size > PREVIEW_MISSING) {
                RowDivider()
                SettingsRow(
                    title = stringResource(R.string.import_see_all, missing.size),
                    icon = SfIcons.ChevronRight,
                    onClick = { showAll = true },
                )
            }
        }
    }
    Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp)) {
        PrimaryButton(text = stringResource(R.string.done), enabled = true, onClick = onDone)
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    subtitle: String,
    on: Boolean,
    enabled: Boolean,
    set: (Boolean) -> Unit,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
) {
    SettingsRow(
        icon = icon,
        title = title,
        subtitle = subtitle,
        enabled = enabled,
        trailing = { IosSwitch(checked = on && enabled, onCheckedChange = set, enabled = enabled) },
        onClick = { set(!on) },
    )
}

private fun readCapped(input: java.io.InputStream, max: Int): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (out.size() < max) {
        val n = input.read(buffer, 0, minOf(buffer.size, max - out.size()))
        if (n < 0) break
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

@Composable
private fun ForeignSong.label(): String? = artist.takeIf(String::isNotBlank)

@Composable
private fun SmallButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
    ) { Text(text) }
}

private fun progressText(context: Context, step: LibraryImport.Step, done: Int, total: Int): String = when (step) {
    LibraryImport.Step.PLAYLISTS -> context.getString(R.string.import_step_playlists, done + 1, total)
    LibraryImport.Step.LIKES -> context.getString(R.string.import_step_likes, done, total)
    LibraryImport.Step.PLAYS -> context.getString(R.string.import_step_plays)
    LibraryImport.Step.SAVED -> context.getString(R.string.import_step_saved, done + 1, total)
}

/** The picked file's own name, for the preview and a playlist file's title. */
private fun displayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/') ?: "playlist"

private const val MAX_PLAYLIST_FILE_BYTES = 5 * 1024 * 1024
private const val PREVIEW_PLAYLISTS = 4
private const val PREVIEW_MISSING = 3
private const val MAX_MISSING_SHOWN = 300
