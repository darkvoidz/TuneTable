package com.darkvoidz.tunetable.desktop

import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.model.BrowseType
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.LibraryPage
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.model.Song
import com.darkvoidz.tunetable.data.spotify.SPOTIFY_PAGE_PREFIX
import com.darkvoidz.tunetable.data.spotify.SpotifyImporter
import com.darkvoidz.tunetable.data.spotify.SpotifyLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * The signed-in Spotify account's playlists, in the desktop's Library as the phone has them: on the
 * Playlists shelf, each opening as a page whose songs are matched to YouTube Music as it loads.
 * Signed in through Settings → Account and integrations → Spotify, the same sp_dc cookie Spotify
 * Canvas reads with.
 */
internal object DesktopSpotifyLibrary {
    /** Hands the shared Spotify client the desktop's tokens. Called once, at start. */
    fun install() {
        SpotifyLibrary.auth = SpotifyLibrary.Auth {
            withContext(Dispatchers.IO) {
                DesktopSpotifyToken.accessToken()?.let { SpotifyLibrary.Tokens(it, DesktopSpotifyToken.clientToken()) }
            }
        }
    }

    fun isSpotifyPage(browseId: String): Boolean = browseId.startsWith(SPOTIFY_PAGE_PREFIX)

    /** The account's playlists as shelf items, Liked Songs first; none when signed out or on failure. */
    suspend fun playlistItems(): List<ShelfItem> {
        if (DesktopSpotifyToken.cookie().isBlank()) return emptyList()
        val playlists = runCatching { SpotifyLibrary.playlists() }
            .onFailure { DesktopTrackLog.log("spotify: playlists failed: ${it.message}") }
            .getOrNull().orEmpty()
        return playlists.map { playlist ->
            ShelfItem(
                title = playlist.name,
                subtitle = listOfNotNull("Spotify", playlist.owner).joinToString(" • "),
                thumbnailUrl = playlist.imageUrl,
                videoId = null,
                browseId = SPOTIFY_PAGE_PREFIX + playlist.id,
            )
        }
    }

    /** [page] with [spotify] at the end of its Playlists shelf, making the shelf if it has none. */
    fun LibraryPage.withSpotify(spotify: List<ShelfItem>): LibraryPage {
        if (spotify.isEmpty()) return this
        val withoutOld = shelves.map { shelf ->
            if (shelf.title == YtMusicRepository.PLAYLISTS_SHELF) {
                shelf.copy(items = shelf.items.filterNot { isSpotifyPage(it.browseId.orEmpty()) })
            } else {
                shelf
            }
        }
        val at = withoutOld.indexOfFirst { it.title == YtMusicRepository.PLAYLISTS_SHELF }
        return copy(
            shelves = if (at >= 0) {
                withoutOld.toMutableList().also { it[at] = it[at].copy(items = it[at].items + spotify) }
            } else {
                withoutOld + HomeShelf(title = YtMusicRepository.PLAYLISTS_SHELF, items = spotify)
            },
        )
    }

    /**
     * Loads [pending], a Spotify playlist page: its tracks from Spotify, then each matched to
     * YouTube Music a few at a time. [publish] gets the page each time more of it is known, the
     * matched songs in the playlist's order; a track with no match is left out. [isOpen] says
     * whether the page is still the one on screen, so a page left behind stops matching.
     */
    suspend fun load(
        pending: DesktopCollection,
        isOpen: () -> Boolean,
        publish: (DesktopCollection) -> Unit,
        fail: (String) -> Unit,
    ) {
        val playlistId = pending.browseId.removePrefix(SPOTIFY_PAGE_PREFIX)
        val tracks = runCatching { SpotifyLibrary.tracks(playlistId) }.getOrElse {
            fail("Could not open ${pending.title.ifBlank { "this playlist" }} from Spotify")
            return
        }
        if (tracks.isEmpty()) {
            fail("${pending.title.ifBlank { "This playlist" }} has no songs")
            return
        }
        val cover = if (playlistId == SpotifyLibrary.LIKED_ID) null else runCatching { SpotifyLibrary.cover(playlistId) }.getOrNull()
        var page = pending.copy(
            thumbnailUrl = cover ?: pending.thumbnailUrl,
            type = BrowseType.PLAYLIST,
            songs = emptyList(),
            loading = false,
        )
        publish(page)
        val found = arrayOfNulls<Song>(tracks.size)
        val gate = Semaphore(MATCH_PARALLELISM)
        val lock = Any()
        coroutineScope {
            tracks.forEachIndexed { index, track ->
                launch(Dispatchers.IO) {
                    gate.withPermit {
                        if (!isOpen()) return@withPermit
                        val match = runCatching { SpotifyImporter.matchTrack(track) }.getOrNull() ?: return@withPermit
                        val songs = synchronized(lock) {
                            found[index] = match.copy(thumbnailUrl = match.thumbnailUrl ?: track.imageUrl)
                            found.filterNotNull()
                        }
                        withContext(Dispatchers.Main) {
                            if (isOpen()) {
                                page = page.copy(songs = songs)
                                publish(page)
                            }
                        }
                    }
                }
            }
        }
    }

    /** Songs looked up on YouTube Music at once, as the phone does. */
    private const val MATCH_PARALLELISM = 4
}
