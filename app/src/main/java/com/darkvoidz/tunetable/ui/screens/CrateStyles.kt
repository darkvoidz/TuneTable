package com.darkvoidz.tunetable.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.settings.VinylSettings
import com.darkvoidz.tunetable.data.settings.VinylPreset
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.darkvoidz.tunetable.ui.theme.Accent

/** Room the source bar takes at the top of the crate. */
internal val CRATE_PICKER_HEIGHT = 52.dp

/** What each [CrateSource] chip says. */
internal val CrateSource.label: Int
    get() = when (this) {
        CrateSource.FOR_YOU -> R.string.crate_source_for_you
        CrateSource.VINYL -> R.string.crate_source_vinyl
        CrateSource.NEW_RELEASES -> R.string.crate_source_new
        CrateSource.LIBRARY -> R.string.crate_source_library
        CrateSource.ARTISTS -> R.string.crate_source_artists
        CrateSource.MIXED -> R.string.crate_source_mixed
    }

/**
 * The top of the crate: which records to dig through, as chips that scroll
 * sideways, then ↻ for a fresh crate from the same place.
 */
@Composable
internal fun CrateSourceBar(
    source: CrateSource,
    onSource: (CrateSource) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    /** Landscape: a shorter row, to leave room beside the crate. */
    compact: Boolean = false,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(if (compact) 44.dp else CRATE_PICKER_HEIGHT)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CrateSource.entries.forEach { s ->
                val on = s == source
                Box(
                    Modifier
                        .height(if (compact) 30.dp else 34.dp)
                        .clip(CircleShape)
                        .then(
                            when {
                                !on -> Modifier.background(MaterialTheme.colorScheme.surfaceVariant)
                                Accent.outlined -> Modifier.border(1.5.dp, Accent.Icon, CircleShape)
                                else -> Modifier.background(Accent.fillBrush)
                            },
                        )
                        .clickable { onSource(s) }
                        .padding(horizontal = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(s.label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) Accent.OnFill else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
        // Its right edge in line with the profile picture above it.
        CrateRoundButton(Icons.Rounded.Refresh, stringResource(R.string.crate_refresh), onRefresh, if (compact) 34.dp else 38.dp)
    }
}

@Composable
private fun CrateRoundButton(icon: ImageVector, label: String, onClick: () -> Unit, size: androidx.compose.ui.unit.Dp = 38.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
}

/** Room the Sound row takes under the chips while "Made for vinyl" is picked. */
internal val CRATE_SOUND_ROW_HEIGHT = 40.dp

/**
 * "Made for vinyl"'s Sound row: the Vinyl Sound presets, right here. Picking
 * one turns it on — and the crate refills to suit it.
 */
@Composable
internal fun CrateSoundRow(modifier: Modifier = Modifier, compact: Boolean = false) {
    val current by VinylSettings.preset.collectAsState()
    Row(
        modifier
            .fillMaxWidth()
            .height(if (compact) 34.dp else CRATE_SOUND_ROW_HEIGHT)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.crate_sound).uppercase(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(end = 4.dp),
        )
        listOf(
            VinylPreset.OFF to R.string.vinyl_off,
            VinylPreset.LIGHT to R.string.vinyl_light,
            VinylPreset.CLASSIC to R.string.vinyl_classic,
            VinylPreset.WORN to R.string.vinyl_worn,
            VinylPreset.LOFI to R.string.vinyl_lofi,
            VinylPreset.SLOWED to R.string.vinyl_slowed_short,
        ).forEach { (p, label) ->
            val on = p == current
            Box(
                Modifier
                    .height(28.dp)
                    .clip(CircleShape)
                    .then(
                        if (on) {
                            Modifier.background(Accent.Fill.copy(alpha = 0.18f)).border(1.dp, Accent.Icon, CircleShape)
                        } else {
                            Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                        },
                    )
                    .clickable {
                        when {
                            p == VinylPreset.OFF -> VinylSettings.turnOff()
                            !on -> VinylSettings.choose(p)
                        }
                    }
                    .padding(horizontal = 11.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                    color = if (on) Accent.Icon else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}
