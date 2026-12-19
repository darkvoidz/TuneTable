package com.darkvoidz.tunetable.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.R
import com.darkvoidz.tunetable.data.ai.AiMusic
import com.darkvoidz.tunetable.data.settings.AppSettings
import com.darkvoidz.tunetable.ui.components.IosSwitch
import com.darkvoidz.tunetable.ui.icons.SfIcons
import java.text.DateFormat
import java.text.NumberFormat
import java.util.Date

/**
 * Settings › Content preferences › Hide AI-generated music, and, while it is
 * on, how AI music is spotted and what the listener has corrected by hand.
 * One settings entry drawing its own sub-rows, so the group around it needs
 * no extra state. See [AiMusic].
 */
@Composable
internal fun AiMusicSettings() {
    val enabled by AiMusic.enabled.collectAsStateWithLifecycle()
    Column {
        SettingsRow(
            icon = SfIcons.AutoAwesome,
            title = stringResource(R.string.ai_hide_music),
            subtitle = stringResource(R.string.ai_hide_music_subtitle),
            trailing = { IosSwitch(checked = enabled, onCheckedChange = AppSettings::setHideAiMusic) },
            onClick = { AppSettings.setHideAiMusic(!enabled) },
        )
        if (enabled) AiMusicDetails()
    }
}

@Composable
private fun AiMusicDetails() {
    val useList by AiMusic.useList.collectAsStateWithLifecycle()
    val useLabel by AiMusic.useYouTubeLabel.collectAsStateWithLifecycle()
    val hideOwn by AiMusic.hideInOwnMusic.collectAsStateWithLifecycle()
    val listSize by AiMusic.listSize.collectAsStateWithLifecycle()
    val updatedAt by AiMusic.listUpdatedAt.collectAsStateWithLifecycle()
    val kept by AiMusic.keptArtists.collectAsStateWithLifecycle()
    val marked by AiMusic.markedArtists.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    var clearing by remember { mutableStateOf<Boolean?>(null) }

    RowDivider()
    SettingsRow(
        icon = SfIcons.Groups,
        title = stringResource(R.string.ai_use_list),
        subtitle = if (listSize > 0 && updatedAt > 0) {
            stringResource(
                R.string.ai_use_list_subtitle,
                NumberFormat.getIntegerInstance().format(listSize),
                DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(updatedAt)),
            )
        } else {
            stringResource(R.string.ai_use_list_not_yet)
        },
        trailing = { IosSwitch(checked = useList, onCheckedChange = AppSettings::setAiUseList) },
        onClick = { AppSettings.setAiUseList(!useList) },
    )
    RowDivider()
    SettingsRow(
        icon = SfIcons.LocalOffer,
        title = stringResource(R.string.ai_use_label),
        subtitle = stringResource(R.string.ai_use_label_subtitle),
        trailing = { IosSwitch(checked = useLabel, onCheckedChange = AppSettings::setAiUseYouTubeLabel) },
        onClick = { AppSettings.setAiUseYouTubeLabel(!useLabel) },
    )
    RowDivider()
    SettingsRow(
        icon = SfIcons.VisibilityOff,
        title = stringResource(R.string.ai_hide_own),
        subtitle = stringResource(R.string.ai_hide_own_subtitle),
        trailing = { IosSwitch(checked = hideOwn, onCheckedChange = AppSettings::setAiHideInOwnMusic) },
        onClick = { AppSettings.setAiHideInOwnMusic(!hideOwn) },
    )
    val keptCount = kept.count { it.startsWith("name:") }
    val markedCount = marked.count { it.startsWith("name:") }
    if (keptCount > 0) {
        RowDivider()
        SettingsRow(
            icon = SfIcons.Check,
            title = stringResource(R.string.ai_kept_artists),
            subtitle = pluralStringResource(R.plurals.ai_artists_count, keptCount, keptCount),
            onClick = { clearing = true },
        )
    }
    if (markedCount > 0) {
        RowDivider()
        SettingsRow(
            icon = SfIcons.VisibilityOff,
            title = stringResource(R.string.ai_marked_artists),
            subtitle = pluralStringResource(R.plurals.ai_artists_count, markedCount, markedCount),
            onClick = { clearing = false },
        )
    }
    RowDivider()
    SettingsRow(
        icon = SfIcons.Info,
        title = stringResource(R.string.ai_about_list),
        subtitle = stringResource(R.string.ai_about_list_subtitle),
        onClick = { uriHandler.openUri(AiMusic.SOURCE_URL) },
    )

    clearing?.let { keptList ->
        AlertDialog(
            onDismissRequest = { clearing = null },
            title = {
                Text(stringResource(if (keptList) R.string.ai_kept_artists else R.string.ai_marked_artists))
            },
            text = {
                Text(stringResource(if (keptList) R.string.ai_clear_kept_warning else R.string.ai_clear_marked_warning))
            },
            confirmButton = {
                TextButton(onClick = {
                    AppSettings.clearAiArtists(kept = keptList)
                    clearing = null
                }) { Text(stringResource(R.string.clear)) }
            },
            dismissButton = {
                TextButton(onClick = { clearing = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
