package com.darkvoidz.tunetable.desktop

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.darkvoidz.tunetable.connect.ConnectDeviceKind
import com.darkvoidz.tunetable.connect.ConnectUpdate
import com.darkvoidz.tunetable.ui.icons.TuneTableIcons

/** Connect's orange, as the phone's "playing elsewhere" accent. */
private val ConnectTint = Color(0xFFFF8A65)

/**
 * The top bar's device button: opens Play on. Labelled with the device's name
 * while the music is on one, so it's plain where it is playing.
 */
@Composable
internal fun DesktopConnectButton() {
    val open = { DesktopConnect.dialogOpen.value = true }
    val remote by DesktopConnect.remote.collectAsState()
    val peers by DesktopConnect.peers.collectAsState()
    val remoteName = remote?.let { id -> peers.firstOrNull { it.deviceId == id }?.name }
    if (remoteName != null) {
        Row(
            Modifier
                .clip(CircleShape)
                .background(ConnectTint.copy(alpha = 0.18f))
                .desktopRowClickable(onClick = open)
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(Icons.Rounded.PhoneAndroid, null, tint = ConnectTint, modifier = Modifier.size(16.dp))
            Text(remoteName, color = ConnectTint, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    } else {
        DesktopToolbarButton(onClick = open, size = 32.dp) {
            Icon(
                Icons.Rounded.Devices,
                DesktopStrings["d_connect_play_on", "Play on"],
                tint = DesktopChromeIcon,
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

/** Play on: this PC, and the phones on this Wi-Fi; and pairing a new one. */
@Composable
internal fun DesktopConnectDialog(onDismiss: () -> Unit) {
    val peers by DesktopConnect.peers.collectAsState()
    val remote by DesktopConnect.remote.collectAsState()
    val code by DesktopConnect.code.collectAsState()
    val error by DesktopConnect.error.collectAsState()
    DesktopDialogPanel(onDismiss = { DesktopConnect.hideCode(); onDismiss() }, maxWidth = 440) {
        Column(Modifier.padding(horizontal = panelInset(22.dp), vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(DesktopStrings["d_connect_play_on", "Play on"], style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                DesktopStrings["d_connect_subtitle", "Your phones on this Wi-Fi with TuneTable open."],
                color = DesktopSecondary,
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(Modifier.height(10.dp))
            DeviceRow(
                icon = Icons.Rounded.Computer,
                name = DesktopStrings["d_connect_this_pc", "This PC"],
                detail = DesktopConnect.thisDeviceName,
                chosen = remote == null,
            ) {
                DesktopConnect.playOn(null)
                onDismiss()
            }
            peers.forEach { peer ->
                val detail = when {
                    peer.update == ConnectUpdate.THEIRS ->
                        DesktopStrings["d_connect_needs_update", "Needs an update — it has an older TuneTable"]
                    peer.update == ConnectUpdate.OURS ->
                        DesktopStrings["d_connect_update_here", "Update TuneTable on this PC to connect"]
                    peer.deviceId == remote -> DesktopStrings["d_connect_playing", "Playing"]
                    !peer.nearby -> DesktopStrings["d_connect_away", "Not on this Wi-Fi"]
                    !peer.paired -> DesktopStrings["d_connect_not_paired", "Not paired — pair it from the phone"]
                    else -> DesktopStrings["d_connect_ready", "Ready"]
                }
                DeviceRow(
                    icon = peer.kind.icon(),
                    name = peer.name,
                    detail = detail,
                    chosen = peer.deviceId == remote,
                    enabled = peer.nearby && peer.paired && peer.update == ConnectUpdate.NONE,
                ) {
                    DesktopConnect.playOn(peer.deviceId)
                    onDismiss()
                }
            }
            error?.let { Text(it, color = ConnectTint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(12.dp))
            if (code != null) {
                Text(DesktopStrings["d_connect_code_title", "Pairing code"], fontWeight = FontWeight.Bold)
                Text(
                    code!!.chunked(1).joinToString(" "),
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 4.sp,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
                Text(
                    DesktopStrings[
                        "d_connect_code_hint",
                        "On your phone: player → audio output → this PC, then type this code. It works for two minutes.",
                    ],
                    color = DesktopSecondary,
                    style = MaterialTheme.typography.bodySmall,
                )
            } else {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .desktopRowClickable { DesktopConnect.showCode() }
                        .padding(horizontal = panelInset(12.dp), vertical = 10.dp),
                ) {
                    Text(DesktopStrings["d_connect_pair", "Pair a device…"], color = ConnectTint, fontWeight = FontWeight.SemiBold)
                }
            }
            AddByAddress()
        }
    }
}

@Composable
private fun DeviceRow(
    icon: ImageVector,
    name: String,
    detail: String,
    chosen: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .then(if (chosen) Modifier.background(ConnectTint.copy(alpha = 0.14f)) else Modifier)
            .then(if (enabled) Modifier.desktopRowClickable(onClick = onClick) else Modifier)
            .padding(horizontal = panelInset(12.dp), vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(if (chosen) ConnectTint else Color.White.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, null, tint = if (chosen) Color.Black else Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (enabled) Color.White else DesktopSecondary)
            Text(detail, color = DesktopSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (chosen) Icon(TuneTableIcons.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

/**
 * Along the foot of the window while the music is on a phone: where it is
 * playing, and what — the window's own controls steer it there meanwhile.
 */
@Composable
internal fun DesktopConnectBanner(modifier: Modifier = Modifier) {
    val remote by DesktopConnect.remote.collectAsState()
    val peers by DesktopConnect.peers.collectAsState()
    val state by DesktopConnect.remoteState.collectAsState()
    val id = remote ?: return
    val name = peers.firstOrNull { it.deviceId == id }?.name ?: DesktopStrings["d_connect_phone", "your phone"]
    val song = state?.song
    Row(
        modifier
            .fillMaxWidth()
            .background(ConnectTint.copy(alpha = 0.14f))
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(Icons.Rounded.PhoneAndroid, null, tint = ConnectTint, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            buildString {
                append(DesktopStrings["d_connect_playing_on", "Playing on"]).append(' ').append(name)
                if (song != null) append(" — ").append(song.title).append(" · ").append(song.artist)
            },
            color = ConnectTint,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun ConnectDeviceKind.icon(): ImageVector = when (this) {
    ConnectDeviceKind.PHONE -> Icons.Rounded.PhoneAndroid
    ConnectDeviceKind.DESKTOP -> Icons.Rounded.Computer
    ConnectDeviceKind.TV -> Icons.Rounded.Tv
}

/**
 * For a phone this PC can't hear on the network (another router, as on an
 * office network) but can reach: its address and the code it shows under
 * player → audio output → Connect a PC.
 */
@Composable
private fun AddByAddress() {
    var open by remember { mutableStateOf(false) }
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    Box(
        Modifier
            .clip(RoundedCornerShape(10.dp))
            .desktopRowClickable { open = !open }
            .padding(horizontal = panelInset(12.dp), vertical = 10.dp),
    ) {
        Text(DesktopStrings["d_connect_by_address", "Connect by address…"], color = ConnectTint, fontWeight = FontWeight.SemiBold)
    }
    if (!open) return
    Column(Modifier.fillMaxWidth().padding(horizontal = panelInset(12.dp))) {
        Text(
            DesktopStrings[
                "d_connect_by_address_hint",
                "If your phone isn't listed: on the phone, open the player → audio output → Pair a device, and type what it shows under “Not listed on the other device?”.",
            ],
            color = DesktopSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            AddressField(address, { address = it.filter { c -> c.isDigit() || c == '.' }.take(15) }, "192.168.1.20", Modifier.weight(1.6f))
            AddressField(code, { code = it.filter(Char::isDigit).take(4) }, "0000", Modifier.weight(1f))
            Box(
                Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (busy) ConnectTint.copy(alpha = 0.4f) else ConnectTint)
                    .desktopRowClickable {
                        if (busy) return@desktopRowClickable
                        busy = true
                        message = null
                        scope.launch {
                            message = DesktopConnect.addByAddress(address, code)
                            busy = false
                            if (message == null) {
                                open = false
                                code = ""
                            }
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                Text(DesktopStrings["d_connect_connect", "Connect"], color = Color.Black, fontWeight = FontWeight.SemiBold)
            }
        }
        message?.let { Text(it, color = ConnectTint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)) }
    }
}

@Composable
private fun AddressField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 10.dp, vertical = 9.dp),
    ) {
        if (value.isEmpty()) Text(hint, color = DesktopSecondary.copy(alpha = 0.6f))
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
            cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
