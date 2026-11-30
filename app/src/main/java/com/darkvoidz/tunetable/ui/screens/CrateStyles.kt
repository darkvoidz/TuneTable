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
import androidx.compose.material.icons.rounded.Shuffle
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
 * sideways, then ↻ for a fresh crate from the same place and ⤨ to shuffle.
 */
@Composable
internal fun CrateSourceBar(
    source: CrateSource,
    onSource: (CrateSource) -> Unit,
    onRefresh: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(CRATE_PICKER_HEIGHT)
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
                        .height(34.dp)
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
        CrateRoundButton(Icons.Rounded.Refresh, stringResource(R.string.crate_refresh), onRefresh)
        Box(Modifier.size(8.dp))
        CrateRoundButton(Icons.Rounded.Shuffle, stringResource(R.string.crate_shuffle), onShuffle)
    }
}

@Composable
private fun CrateRoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(20.dp))
    }
}
