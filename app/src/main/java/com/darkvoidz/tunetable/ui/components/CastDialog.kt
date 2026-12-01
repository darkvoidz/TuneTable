package com.darkvoidz.tunetable.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.Brush
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentSelectedBorder
import com.darkvoidz.tunetable.ui.theme.accentTile
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.playback.cast.CastController
import com.darkvoidz.tunetable.playback.wiim.WiimController
import com.darkvoidz.tunetable.sharedui.resources.Res
import com.darkvoidz.tunetable.sharedui.resources.wiim_no_wifi
import com.darkvoidz.tunetable.sharedui.resources.wiim_nothing_found
import com.darkvoidz.tunetable.sharedui.resources.wiim_output_subtitle
import com.darkvoidz.tunetable.sharedui.resources.wiim_row_subtitle
import com.darkvoidz.tunetable.sharedui.resources.wiim_search_failed
import com.darkvoidz.tunetable.sharedui.resources.wiim_searching
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import com.darkvoidz.tunetable.ui.haptics.Haptic
import com.darkvoidz.tunetable.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState

/**
 * Where to send the music: the receivers on this network, opened from the
 * output drawer's Cast row.
 *
 * Drawn in [AudioPopupCard], the card the audio pipeline readout uses, so the
 * two popups off the same drawer are visibly one family. The list is live —
 * receivers are found, and lost, while it is open — and the router is asked to
 * scan for as long as it is, which is the only time that is worth its cost.
 */
@Composable
fun CastDialog(
    hazeState: HazeState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** WiiM and other LinkPlay devices instead of Cast receivers, with a way to search again. */
    linkPlay: Boolean = false,
) {
    val context = LocalContext.current
    val cast by (if (linkPlay) WiimController.state else CastController.state).collectAsStateWithLifecycle()
    val search by WiimController.search.collectAsStateWithLifecycle()
    var round by remember { mutableIntStateOf(0) }
    val haptics = rememberHaptics()
    // Set by tapping a receiver, so the popup closes itself when that receiver
    // connects — but not when somebody opens it while already casting.
    var picked by remember { mutableStateOf(false) }

    DisposableEffect(cast.supported, round) {
        val stop = if (linkPlay) WiimController.discover(context) else CastController.discover(active = true)
        onDispose(stop)
    }
    LaunchedEffect(cast.connectedName, picked) {
        if (picked && cast.connectedName != null) onDismiss()
    }

    AudioPopupCard(
        hazeState = hazeState,
        title = if (linkPlay) stringResource(Res.string.wiim_output_subtitle) else stringResource(R.string.cast_dialog_title),
        subtitle = if (linkPlay) stringResource(Res.string.wiim_row_subtitle) else stringResource(R.string.cast_dialog_subtitle),
        doneLabel = stringResource(R.string.done),
        onDismiss = onDismiss,
        modifier = modifier,
        badge = if (linkPlay) Icons.Rounded.Speaker else Icons.Rounded.Cast,
        // Stop casting, while there is something to stop, as a quiet pill over Done.
        footer = {
            // A fresh search: the list empties and fills again with whatever answers now.
            if (linkPlay) {
                PopupPillButton(
                    label = stringResource(R.string.smb_scan_again),
                    onClick = {
                        haptics.play(Haptic.Select)
                        round++
                    },
                    primary = false,
                )
            }
            if (cast.casting) {
                PopupPillButton(
                    label = stringResource(if (linkPlay) R.string.disconnect else R.string.cast_stop),
                    onClick = {
                        haptics.play(Haptic.Select)
                        if (linkPlay) WiimController.disconnect(resumeHere = true) else CastController.disconnect(resumeHere = true)
                        onDismiss()
                    },
                    primary = false,
                )
            }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (cast.devices.isEmpty()) {
                if (linkPlay) {
                    SearchingRow(
                        title = stringResource(Res.string.wiim_searching),
                        hint = when (search) {
                            WiimController.Search.NOTHING_FOUND -> stringResource(Res.string.wiim_nothing_found)
                            WiimController.Search.NO_WIFI -> stringResource(Res.string.wiim_no_wifi)
                            WiimController.Search.FAILED -> stringResource(Res.string.wiim_search_failed)
                            else -> stringResource(R.string.cast_searching_hint)
                        },
                        spinning = search == WiimController.Search.SEARCHING || search == WiimController.Search.IDLE,
                    )
                } else {
                    SearchingRow()
                }
            } else {
                cast.devices.forEach { device ->
                    CastDeviceRow(
                        linkPlay = linkPlay,
                        name = device.name,
                        connecting = device.connecting,
                        connected = cast.casting && device.connected,
                        onClick = {
                            if (!device.connected) {
                                haptics.play(Haptic.Select)
                                picked = true
                                // The WiiM hands over once the receiver is up — see CastPlayback.
                                if (linkPlay) WiimController.connect(device.id) else CastController.connect(device.id)
                            }
                        },
                    )
                }
                // The scan carries on while the list is open; say so quietly.
                Row(
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        color = Accent.Icon,
                        strokeWidth = 1.75.dp,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.cast_searching),
                        style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                        color = Color.White.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CastDeviceRow(
    linkPlay: Boolean,
    name: String,
    connecting: Boolean,
    connected: Boolean,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val shape = RoundedCornerShape(16.dp)
    // Each receiver a card; the connected one washed in the accent and outlined.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color.White.copy(alpha = if (pressed) 0.12f else 0.06f))
            .then(
                if (connected) {
                    Modifier
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    Accent.Start.copy(alpha = 0.24f * minOf(Accent.washScale, 1.6f)),
                                    Accent.End.copy(alpha = 0.20f * minOf(Accent.washScale, 1.6f)),
                                ),
                            ),
                        )
                        .accentSelectedBorder(shape)
                } else {
                    Modifier
                },
            )
            .clickable(interactionSource = interactionSource, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .accentTile(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = when {
                    linkPlay -> Icons.Rounded.Speaker
                    connected -> Icons.Rounded.CastConnected
                    else -> Icons.Rounded.Cast
                },
                contentDescription = null,
                tint = Accent.TileGlyph,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontSize = 15.sp,
                    fontWeight = if (connected) FontWeight.W600 else FontWeight.Normal,
                ),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (connecting || connected) {
                Text(
                    text = stringResource(
                        when {
                            connecting -> R.string.cast_device_connecting
                            linkPlay -> R.string.connected
                            else -> R.string.cast_device_connected
                        },
                    ),
                    modifier = Modifier.padding(top = 1.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                    color = Color.White.copy(alpha = 0.6f),
                )
            }
        }
        when {
            connecting -> CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                color = Accent.Icon,
                strokeWidth = 1.75.dp,
            )
            connected -> Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Accent.Icon,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Shown until the first receiver turns up; it is also what an empty network looks like. */
@Composable
private fun SearchingRow(
    title: String = stringResource(R.string.cast_searching),
    hint: String = stringResource(R.string.cast_searching_hint),
    spinning: Boolean = true,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (spinning) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                color = Accent.Icon,
                trackColor = Color.White.copy(alpha = 0.15f),
                strokeWidth = 3.dp,
            )
            Spacer(Modifier.height(12.dp))
        }
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, fontWeight = FontWeight.W600),
            color = Color.White,
        )
        Text(
            text = hint,
            modifier = Modifier.padding(top = 4.dp),
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp, lineHeight = 17.sp),
            color = Color.White.copy(alpha = 0.68f),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}
