package com.darkvoidz.tunetable.data.importer

import com.darkvoidz.tunetable.data.model.ArtistRef
import com.darkvoidz.tunetable.data.model.Song

/**
 * Another music app's library, read out of its backup: what Import shows
 * before anything is brought in, and what it then brings in.
 *
 * One shape for every app, so the preview, the import and its tests never
 * ask which app a backup came from. Songs are by YouTube video id, which is
 * what all of these apps store: a song from one of them needs no search to
 * find here. A song with any other id (a local file, an upload) cannot be
 * played here and is counted as not found.
 */
data class ForeignLibrary(
    val source: BackupSource,
    val songs: List<ForeignSong>,
    val playlists: List<ForeignPlaylist>,
    val plays: List<ForeignPlay>,
    val artists: List<ForeignBookmark> = emptyList(),
    val albums: List<ForeignBookmark> = emptyList(),
    /**
     * Listening a TuneTable or BitChord backup already holds as Replay months,
     * kept whole rather than turned into plays it never recorded one by one.
     */
    val replayMonths: List<ReplayMonth> = emptyList(),
) {
    private val byId: Map<String, ForeignSong> by lazy { songs.associateBy { it.id } }

    fun song(id: String): ForeignSong? = byId[id]

    /** Liked songs that can be played here, most recently liked first. */
    val likedSongs: List<ForeignSong> by lazy {
        songs.filter { it.liked && it.playable }.sortedByDescending { it.likedAt ?: 0L }
    }

    /** Playlists with at least one song in them, in the app's own order. */
    val usablePlaylists: List<ForeignPlaylist> by lazy {
        playlists.filter { it.name.isNotBlank() && it.songIds.isNotEmpty() }
    }

    /** Plays of songs that can be played here, with a time. */
    val usablePlays: List<ForeignPlay> by lazy {
        plays.filter { it.playedAt > 0 && byId[it.songId]?.playable == true }
    }

    /** How many plays this backup adds to Replay: its own plays, or its months' plays. */
    val playCount: Int get() = usablePlays.size + replayMonths.sumOf { m -> m.tracks.sumOf { it.plays } }

    /** The first play this backup knows of, in epoch ms, or null. */
    val firstPlayAt: Long?
        get() = (usablePlays.map { it.playedAt } + replayMonths.flatMap { m -> m.tracks.map { it.last } })
            .filter { it > 0 }
            .minOrNull()

    /** Songs some part of this backup names that cannot be played here. */
    fun missing(playlists: Boolean, likes: Boolean): List<ForeignSong> {
        val named = buildSet {
            if (playlists) usablePlaylists.forEach { addAll(it.songIds) }
            if (likes) songs.filter { it.liked }.forEach { add(it.id) }
        }
        return named.mapNotNull { id -> byId[id] ?: ForeignSong(id = id, title = id) }
            .filterNot { it.playable }
            .distinctBy { it.id }
    }

    /** Saved albums and artists that this app can open. */
    val savedAlbums: List<ForeignBookmark> get() = albums.filter { it.id.startsWith("MPRE") }
    val followedArtists: List<ForeignBookmark> get() = artists.filter { it.id.startsWith("UC") }
}

/** Which app a backup came from: worked out from what is inside it. */
enum class BackupSource(val appName: String) {
    /** Metrolist, InnerTune and OuterTune share InnerTune's database. */
    INNERTUNE("Metrolist"),
    VIMUSIC("ViMusic"),
    KREATE("Kreate"),
    SIMPMUSIC("SimpMusic"),
    PRISM("Prism"),
    BITCHORD("BitChord"),
    TUNETABLE("TuneTable"),
}

data class ForeignSong(
    val id: String,
    val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val albumId: String? = null,
    val albumName: String? = null,
    val durationSeconds: Int? = null,
    val thumbnailUrl: String? = null,
    val liked: Boolean = false,
    val likedAt: Long? = null,
    val isLocal: Boolean = false,
    val isVideo: Boolean = false,
    val isEpisode: Boolean = false,
) {
    /** A YouTube video id, not a local file: something this app can play. */
    val playable: Boolean get() = !isLocal && isYouTubeVideoId(id)

    val artist: String get() = artists.joinToString(", ") { it.name }

    fun toSong(): Song = Song(
        videoId = id,
        title = title.ifBlank { id },
        artist = artist,
        thumbnailUrl = thumbnailUrl?.takeIf { it.startsWith("http") } ?: "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        durationText = durationSeconds?.takeIf { it > 0 }?.let { "%d:%02d".format(it / 60, it % 60) },
        artistId = artists.firstOrNull()?.browseId,
        artists = artists,
        albumId = albumId?.takeIf { it.startsWith("MPRE") },
        albumName = albumName,
        isVideo = isVideo,
    )
}

data class ForeignPlaylist(
    val name: String,
    /** The YouTube Music playlist it was saved from, without "VL", when it was one. */
    val browseId: String?,
    val songIds: List<String>,
    val thumbnailUrl: String? = null,
)

data class ForeignPlay(
    val songId: String,
    val playedAt: Long,
    val playTimeMs: Long,
    /** False where the app kept no time per play; Replay then counts a typical listen. */
    val playTimeKnown: Boolean = true,
)

data class ForeignBookmark(
    val id: String,
    val name: String,
    val thumbnailUrl: String? = null,
)

/** One month of a TuneTable or BitChord Replay, as that backup wrote it. */
data class ReplayMonth(
    val month: String,
    val tracks: List<ReplayTrack>,
)

data class ReplayTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val albumId: String?,
    val artistId: String?,
    val art: String?,
    val ms: Long,
    val plays: Int,
    val last: Long,
)

class UnsupportedBackupException : IllegalArgumentException("Not a backup this app can read")

private val YOUTUBE_VIDEO_ID = Regex("^[A-Za-z0-9_-]{11}$")

fun isYouTubeVideoId(id: String): Boolean = YOUTUBE_VIDEO_ID.matches(id)
