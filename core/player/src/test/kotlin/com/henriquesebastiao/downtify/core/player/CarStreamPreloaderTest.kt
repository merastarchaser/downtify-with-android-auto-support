package com.henriquesebastiao.downtify.core.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.cache.NoOpCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import com.henriquesebastiao.downtify.core.data.NetworkMonitor
import com.henriquesebastiao.downtify.core.data.loudness.LoudnessProfiles
import com.henriquesebastiao.downtify.core.model.StreamQuality
import com.henriquesebastiao.downtify.core.network.session.Session
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@UnstableApi
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CarStreamPreloaderTest {
    @Test
    @Suppress("LongMethod") // Exercises the real HTTP range and the same disk cache used by playback.
    fun `a car on mobile data preloads original audio even when general read ahead is wifi only`() = runBlocking {
        MockWebServer().apply { start() }.use { web ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val context = RuntimeEnvironment.getApplication()
            val cache = SimpleCache(
                File(context.cacheDir, "car-prefix"),
                NoOpCacheEvictor(),
                StandaloneDatabaseProvider(context),
            )
            val store = mockk<AudioCacheStore> {
                every { this@mockk.cache } returns cache
                every { canWrite(any()) } returns true
                every { fits(any(), any()) } returns true
            }
            val paired = Session(web.url("/").toString(), "server", "Test", "car-prefix", "fixture")
            val sessions = mockk<SessionStore> {
                every { current } returns paired
                every { session } returns MutableStateFlow(paired)
            }
            val network = mockk<NetworkMonitor> {
                every { status } returns MutableStateFlow(NetworkMonitor.Status(true, true))
            }
            val player = mockk<Player>(relaxed = true) {
                every { nextMediaItemIndex } returns 1
                every { isPlaying } returns true
                every { isLoading } returns false
                every { playbackState } returns Player.STATE_READY
                every { getMediaItemAt(1) } returns
                    MediaItem.Builder().setMediaId("next").setUri(MediaItems.uriFor("next")).build()
            }
            val resolver = mockk<StreamResolver> {
                every { qualityNow() } returns StreamQuality.Original
                every { preloadSpec(any(), StreamQuality.Original) } returns
                    DataSpec.Builder().setUri(web.url("/original.flac").toString()).setKey("same-original-key").build()
            }
            val loudness = mockk<LoudnessProfiles>(relaxed = true)
            val readAhead = mockk<ReadAheadBuffer> {
                every { enabled } returns true
                every { preloadsOnCurrentNetwork } returns false
            }
            val bytes = ByteArray(512 * 1024) { (it % 251).toByte() }
            web.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).build())
            val preloader = CarStreamPreloader(
                player, resolver, store, loudness, network, sessions, OkHttpClient(), readAhead, scope,
            )
            try {
                preloader.start()
                assertEquals(0, web.requestCount)
                preloader.setConnected(true)
                val request = web.takeRequest(5, TimeUnit.SECONDS)!!
                assertEquals("/original.flac", request.url.encodedPath)
                assertEquals("bytes=0-524287", request.headers["Range"])
                withTimeout(5_000) {
                    while (!cache.isCached("same-original-key", 0, bytes.size.toLong())) delay(10)
                }
                assertTrue(cache.isCached("same-original-key", 0, bytes.size.toLong()))
                assertFalse(cache.isCached("other-quality", 0, bytes.size.toLong()))
                preloader.setConnected(false)
                verify(exactly = 1) { resolver.preloadSpec(any(), StreamQuality.Original) }
                assertEquals(1, web.requestCount)
            } finally {
                preloader.stop()
                scope.cancel()
                cache.release()
            }
        }
    }
}
