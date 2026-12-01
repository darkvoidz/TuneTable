package com.darkvoidz.tunetable.ui.player

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.ui.replay.ShareAction
import com.darkvoidz.tunetable.ui.replay.cacheForSharing
import com.darkvoidz.tunetable.ui.replay.saveToGallery
import com.darkvoidz.tunetable.ui.replay.sendIntent
import com.darkvoidz.tunetable.ui.theme.rememberAccentColors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/**
 * The song the "Now spinning" sheet is open for, or null when it is shut.
 *
 * Held here rather than as state in the app's top composable, which is
 * already as large as a single JVM method may be: the player's menu only has
 * to set this, and [NowSpinningShareHost] does the rest.
 */
object NowSpinningShare {
    val song = MutableStateFlow<Song?>(null)

    fun open(song: Song) {
        this.song.value = song
    }

    fun close() {
        song.value = null
    }

    /**
     * Whether Share opens the picture: from the player itself (not its
     * queue), in Turntable mode with the card's switch on.
     */
    // Always: the record card is TuneTable's share card, Turntable mode or
    // not, with Share link instead on the sheet for just the link.
    fun offeredFor(fromPlayer: Boolean): Boolean = fromPlayer
}

/** Mounts the sheet while [NowSpinningShare] has a song. Placed once, at the app's top level. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowSpinningShareHost() {
    val song by NowSpinningShare.song.collectAsStateWithLifecycle()
    val current = song ?: return
    ModalBottomSheet(
        onDismissRequest = NowSpinningShare::close,
        // Full height at once, as the Replay's: the picture and its two
        // buttons are the whole sheet, and half-open hid the buttons.
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.background,
    ) {
        NowSpinningShareSheet(song = current, onDismiss = NowSpinningShare::close)
    }
}

/**
 * The picture, Save and Share — the same sheet the Replay and lyrics cards
 * use — and under them a way to send the plain link instead, for a song that
 * has one. A file on the device has no link but still gets its picture.
 */
@Composable
private fun NowSpinningShareSheet(song: Song, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val accent = rememberAccentColors()
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }

    LaunchedEffect(song.videoId, accent) {
        picture = null
        failed = false
        picture = runCatching {
            renderNowSpinningCard(
                context,
                NowSpinningRequest(
                    title = song.title,
                    artist = song.artist,
                    artworkUrl = song.thumbnailUrl,
                    accentStart = accent.start.toArgb(),
                    accentEnd = accent.end.toArgb(),
                    listenable = songLink(song) != null,
                ),
            )
        }.onFailure { failed = true }.getOrNull()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.share_now_spinning),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Text(
            text = stringResource(R.string.share_now_spinning_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        Box(
            Modifier
                .fillMaxWidth(0.42f)
                .align(Alignment.CenterHorizontally)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val image = picture
            when {
                image != null -> Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = stringResource(R.string.now_spinning),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
                failed -> Text(
                    text = stringResource(R.string.couldnt_draw_picture),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                else -> CircularProgressIndicator()
            }
        }

        Spacer(Modifier.height(22.dp))
        val ready = picture != null
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShareAction(
                label = if (saved) stringResource(R.string.saved) else stringResource(R.string.save),
                icon = Icons.Rounded.Download,
                accent = false,
                enabled = ready && !saved,
                modifier = Modifier.weight(1f),
            ) {
                val image = picture ?: return@ShareAction
                scope.launch {
                    saved = saveToGallery(context, image, song.title, prefix = "tunetable-now-spinning")
                }
            }
            ShareAction(
                label = stringResource(R.string.share),
                icon = Icons.Rounded.IosShare,
                accent = true,
                enabled = ready,
                modifier = Modifier.weight(1f),
            ) {
                val image = picture ?: return@ShareAction
                scope.launch {
                    val uri = cacheForSharing(context, image, fileName = "now-spinning.png") ?: return@launch
                    // The link travels with the picture as text: tappable in
                    // a chat, and dropped by apps (a story) that take only
                    // the picture.
                    val send = sendIntent(uri).apply {
                        songLink(song)?.let { link ->
                            putExtra(Intent.EXTRA_TEXT, listOf(song.title, song.artist).filter { it.isNotBlank() }.joinToString(" – ") + "\n" + link)
                        }
                    }
                    context.startActivity(
                        Intent.createChooser(send, context.getString(R.string.share_now_spinning)),
                    )
                    onDismiss()
                }
            }
        }

        if (song.localUri == null && song.videoId.isNotBlank()) {
            Text(
                text = stringResource(R.string.share_link_instead),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.W600,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable {
                        shareLink(context, song)
                        onDismiss()
                    }
                    .padding(vertical = 12.dp),
            )
        }
    }
}

/** The song's YouTube Music link, or null for a file on this device. */
private fun songLink(song: Song): String? =
    if (song.localUri == null && song.videoId.isNotBlank()) "https://music.youtube.com/watch?v=${song.videoId}" else null

/** The song's YouTube Music link, as plain text — what Share sent before the picture. */
private fun shareLink(context: Context, song: Song) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "https://music.youtube.com/watch?v=${song.videoId}")
    }
    context.startActivity(Intent.createChooser(send, song.title))
}
