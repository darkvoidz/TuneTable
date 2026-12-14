package com.darkvoidz.tunetable.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.sharedui.resources.*
import com.darkvoidz.tunetable.ui.haptics.Haptic
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.haptics.rememberHaptics
import org.jetbrains.compose.resources.stringResource

/**
 * On the device another one sent its music to: "Playing from <name> · One shared queue",
 * with Send back. Nothing while the music here is this device's own.
 *
 * [shape] and [square] let Panorama draw it with square corners and an outlined button.
 */
@Composable
fun ConnectPlayingFromBar(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    square: Boolean = false,
) {
    val from by PlayerPlatform.host.connectPlayingFrom.collectAsStateWithLifecycle()
    val haptics = rememberHaptics()
    // The last one, so the bar can fade out still saying who it was.
    val shown = remember { arrayOfNulls<ConnectDeviceUi>(1) }
    from?.let { shown[0] = it }
    AnimatedVisibility(
        visible = from != null,
        enter = fadeIn() + slideInVertically { -it / 2 },
        exit = fadeOut() + slideOutVertically { -it / 2 },
        modifier = modifier,
    ) {
        val device = shown[0] ?: return@AnimatedVisibility
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xE6201E28))
                .padding(start = 14.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (device.isPhone) Icons.Rounded.PhoneAndroid else Icons.Rounded.Computer,
                contentDescription = null,
                tint = Accent.Icon,
                modifier = Modifier.size(22.dp),
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    text = stringResource(Res.string.connect_playing_from, device.name),
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = stringResource(Res.string.connect_shared_queue),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.62f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = {
                    haptics.play(Haptic.Select)
                    PlayerPlatform.host.connectSendBack()
                },
                modifier = Modifier.height(36.dp),
                shape = if (square) RoundedCornerShape(2.dp) else RoundedCornerShape(50),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.3f)),
                contentPadding = PaddingValues(horizontal = 14.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
            ) {
                Text(
                    text = stringResource(Res.string.connect_send_back).let { if (square) it.lowercase() else it },
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}
