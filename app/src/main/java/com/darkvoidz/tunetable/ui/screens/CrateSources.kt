package com.darkvoidz.tunetable.ui.screens

import com.darkvoidz.tunetable.data.ai.AiMusic
import com.darkvoidz.tunetable.data.YtMusicRepository
import com.darkvoidz.tunetable.data.model.HomeShelf
import com.darkvoidz.tunetable.data.model.SearchFilter
import com.darkvoidz.tunetable.data.model.SearchResult
import com.darkvoidz.tunetable.data.model.ShelfItem
import com.darkvoidz.tunetable.data.settings.VinylPreset
import com.darkvoidz.tunetable.data.settings.VinylSettings
import com.darkvoidz.tunetable.data.stats.ListeningStats
import com.darkvoidz.tunetable.data.stats.ReplayPeriod
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Where Crate digging's records come from — the chips along its top. */
enum class CrateSource { FOR_YOU, VINYL, NEW_RELEASES, LIBRARY, ARTISTS, MIXED }

/**
 * Fills the crate from each [CrateSource]. [CrateSource.FOR_YOU] is Home's own
 * feed and is handed in; the others are fetched here, a crate's worth at a
 * time, and each fetch comes back in a fresh order — which is what ↻ is for.
 */
internal object CrateSources {
    private const val CRATE_SIZE = 40

    /**
     * The crate for [source]. Hide AI music applies as it does on Home: your
     * own saved albums keep theirs unless Hide in your own music is on too.
     */
    suspend fun load(source: CrateSource, forYou: List<ShelfItem>): List<ShelfItem> =
        loadAll(source, forYou).filterNot { item ->
            (source != CrateSource.LIBRARY || AiMusic.hideInOwnMusic.value) && AiMusic.isAi(item)
        }

    private suspend fun loadAll(source: CrateSource, forYou: List<ShelfItem>): List<ShelfItem> = when (source) {
        CrateSource.FOR_YOU -> forYou
        CrateSource.VINYL -> madeForVinyl(VinylSettings.preset.value)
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

    /** Which kind of "Made for vinyl" crate [preset] gets: presets that get the same records share one. */
    fun vinylMood(preset: VinylPreset): Int = when (preset) {
        VinylPreset.LOFI -> 1
        VinylPreset.SLOWED -> 2
        VinylPreset.OFF -> 3
        else -> 0
    }

    /**
     * Records that suit the Vinyl Sound in use: jazz, soul and old rock for a
     * record's crackle; lo-fi beats for Lo-fi; dreamy slowed songs for
     * Slowed; a bit of everything when it is off. A few searches, each a
     * different corner, taken in turn.
     */
    private suspend fun madeForVinyl(preset: VinylPreset): List<ShelfItem> = coroutineScope {
        val record = listOf(
            "classic jazz albums" to SearchFilter.ALBUMS,
            "soul classics" to SearchFilter.ALBUMS,
            "70s rock albums" to SearchFilter.ALBUMS,
            "blues classics" to SearchFilter.ALBUMS,
            "motown classics" to SearchFilter.ALBUMS,
            "bossa nova" to SearchFilter.ALBUMS,
            "60s pop classics" to SearchFilter.ALBUMS,
            "funk classics" to SearchFilter.ALBUMS,
        )
        val lofi = listOf(
            "lofi hip hop" to SearchFilter.PLAYLISTS,
            "chillhop" to SearchFilter.ALBUMS,
            "jazzhop" to SearchFilter.PLAYLISTS,
            "lofi beats" to SearchFilter.ALBUMS,
            "lofi jazz" to SearchFilter.PLAYLISTS,
        )
        val slowed = listOf(
            "slowed and reverb" to SearchFilter.PLAYLISTS,
            "slowed reverb songs" to SearchFilter.PLAYLISTS,
            "dreamy r&b" to SearchFilter.PLAYLISTS,
            "dream pop albums" to SearchFilter.ALBUMS,
            "chill r&b" to SearchFilter.PLAYLISTS,
        )
        val pool = when (preset) {
            VinylPreset.LOFI -> lofi
            VinylPreset.SLOWED -> slowed
            VinylPreset.OFF -> record.shuffled().take(3) + lofi.shuffled().take(1) + slowed.shuffled().take(1)
            else -> record
        }
        val parts = pool.shuffled().take(5).map { (query, filter) ->
            async {
                YtMusicRepository.search(query, filter).getOrNull().orEmpty()
                    .mapNotNull { (it as? SearchResult.Browse)?.item }
                    .map { ShelfItem(it.title, it.subtitle, it.thumbnailUrl, videoId = null, browseId = it.browseId) }
                    .shuffled()
            }
        }.awaitAll()
        interleave(parts)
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
