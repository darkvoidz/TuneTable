package com.darkvoidz.tunetable.ui.screens

import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.stats.ListeningStats
import com.darkvoidz.tunetable.data.stats.ReplayPeriod
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Where Crate digging's records come from — the chips along its top. */
enum class CrateSource { FOR_YOU, NEW_RELEASES, LIBRARY, ARTISTS, MIXED }

/**
 * Fills the crate from each [CrateSource]. [CrateSource.FOR_YOU] is Home's own
 * feed and is handed in; the others are fetched here, a crate's worth at a
 * time, and each fetch comes back in a fresh order — which is what ↻ is for.
 */
internal object CrateSources {
    private const val CRATE_SIZE = 40

    suspend fun load(source: CrateSource, forYou: List<ShelfItem>): List<ShelfItem> = when (source) {
        CrateSource.FOR_YOU -> forYou
        CrateSource.NEW_RELEASES -> newReleases()
        CrateSource.LIBRARY -> library()
        CrateSource.ARTISTS -> yourArtists()
        CrateSource.MIXED -> coroutineScope {
            val parts = listOf(
                async { forYou.shuffled() },
                async { newReleases() },
                async { library() },
                async { yourArtists() },
            ).awaitAll()
            interleave(parts)
        }
    }

    /** YouTube Music's new albums and singles. */
    private suspend fun newReleases(): List<ShelfItem> =
        YtMusicRepository.homeSupplement("FEmusic_new_releases").getOrNull().orEmpty()
            .albums().shuffled().take(CRATE_SIZE)

    /** The albums and playlists saved to the library, in a fresh order. */
    private suspend fun library(): List<ShelfItem> =
        YtMusicRepository.library().getOrNull()?.shelves.orEmpty()
            .albums().shuffled().take(CRATE_SIZE)

    /**
     * Albums by the artists played most, all time: a few from each of the
     * top artists, taken in turn so no one artist fills the crate.
     */
    private suspend fun yourArtists(): List<ShelfItem> = coroutineScope {
        val artists = runCatching { ListeningStats.summary(ReplayPeriod.ALL_TIME).artists }
            .getOrDefault(emptyList())
            .mapNotNull { it.browseId?.takeIf { id -> id.startsWith("UC") } }
            .take(8)
        val perArtist = artists.map { id ->
            async {
                YtMusicRepository.artistPage(id).getOrNull()?.sections.orEmpty().albums().shuffled().take(6)
            }
        }.awaitAll()
        interleave(perArtist)
    }

    /** The releases on some shelves: albums, singles and playlists, each once. */
    private fun List<HomeShelf>.albums(): List<ShelfItem> =
        flatMap { it.items }
            .filter { it.browseId != null && it.videoId == null && !it.isVideo && !it.browseId!!.startsWith("UC") }
            .distinctBy { it.browseId }

    /** One from each list in turn, each release once, a crate's worth. */
    private fun interleave(parts: List<List<ShelfItem>>): List<ShelfItem> {
        val out = LinkedHashMap<String, ShelfItem>()
        var i = 0
        while (out.size < CRATE_SIZE && parts.any { i < it.size }) {
            for (p in parts) p.getOrNull(i)?.let { item -> item.browseId?.let { out.putIfAbsent(it, item) } }
            i++
        }
        return out.values.take(CRATE_SIZE)
    }
}
