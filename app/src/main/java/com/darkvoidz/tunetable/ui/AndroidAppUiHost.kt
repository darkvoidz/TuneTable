package com.darkvoidz.tunetable.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.darkvoidz.tunetable.data.AppleCatalogue
import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.canvas.AppleArtistArtRepository
import com.darkvoidz.tunetable.data.canvas.CanvasArtwork
import com.darkvoidz.tunetable.data.canvas.CanvasRepository
import com.darkvoidz.tunetable.data.settings.AppSettings
import com.darkvoidz.tunetable.download.Downloads

/** The shared pages' settings and downloads, answered from the phone's own stores. */
object AndroidAppUiHost : AppUiHost {
    override val swipeToPlayNext = AppSettings.swipeToPlayNext
    override val pinnedPlaylists = AppSettings.pinnedPlaylists
    override val librarySort = AppSettings.librarySort
    override val libraryViewType = AppSettings.libraryViewType
    override fun setLibraryViewType(value: com.darkvoidz.tunetable.data.settings.LibraryViewType) =
        AppSettings.setLibraryViewType(value)
    override fun setLibrarySort(value: com.darkvoidz.tunetable.data.settings.LibrarySort) =
        AppSettings.setLibrarySort(value)

    @Composable
    override fun downloadedIds(): Set<String> {
        val saved by Downloads.saved.collectAsStateWithLifecycle()
        return saved.keys
    }

    override suspend fun releaseMotion(album: String, artist: String): CanvasArtwork? {
        if (!AppSettings.animatedCanvas.value || album.isBlank() || artist.isBlank()) return null
        return CanvasRepository.canvasForAlbum(album, artist)
    }

    /**
     * The clip the artist page plays, off the same proven Apple lookup — so
     * opening the artist from the card costs nothing more, and a card never
     * moves with somebody else's face. The YouTube page it is proved against is
     * fetched only when that lookup hasn't settled already.
     */
    override suspend fun artistMotion(browseId: String, artistName: String): CanvasArtwork? {
        if (!AppSettings.animatedCanvas.value) return null
        val art = AppleArtistArtRepository.artFor(browseId, artistName) {
            YtMusicRepository.artistLanding(browseId).getOrNull()?.let(AppleCatalogue::titlesOf).orEmpty()
        }
        return art?.videoUrl?.let { CanvasArtwork(url = it) }
    }
}
