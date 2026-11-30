package com.darkvoidz.tunetable.ui.screens

import com.darkvoidz.tunetable.ui.player.ThinSlider
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.settings.VinylAmounts
import com.darkvoidz.tunetable.data.settings.VinylPreset
import com.darkvoidz.tunetable.data.settings.VinylSettings
import com.darkvoidz.tunetable.ui.components.IosSwitch
import com.darkvoidz.tunetable.ui.theme.Accent
import com.darkvoidz.tunetable.ui.theme.accentFill
import kotlin.math.roundToInt

/** Settings → Vinyl sound: the effect's switch, its presets (Lo-fi among them) and every amount. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun VinylSoundPage(contentPadding: PaddingValues) {
    val preset by VinylSettings.preset.collectAsStateWithLifecycle()
    val amounts by VinylSettings.amounts.collectAsStateWithLifecycle()
    val on = preset != VinylPreset.OFF
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides MaterialTheme.colorScheme.onBackground,
    ) {
    LazyColumn(contentPadding = contentPadding) {
        item {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { VinylSettings.choose(if (on) VinylPreset.OFF else VinylPreset.CLASSIC) }
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.vinyl_sound_switch), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        stringResource(R.string.vinyl_sound_switch_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IosSwitch(checked = on, onCheckedChange = { VinylSettings.choose(if (it) VinylPreset.CLASSIC else VinylPreset.OFF) })
            }
        }
        item {
            Text(
                stringResource(R.string.vinyl_preset).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                letterSpacing = 1.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 8.dp),
            )
            FlowRow(
                Modifier.padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(
                    VinylPreset.OFF to R.string.vinyl_off,
                    VinylPreset.LIGHT to R.string.vinyl_light,
                    VinylPreset.CLASSIC to R.string.vinyl_classic,
                    VinylPreset.WORN to R.string.vinyl_worn,
                    VinylPreset.LOFI to R.string.vinyl_lofi,
                    VinylPreset.SLOWED to R.string.vinyl_slowed,
                    VinylPreset.CUSTOM to R.string.vinyl_custom,
                ).forEach { (p, label) ->
                    val selected = p == preset
                    val ink = if (selected) Accent.OnFill else MaterialTheme.colorScheme.onSurface
                    // Each with the ☕ sheet's own glyph, so the two pages match.
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .then(
                                if (selected) Modifier.accentFill(CircleShape)
                                else Modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                            )
                            .clickable { VinylSettings.choose(p) }
                            .padding(start = 12.dp, end = 16.dp, top = 9.dp, bottom = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(presetIcon(p), contentDescription = null, tint = ink, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(label), fontWeight = FontWeight.Bold, color = ink)
                    }
                }
            }
        }
        item {
            Group(header = stringResource(R.string.vinyl_lofi_group)) {
                AmountSlider(
                    label = stringResource(R.string.vinyl_speed),
                    hint = stringResource(R.string.vinyl_speed_hint),
                    value = (amounts.speed - 0.7f) / 0.5f,
                    shown = "%.2f×".format(amounts.speed),
                ) { v -> VinylSettings.adjust { it.copy(speed = 0.7f + v * 0.5f) } }
                Amount(R.string.vinyl_muffle, R.string.vinyl_muffle_hint, amounts.muffle) { a, v -> a.copy(muffle = v) }
                Amount(R.string.vinyl_echo, R.string.vinyl_echo_hint, amounts.echo) { a, v -> a.copy(echo = v) }
                Amount(R.string.vinyl_grit, R.string.vinyl_grit_hint, amounts.grit) { a, v -> a.copy(grit = v) }
            }
        }
        item {
            Group(header = stringResource(R.string.vinyl_record_group)) {
                Amount(R.string.vinyl_crackle, R.string.vinyl_crackle_hint, amounts.crackle) { a, v -> a.copy(crackle = v) }
                Amount(R.string.vinyl_warmth, R.string.vinyl_warmth_hint, amounts.warmth) { a, v -> a.copy(warmth = v) }
                Amount(R.string.vinyl_wobble, R.string.vinyl_wobble_hint, amounts.wobble) { a, v -> a.copy(wobble = v) }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
}

@Composable
private fun Group(header: String, content: @Composable () -> Unit) {
    Text(
        header.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        letterSpacing = 1.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 20.dp, top = 18.dp, bottom = 8.dp),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(vertical = 6.dp),
    ) { content() }
}

@Composable
private fun Amount(label: Int, hint: Int, value: Float, change: (VinylAmounts, Float) -> VinylAmounts) {
    AmountSlider(
        label = stringResource(label),
        hint = stringResource(hint),
        value = value,
        shown = "${(value * 100).roundToInt()}%",
    ) { v -> VinylSettings.adjust { change(it, v) } }
}

@Composable
private fun AmountSlider(label: String, hint: String, value: Float, shown: String, onChange: (Float) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurface)
            Text(shown, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        // The app's own slim slider, as the player's scrubber is.
        ThinSlider(
            value = value.coerceIn(0f, 1f),
            onValueChange = onChange,
            activeColor = Accent.Fill,
            inactiveColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.15f),
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        )
        Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
