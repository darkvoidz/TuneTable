package com.darkvoidz.tunetable.ui.player

import com.darkvoidz.tunetable.connect.ConnectUpdate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.border
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.Brush
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentSelectedBorder
import com.darkvoidz.tunetable.ui.theme.accentTile
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Earbuds
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.sharedui.resources.*
import com.darkvoidz.tunetable.ui.haptics.Haptic
import com.darkvoidz.tunetable.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Where the music is coming out, and how loud.
 *
 * Replaces two things that did not work. On Android 14 and up the headphones
 * glyph opened the *system* output switcher — a panel this app does not control,
 * styled like nothing else here, and one that routes the whole phone rather than
 * this player. Below that it opened a stock [android.app.AlertDialog] driven by
 * [android.media.MediaRouter], whose `selectRoute` is a request the framework is
 * free to ignore, and usually did.
 *
 * This one switches by telling our own player which sink to render into, which
 * is the only routing decision the app owns and the one that actually takes
 * effect — see [AudioRouting].
 *
 * A [PlayerDrawer] off the bottom edge, as the rest of the app's sheets are.
 * Outputs come first and volume follows. Every available device stays visible:
 * on a phone there are usually two, so a disclosure would cost a tap merely to
 * reveal a single row.
 */
@Composable
internal fun AudioOutputSheet(
    hazeState: HazeState,
    accountName: String?,
    onDismiss: () -> Unit,
    onOpenCast: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val outputs = rememberAudioOutputs()
    val cast by PlayerPlatform.host.castState.collectAsStateWithLifecycle()
    val watch by PlayerPlatform.host.watchOutput.collectAsStateWithLifecycle()
    // A watch comes and goes; ask again each time the drawer opens.
    LaunchedEffect(Unit) { PlayerPlatform.host.refreshWatchOutput() }

    PlayerDrawer(
        hazeState = hazeState,
        title = stringResource(Res.string.audio_output),
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        // Flat, with the playing one marked, rather than folded behind a
        // chevron. There are two outputs on a phone most of the time; one
        // of them is the answer and the other is the only alternative, so a
        // disclosure control costs a tap to reveal a single row.
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            outputs.forEach { device ->
                OutputRow(
                    device = device,
                    accountName = accountName,
                    onSelect = { PlayerPlatform.host.selectAudioOutput(device.id) },
                )
            }
            // One more place to send the music, listed with the others. The
            // receivers behind it are chosen in a popup of their own — there
            // can be any number of them, and they come and go while it is open.
            // The watch, when one with TuneTable on it is in reach: picked
            // directly, since there is only ever the one.
            if (watch.available || watch.active) {
                WatchRow(watch = watch, onClick = { PlayerPlatform.host.selectWatchOutput() })
            }
            if (cast.supported) CastRow(cast = cast, onClick = onOpenCast)
            // TuneTable on a PC on this Wi-Fi, over TuneTable Connect.
            ConnectRows()
        }

        Spacer(Modifier.height(10.dp))
        VolumeRow(routeKey = outputs)
    }
}

/**
 * Opens the receiver picker. Lit like the playing output while the music is on
 * a receiver, with that receiver's name in place of the generic title — at that
 * point it *is* the output, and the rows above it are the way back.
 */
