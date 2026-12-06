package com.darkvoidz.tunetable.ui.replay.year

import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/**
 * The year story and its share sheet, as the app mounts them over everything.
 *
 * A function of its own rather than more of the app's body, which is already
 * as large as one JVM method is allowed to be. Back unwinds them in the order
 * they opened: the share sheet first, then the story.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayYearHost(
    year: ReplayYear?,
    open: Boolean,
    onClose: () -> Unit,
    /**
     * Saves the year's top songs as a playlist and reports back with its id
     * and title, or a null id when it failed. Null leaves the button out.
     */
    onSave: ((ReplayYear, (String?, String) -> Unit) -> Unit)? = null,
    /** Opens the saved playlist, by id and title. */
    onOpenPlaylist: (String, String) -> Unit = { _, _ -> },
) {
    var sharing by rememberSaveable { mutableStateOf<YearSlide?>(null) }
    year ?: return
    // Kept for as long as the app runs on this year, so the story opened again
    // still shows it saved rather than offering to save it twice.
    var save by remember(year.year) { mutableStateOf<YearSave>(YearSave.Idle) }
    var savedId by remember(year.year) { mutableStateOf<String?>(null) }

    BackHandler(enabled = open && sharing == null, onBack = onClose)
    BackHandler(enabled = sharing != null) { sharing = null }

    if (open) {
        ReplayYearStories(
            year = year,
            onClose = onClose,
            onShare = { slide -> sharing = slide },
            paused = sharing != null,
            onSave = onSave?.let { saveYear ->
                {
                    save = YearSave.Saving
                    saveYear(year) { id, title ->
                        savedId = id
                        save = if (id != null) YearSave.Saved(title) else YearSave.Failed
                    }
                }
            },
            save = save,
            onOpenSaved = {
                val id = savedId
                val s = save
                if (id != null && s is YearSave.Saved) {
                    onClose()
                    onOpenPlaylist(id, s.title)
                }
            },
        )
    }
    // Its own sheet: a card of the year story is shared as that card, as it
    // stood when it finished, not as one of the ordinary Replay's posters.
    sharing?.let { slide ->
        ModalBottomSheet(
            onDismissRequest = { sharing = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            ReplayYearShareSheet(year = year, slide = slide, onDismiss = { sharing = null })
        }
    }
}
