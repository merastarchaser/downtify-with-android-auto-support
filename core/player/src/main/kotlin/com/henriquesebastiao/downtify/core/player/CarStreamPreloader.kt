package com.henriquesebastiao.downtify.core.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.cache.CacheDataSource
import com.henriquesebastiao.downtify.core.data.NetworkMonitor
import com.henriquesebastiao.downtify.core.data.loudness.LoudnessProfiles
import com.henriquesebastiao.downtify.core.model.StreamQuality
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient

/** Prepares only the next song's first 512 KiB, at the exact quality used by playback. */
@UnstableApi
internal class CarStreamPreloader(
    private val player: Player,
    private val resolver: StreamResolver,
    private val store: AudioCacheStore,
    private val loudness: LoudnessProfiles,
    private val network: NetworkMonitor,
    private val sessions: SessionStore,
    private val client: OkHttpClient,
    private val readAhead: ReadAheadBuffer,
    private val scope: CoroutineScope,
) : Player.Listener {
    private var connected = false
    private var target: String? = null
    private var work: Job? = null
    private var observer: Job? = null
    private var request: ReadAheadRequest? = null

    fun start() {
        player.addListener(this)
        observer = scope.launch {
            combine(network.status, sessions.session) { status, session -> status to session }.collect { update() }
        }
    }

    fun setConnected(value: Boolean) {
        connected = value
        update()
    }

    fun stop() {
        player.removeListener(this)
        observer?.cancel()
        cancel()
    }

    override fun onEvents(player: Player, events: Player.Events) = update()

    private fun cancel() {
        work?.cancel()
        request?.cancel()
        target = null
    }

    private fun update() {
        val nextIndex = player.nextMediaItemIndex
        val allowed = connected && !readAhead.preloadsOnCurrentNetwork && network.status.value.online
        val ready = player.isPlaying && !player.isLoading && player.playbackState == Player.STATE_READY
        if (!allowed || !ready || nextIndex == C.INDEX_UNSET) {
            cancel()
            return
        }
        val next = player.getMediaItemAt(nextIndex)
        val uri = next.localConfiguration?.uri ?: return
        val quality = resolver.qualityNow()
        val owner = sessions.current?.artworkOwner ?: return
        val key = "$owner:${next.mediaId}:${quality.encode()}"
        if (target == key) return
        cancel()
        target = key
        val pending = ReadAheadRequest(client)
        request = pending
        work = scope.launch {
            withContext(Dispatchers.IO) { preload(next.mediaId, uri, quality, owner, pending) }
        }
    }

    private fun preload(mediaId: String, uri: Uri, quality: StreamQuality, owner: String, pending: ReadAheadRequest) {
        val spec = resolver.preloadSpec(uri, quality) ?: return
        val cacheKey = spec.key ?: return // Complete offline files already start locally.
        if (!store.canWrite(cacheKey) || !store.fits(cacheKey, PREFIX_BYTES)) return
        val source = CacheDataSource.Factory().setCache(store.cache)
            .setUpstreamDataSourceFactory(pending.http)
            .setCacheKeyFactory { it.key ?: store.uriKey(it.uri.toString()) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR).createDataSource()
        try {
            pending.cache(source, spec.buildUpon().setLength(PREFIX_BYTES).build()) { _, _, _ -> }
            if (sessions.current?.artworkOwner == owner) loudness.prepareStreamBlocking(mediaId, ask = true)
        } catch (_: IOException) {
            // The foreground stream can use any partial bytes already written.
        }
    }

    private companion object {
        const val PREFIX_BYTES = 512L * 1024
    }
}