@Composable
private fun CastRow(cast: CastUi, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val casting = cast.connectedName != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .outputCard(casting)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
            ) {
                haptics.play(Haptic.Select)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .accentTile(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (casting) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                contentDescription = null,
                tint = Accent.TileGlyph,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = cast.connectedName ?: stringResource(Res.string.cast),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (casting) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = Color.White.copy(alpha = if (casting) 1f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(
                    when {
                        cast.connecting -> Res.string.cast_connecting
                        casting -> Res.string.cast_casting
                        else -> Res.string.cast_row_subtitle
                    },
                ),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.35f),
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * The TuneTable watch app as the speaker. Drawn like an output of this phone —
 * lit, with a check, while it is the one playing — because to the listener that
 * is what it is.
 */
@Composable
private fun WatchRow(watch: WatchOutputUi, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    val active = watch.active
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .outputCard(active)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !active,
            ) {
                haptics.play(Haptic.Select)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .accentTile(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.Watch,
                contentDescription = null,
                tint = Accent.TileGlyph,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = watch.name?.takeIf(String::isNotBlank) ?: stringResource(Res.string.watch_output),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = Color.White.copy(alpha = if (active) 1f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(if (active) Res.string.audio_output_playing else Res.string.watch_output_subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (active) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Accent.Icon,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * One output. The playing one is lit and says so; the rest are there to be
 * tapped.
 */
@Composable
private fun OutputRow(
    device: AudioOutputDevice,
    accountName: String?,
    onSelect: () -> Unit,
) {
    val haptics = rememberHaptics()
    val active = device.isActive
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .outputCard(active)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !active,
            ) {
                haptics.play(Haptic.Select)
                onSelect()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .accentTile(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = iconFor(device),
                contentDescription = null,
                tint = Accent.TileGlyph,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = outputLabel(device, accountName),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = Color.White.copy(alpha = if (active) 1f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (active) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = stringResource(Res.string.audio_output_playing),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.55f),
                )
            }
        }
        if (active) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Accent.Icon,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/**
 * The phone's media volume, on the player's own slider rather than Material's.
 *
 * Two things move it, and only one of them announces itself. The hardware keys
 * broadcast `VOLUME_CHANGED_ACTION`, which is easy. A *route* change does not:
 * Android keeps one media volume index per output and silently swaps which one
 * is in force, so the number behind this bar changes with no event at all. Read
 * once at composition, as this was, the bar went on showing the level of the
 * device the listener had just moved away from.
 *
 * So [routeKey] — the outputs and the current choice — re-reads it, and re-reads
 * it again a beat later, because the framework swaps the index a moment after
 * the device list changes rather than in the same breath.
 */
@Composable
private fun VolumeRow(routeKey: Any) {
    val system = PlayerPlatform.host.volume
    val systemLevel by system.level.collectAsStateWithLifecycle()
    var level by remember(system) { mutableFloatStateOf(systemLevel) }
    var dragging by remember { mutableStateOf(false) }

    // The hardware keys move the system level; follow it, but never over a
    // finger: the listener's own drag is the one source of truth this must
    // not fight.
    LaunchedEffect(systemLevel) {
        if (!dragging) level = systemLevel
    }

    LaunchedEffect(routeKey) {
        repeat(VOLUME_REREADS) {
            if (!dragging) system.refresh()
            delay(VOLUME_REREAD_GAP_MS)
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .outputCard(false)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (level > 0f) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.6f),
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        ThinSlider(
            value = level,
            onValueChange = {
                dragging = true
                level = it
                system.set(it)
            },
            onValueChangeFinished = { dragging = false },
            idleHeight = if (com.darkvoidz.tunetable.ui.theme.SquareCorners.on) 3.dp else 6.dp,
            activeHeight = if (com.darkvoidz.tunetable.ui.theme.SquareCorners.on) 6.dp else 10.dp,
            modifier = Modifier.weight(1f),
            // Panorama: a thin white line, as its scrubber is.
            activeColor = if (com.darkvoidz.tunetable.ui.theme.SquareCorners.on) Color.White else Accent.Fill,
            inactiveColor = Color.White.copy(alpha = 0.18f),
        )
    }
}

private fun iconFor(device: AudioOutputDevice): ImageVector = when (device.kind) {
    AudioOutputKind.PHONE -> Icons.Rounded.PhoneAndroid
    AudioOutputKind.WIRED -> Icons.Rounded.Headphones
    AudioOutputKind.USB -> Icons.Rounded.Usb
    // The same reading the output pill draws — see AudioOutputDevice.form.
    AudioOutputKind.BLUETOOTH -> when (device.form) {
        BluetoothForm.BUDS -> Icons.Rounded.Earbuds
        BluetoothForm.HEADPHONES -> Icons.Rounded.Headphones
        BluetoothForm.SPEAKER -> Icons.Rounded.Speaker
        BluetoothForm.CAR -> Icons.Rounded.DirectionsCar
        BluetoothForm.UNKNOWN -> Icons.Rounded.Bluetooth
    }
    AudioOutputKind.HDMI -> Icons.Rounded.Tv
    AudioOutputKind.OTHER -> Icons.Rounded.Speaker
}

/** How many times the level is re-read after a route change, and how far apart. */
private const val VOLUME_REREADS = 4
private const val VOLUME_REREAD_GAP_MS = 250L

/**
 * A row's card: a faint wash of the accent's run over the drawer, a little
 * stronger with a thin accent outline for the output that is playing.
 */
private fun Modifier.outputCard(active: Boolean): Modifier {
    // Panorama: plain rows on the drawer, the playing one marked by the accent's bar.
    if (com.darkvoidz.tunetable.ui.theme.SquareCorners.on) {
        return if (active) accentSelectedBorder(ROW_SHAPE) else this
    }
    val wash = (if (active) 0.24f else 0.12f) * minOf(Accent.washScale, 1.6f)
    return this
        .background(Color.White.copy(alpha = 0.04f))
        .background(Brush.linearGradient(listOf(Accent.Start.copy(alpha = wash), Accent.End.copy(alpha = wash * 0.85f))))
        .then(if (active) Modifier.accentSelectedBorder(ROW_SHAPE) else Modifier)
}

/**
 * The PCs on this Wi-Fi with TuneTable open — TuneTable Connect. Picking one
 * moves the music there and the phone becomes the remote; picking an output
 * of this phone brings it back. The first time, the PC shows a four-digit
 * code and it is typed here, under its row.
 */
@Composable
private fun ConnectRows() {
    val devices by PlayerPlatform.host.connectDevices.collectAsStateWithLifecycle()
    if (!PlayerPlatform.host.connectSupported && devices.isEmpty()) return
    val scope = rememberCoroutineScope()
    var pairing by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var problem by remember { mutableStateOf<Pair<String, ConnectResult>?>(null) }
    // A device on another Connect version, whose row was tapped: the line saying what to update.
    var explained by remember { mutableStateOf<String?>(null) }

    fun pick(device: ConnectDeviceUi, code: String?) {
        if (busy != null) return
        busy = device.deviceId
        problem = null
        scope.launch {
            val result = PlayerPlatform.host.playOnConnectDevice(device.deviceId, code)
            busy = null
            when (result) {
                ConnectResult.DONE -> pairing = null
                ConnectResult.NEEDS_CODE -> pairing = device.deviceId
                else -> problem = device.deviceId to result
            }
        }
    }

    devices.forEach { device ->
        ConnectRow(
            device = device,
            busy = busy == device.deviceId,
            onClick = {
                when {
                    device.update != ConnectUpdate.NONE ->
                        explained = device.deviceId.takeIf { it != explained }
                    !device.active -> pick(device, code = null)
                }
            },
        )
        val trouble = problem?.takeIf { it.first == device.deviceId }?.second
        if (device.update != ConnectUpdate.NONE) {
            if (explained == device.deviceId) {
                Text(
                    text = stringResource(
                        if (device.update == ConnectUpdate.THEIRS) Res.string.connect_needs_update_note
                        else Res.string.connect_update_here_note,
                        device.name,
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
                )
            }
        } else if (pairing == device.deviceId) {
            ConnectCodeEntry(
                deviceName = device.name,
                busy = busy == device.deviceId,
                trouble = trouble,
                onCode = { code -> pick(device, code) },
            )
        } else if (trouble == ConnectResult.UNREACHABLE) {
            Text(
                text = stringResource(Res.string.connect_unreachable, device.name),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 2.dp),
            )
        }
    }
    if (PlayerPlatform.host.connectSupported) PairDevice(devices)
}

/**
 * "Pair a device": shows a code for another phone or PC to type, so it can pick
 * this one under Play on. Under it, this device's address, for a PC that can't
 * hear it on the network (one behind another router, say) but can reach it.
 * Closes by itself once the other device has paired.
 */
@Composable
private fun PairDevice(devices: List<ConnectDeviceUi>) {
    val haptics = rememberHaptics()
    var open by remember { mutableStateOf(false) }
    var round by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf<Pair<String, String>?>(null) }
    var remaining by remember { mutableIntStateOf(PAIR_CODE_SECONDS) }
    var pairedBefore by remember { mutableStateOf(emptySet<String>()) }
    DisposableEffect(open, round) {
        // Kept while the panel folds away, so it doesn't flash "Connect to Wi-Fi first".
        if (open) shown = PlayerPlatform.host.showConnectAddressCode()
        onDispose { if (open) PlayerPlatform.host.hideConnectAddressCode() }
    }
    LaunchedEffect(open, round) {
        remaining = PAIR_CODE_SECONDS
        if (!open) return@LaunchedEffect
        pairedBefore = devices.filter { it.paired }.map { it.deviceId }.toSet()
        while (remaining > 0) {
            delay(1_000)
            remaining--
        }
    }
    // The other device typed the code: a new paired one is listed above.
    LaunchedEffect(devices) {
        if (open && devices.any { it.paired && it.deviceId !in pairedBefore }) open = false
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .outputCard(false)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                haptics.play(Haptic.Select)
                open = !open
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(40.dp).clip(CircleShape).accentTile(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, tint = Accent.TileGlyph, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = stringResource(Res.string.connect_add_pc),
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(Res.string.connect_add_pc_subtitle),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        // Turns to point down as the panel opens, rather than swapping glyphs.
        val turn by androidx.compose.animation.core.animateFloatAsState(
            if (open) 90f else 0f,
            androidx.compose.animation.core.tween(PAIR_PANEL_MS),
            label = "pairArrow",
        )
        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = Color.White.copy(alpha = 0.55f),
            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = turn },
        )
    }
    // Unfolds under the row, and the sheet grows with it, instead of both jumping.
    androidx.compose.animation.AnimatedVisibility(
        visible = open,
        enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(PAIR_PANEL_MS)) +
            androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(PAIR_PANEL_MS)),
        exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(PAIR_PANEL_MS)) +
            androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(PAIR_PANEL_MS / 2)),
    ) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 14.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val pair = shown
        if (pair == null) {
            Text(stringResource(Res.string.connect_no_network), style = MaterialTheme.typography.labelMedium, color = Accent.Icon)
            return@Column
        }
        Text(
            text = stringResource(Res.string.connect_pair_show, PlayerPlatform.host.connectDeviceName),
            style = MaterialTheme.typography.bodyMedium,
            color = Color.White.copy(alpha = 0.8f),
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(14.dp))
        val expired = remaining <= 0
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.semantics(mergeDescendants = true) {},
        ) {
            pair.second.forEach { digit ->
                Box(
                    modifier = Modifier
                        .size(width = 56.dp, height = 70.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.Black.copy(alpha = 0.28f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = digit.toString(),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = if (expired) 0.3f else 1f),
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (!expired) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(Accent.Icon))
                Spacer(Modifier.width(8.dp))
            }
            Text(
                text = if (expired) {
                    stringResource(Res.string.connect_pair_ran_out)
                } else {
                    stringResource(Res.string.connect_pair_waiting, "%d:%02d".format(remaining / 60, remaining % 60))
                },
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.62f),
            )
        }
        Spacer(Modifier.height(14.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(ROW_SHAPE)
                .background(Color.Black.copy(alpha = 0.18f))
                .padding(horizontal = 12.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(Res.string.connect_not_listed),
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = Color.White.copy(alpha = 0.9f),
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(Res.string.connect_address_prompt),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.6f),
            )
            Spacer(Modifier.height(10.dp))
            AddressCodeCell(stringResource(Res.string.connect_address_label), pair.first, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { haptics.play(Haptic.Select); round++ },
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) { Text(stringResource(Res.string.connect_new_code)) }
            Button(
                onClick = { haptics.play(Haptic.Select); open = false },
                modifier = Modifier.weight(1f).height(44.dp),
                shape = RoundedCornerShape(50),
                colors = ButtonDefaults.buttonColors(containerColor = Accent.Icon, contentColor = Color(0xFF121016)),
            ) { Text(stringResource(Res.string.connect_done)) }
        }
    }
    }
}

