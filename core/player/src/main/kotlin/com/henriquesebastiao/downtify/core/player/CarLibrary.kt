package com.henriquesebastiao.downtify.core.player

import com.henriquesebastiao.downtify.core.data.library.LibrarySnapshot
import com.henriquesebastiao.downtify.core.model.PlaybackContext
import com.henriquesebastiao.downtify.core.model.PlaybackContextType
import com.henriquesebastiao.downtify.core.model.Playlist
import com.henriquesebastiao.downtify.core.model.RecentContext
import com.henriquesebastiao.downtify.core.model.Track
import java.text.Normalizer
import java.util.Base64
import java.util.Locale

/** Immutable index rebuilt on local library changes, never on each car browse request. */
internal class CarLibrary(
    val snapshot: LibrarySnapshot,
    playlists: List<Playlist>,
    likedIds: List<String>,
    offlineIds: Set<String>,
    private val shuffleTitle: String = "Shuffle all",
    recents: List<RecentContext> = emptyList(),
) {
    data class Entry(
        val id: String,
        val title: String,
        val subtitle: String = "",
        val track: Track? = null,
        val coverTrackId: String? = null,
    )

    private val children = mutableMapOf<String, List<Entry>>()
    private val browseChildren = mutableMapOf<String, List<Entry>>()
    private val entries = mutableMapOf<String, Entry>()
    private val positions = mutableMapOf<String, Pair<String, Int>>()
    private val contexts = mutableMapOf<String, PlaybackContext>()
    private val searchable: List<Pair<Entry, String>>

    init {
        val tracks = snapshot.tracks.sortedWith(compareBy({ normalized(it.displayTitle) }, { it.id }))
        addTracks(TRACKS, tracks)
        addTracks(FAVORITES, snapshot.tracks(likedIds))
        addTracks(OFFLINE, tracks.filter { it.id in offlineIds })
        contexts[TRACKS] = PlaybackContext(PlaybackContextType.Songs, "", "")
        contexts[FAVORITES] = PlaybackContext(PlaybackContextType.Liked, "", "")
        children[PLAYLISTS] = playlists.sortedBy { normalized(it.title) }.map { playlist ->
            val id = folder("playlist", playlist.name)
            addTracks(id, snapshot.tracks(playlist.trackIds))
            contexts[id] = PlaybackContext(PlaybackContextType.Playlist, playlist.name, playlist.title)
            Entry(id, playlist.title, coverTrackId = snapshot.tracks(playlist.trackIds).firstOrNull { it.hasCover }?.id)
        }
        children[ALBUMS] = snapshot.albums.sortedWith(compareBy({ normalized(it.title) }, { it.id })).map { album ->
            val id = folder("album", album.id)
            addTracks(id, album.tracks)
            contexts[id] = PlaybackContext(PlaybackContextType.Album, album.id, album.title)
            Entry(id, album.title, album.artist, coverTrackId = album.coverTrackId)
        }
        children[ARTISTS] = snapshot.artists.sortedWith(compareBy({ normalized(it.name) }, { it.id })).map { artist ->
            val id = folder("artist", artist.id)
            val artistTracks = artist.albums.flatMap { it.tracks }
            addTracks(id, artistTracks)
            contexts[id] = PlaybackContext(PlaybackContextType.Artist, artist.id, artist.name)
            Entry(id, artist.name, coverTrackId = artist.coverTrackId)
        }
        children.values.flatten().forEach { entries[it.id] = it }
        children[HOME] = (
            recents.mapNotNull { recent ->
                val id = when (recent.type) {
                    PlaybackContextType.Album -> folder("album", recent.refId)
                    PlaybackContextType.Artist -> folder("artist", recent.refId)
                    PlaybackContextType.Playlist -> folder("playlist", recent.refId)
                    PlaybackContextType.Liked -> FAVORITES
                    PlaybackContextType.Songs -> TRACKS
                }
                entries[id]
            } + playlists.filter { it.favorite }.mapNotNull { entries[folder("playlist", it.name)] } +
                snapshot.albums.sortedByDescending { it.added }.take(8).mapNotNull { entries[folder("album", it.id)] }
            ).distinctBy { it.id }.take(24)
        children[OFFLINE_PLAYLISTS] = children[PLAYLISTS].orEmpty().mapNotNull { playlist ->
            val downloaded = children[playlist.id].orEmpty().mapNotNull(Entry::track).filter { it.id in offlineIds }
            if (downloaded.isEmpty()) return@mapNotNull null
            val id = folder("downloaded", playlist.id)
            addTracks(id, downloaded)
            playlist.copy(id = id, coverTrackId = downloaded.firstOrNull { it.hasCover }?.id)
        }
        children[OFFLINE_ALBUMS] = children[ALBUMS].orEmpty().mapNotNull { album ->
            val downloaded = children[album.id].orEmpty().mapNotNull(Entry::track).filter { it.id in offlineIds }
            if (downloaded.isEmpty()) return@mapNotNull null
            val id = folder("downloaded", album.id)
            addTracks(id, downloaded)
            album.copy(id = id, coverTrackId = downloaded.firstOrNull { it.hasCover }?.id)
        }
        addTracks(OFFLINE_FAVORITES, snapshot.tracks(likedIds).filter { it.id in offlineIds })
        children.values.flatten().forEach { entries[it.id] = it }
        searchable = listOf(PLAYLISTS, ARTISTS, ALBUMS, TRACKS).flatMap { children[it].orEmpty() }.map {
            it to normalized("${it.title} ${it.subtitle} ${it.track?.album.orEmpty()}")
        }
        children.toMap().forEach { (parent, rows) -> group(parent, rows) }
    }

    /** Hierarchical ranges work with legacy clients that never request another page. */
    private fun group(parent: String, rows: List<Entry>) {
        val hasPlayableTracks = rows.any { it.track != null }
        val prefixItems = if (hasPlayableTracks) {
            val shuffleId = "$SHUFFLE_PREFIX${encode(parent)}"
            val shuffleEntry = Entry(
                id = shuffleId,
                title = "🔀 $shuffleTitle",
                subtitle = "",
                track = null,
                coverTrackId = null,
            )
            entries[shuffleId] = shuffleEntry
            listOf(shuffleEntry)
        } else {
            emptyList()
        }

        if (rows.size + prefixItems.size <= MAX_CHILDREN) {
            browseChildren[parent] = prefixItems + rows
            return
        }
        var span = MAX_CHILDREN - 1
        while ((rows.size.toLong() + span - 1) / span + prefixItems.size > MAX_CHILDREN) span *= MAX_CHILDREN - 1
        browseChildren[parent] = prefixItems + rows.chunked(span).mapIndexed { index, part ->
            val id = "auto:range:${encode(parent)}:$index"
            group(id, part)
            val firstTitle = part.first().title.trim()
            val lastTitle = part.last().title.trim()
            val rangeTitle = formatRangeTitle(firstTitle, lastTitle, index, span, part.size)
            Entry(id, rangeTitle).also { entries[id] = it }
        }
    }

    private fun formatRangeTitle(first: String, last: String, index: Int, span: Int, count: Int): String {
        val startChar = first.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
        val endChar = last.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()
        return if (startChar != null && endChar != null && startChar != endChar) {
            "[ $startChar – $endChar ]  $first – $last"
        } else if (startChar != null && endChar != null) {
            "[ $startChar ]  $first – $last"
        } else {
            val start = index * span + 1
            val end = start + count - 1
            "$start – $end"
        }
    }

    fun children(parent: String): List<Entry>? = browseChildren[parent]
    fun item(id: String): Entry? = entries[id]
    fun context(id: String): PlaybackContext? = contexts[positions[id]?.first ?: id]

    /** Only known playable IDs from this association can become playback items. */
    fun track(id: String): Track? = entries[id]?.track ?: snapshot.byId[id]

    fun search(query: String): List<Entry> {
        val words = normalized(query).split(' ').filter(String::isNotBlank)
        if (words.isEmpty()) return emptyList()
        return searchable.filter { (_, text) -> words.all(text::contains) }.map { it.first }
    }

    /** Starting a row keeps the rest of that playlist/album in the shared player queue. */
    fun playback(id: String): Pair<List<Track>, Int>? {
        if (id.startsWith(SHUFFLE_PREFIX)) {
            if (id !in entries) return null
            val encodedParent = id.removePrefix(SHUFFLE_PREFIX)
            val parent = decode(encodedParent)
            val tracks = browseChildren[parent].orEmpty().mapNotNull(Entry::track).ifEmpty {
                children[parent].orEmpty().mapNotNull(Entry::track)
            }
            return if (tracks.isNotEmpty()) tracks.shuffled() to 0 else null
        }
        val entry = entries[id]
        if (entry?.track != null) {
            val (parent, index) = positions[id] ?: return null
            return children[parent].orEmpty().mapNotNull(Entry::track) to index
        }
        children[id]?.mapNotNull(Entry::track)?.takeIf { it.isNotEmpty() }?.let { return it to 0 }
        return snapshot.byId[id]?.let { listOf(it) to 0 }
    }

    private fun addTracks(parent: String, tracks: List<Track>) {
        children[parent] = tracks.mapIndexed { position, track ->
            val id = "auto:track:${encode(parent)}:${encode(track.id)}:$position"
            positions[id] = parent to position
            Entry(
                id,
                track.displayTitle,
                track.displayArtist,
                track,
                track.id.takeIf { track.hasCover },
            )
        }
    }

    companion object {
        const val MAX_CHILDREN = 100
        const val ROOT = "auto:root"
        const val PLAYLISTS = "auto:playlists"
        const val FAVORITES = "auto:favorites"
        const val ARTISTS = "auto:artists"
        const val ALBUMS = "auto:albums"
        const val TRACKS = "auto:tracks"
        const val OFFLINE = "auto:offline"
        const val HOME = "auto:home"
        const val OFFLINE_PLAYLISTS = "auto:offline-playlists"
        const val OFFLINE_ALBUMS = "auto:offline-albums"
        const val OFFLINE_FAVORITES = "auto:offline-favorites"
        const val SHUFFLE_PREFIX = "auto:shuffle:"
        val ROOTS = listOf(
            PLAYLISTS, FAVORITES, ARTISTS, ALBUMS, TRACKS, OFFLINE, HOME,
            OFFLINE_PLAYLISTS, OFFLINE_ALBUMS, OFFLINE_FAVORITES,
        )
        private val MARKS = Regex("\\p{M}+")

        fun <T> page(items: List<T>, page: Int, size: Int): List<T> {
            if (page < 0 || size <= 0) return emptyList()
            val start = page.toLong() * size
            if (start >= items.size) return emptyList()
            return items.subList(start.toInt(), minOf(items.size.toLong(), start + size).toInt())
        }

        private fun folder(type: String, key: String): String = "auto:$type:${encode(key)}"
        private fun encode(value: String): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(Charsets.UTF_8))
        private fun decode(value: String): String = String(Base64.getUrlDecoder().decode(value), Charsets.UTF_8)
        private fun normalized(value: String): String = Normalizer.normalize(value, Normalizer.Form.NFD)
            .replace(MARKS, "").lowercase(Locale.ROOT).trim()
    }
}