/** How long a pairing code works, as [com.darkvoidz.tunetable.connect] shows it. */
private const val PAIR_CODE_SECONDS = 120

@Composable
private fun AddressCodeCell(label: String, value: String, modifier: Modifier) {
    Column(
        modifier
            .clip(ROW_SHAPE)
            .background(Color.Black.copy(alpha = 0.25f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.55f))
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
            color = Color.White,
            maxLines = 1,
        )
    }
}

@Composable
private fun ConnectRow(device: ConnectDeviceUi, busy: Boolean, onClick: () -> Unit) {
    val haptics = rememberHaptics()
    // On another Connect version: listed so it isn't a mystery, but dimmed, as it can't be picked.
    val outdated = device.update != ConnectUpdate.NONE
    val dim = if (outdated) 0.55f else 1f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .outputCard(device.active)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = !device.active && !busy,
            ) {
                haptics.play(Haptic.Select)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .graphicsLayer { alpha = dim }
                .size(40.dp)
                .clip(CircleShape)
                .accentTile(),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (device.isPhone) Icons.Rounded.PhoneAndroid else Icons.Rounded.Computer,
                contentDescription = null,
                tint = Accent.TileGlyph,
                modifier = Modifier.size(21.dp),
            )
        }
        Spacer(Modifier.width(13.dp))
        Column(Modifier.weight(1f).graphicsLayer { alpha = dim }) {
            Text(
                text = device.name,
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (device.active) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = Color.White.copy(alpha = if (device.active) 1f else 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = stringResource(if (device.isPhone) Res.string.connect_kind_phone else Res.string.connect_kind_pc) +
                    " · " + stringResource(
                        when {
                            device.update == ConnectUpdate.THEIRS -> Res.string.connect_needs_update
                            device.update == ConnectUpdate.OURS -> Res.string.connect_update_here
                            device.active -> Res.string.connect_pc_playing
                            device.paired -> Res.string.connect_pc_ready
                            else -> Res.string.connect_pc_pair
                        },
                    ),
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        when {
            busy -> CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                color = Accent.Icon,
                strokeWidth = 2.dp,
            )
            device.active -> Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = null,
                tint = Accent.Icon,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

/** Four digits, typed under the PC's row; the fourth sends them. */
@Composable
private fun ConnectCodeEntry(
    deviceName: String,
    busy: Boolean,
    trouble: ConnectResult?,
    onCode: (String) -> Unit,
) {
    var code by remember { mutableStateOf("") }
    // A wrong code is cleared for the next try.
    LaunchedEffect(trouble) { if (trouble == ConnectResult.WRONG_CODE) code = "" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .background(Color.White.copy(alpha = 0.05f))
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Text(
            text = stringResource(Res.string.connect_pair_prompt, deviceName),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.8f),
        )
        Spacer(Modifier.height(10.dp))
        BasicTextField(
            value = code,
            onValueChange = { text ->
                val digits = text.filter(Char::isDigit).take(4)
                code = digits
                if (digits.length == 4 && !busy) onCode(digits)
            },
            enabled = !busy,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { if (code.length == 4 && !busy) onCode(code) }),
            textStyle = MaterialTheme.typography.headlineSmall.copy(
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 12.sp,
                textAlign = TextAlign.Center,
            ),
            cursorBrush = SolidColor(Accent.Icon),
            modifier = Modifier
                .fillMaxWidth()
                .clip(ROW_SHAPE)
                .background(Color.Black.copy(alpha = 0.25f))
                .padding(vertical = 10.dp),
        )
        val message = when (trouble) {
            ConnectResult.WRONG_CODE -> stringResource(Res.string.connect_pair_wrong)
            ConnectResult.CODE_EXPIRED -> stringResource(Res.string.connect_pair_expired)
            ConnectResult.UNREACHABLE -> stringResource(Res.string.connect_unreachable, deviceName)
            else -> null
        }
        if (message != null) {
            Spacer(Modifier.height(8.dp))
            Text(message, style = MaterialTheme.typography.labelMedium, color = Accent.Icon)
        }
    }
}

/** How long the Pair a device panel takes to open or close. */
private const val PAIR_PANEL_MS = 260
