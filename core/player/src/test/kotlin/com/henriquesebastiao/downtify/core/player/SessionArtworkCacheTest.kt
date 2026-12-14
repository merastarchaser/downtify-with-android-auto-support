package com.henriquesebastiao.downtify.core.player

import android.graphics.Bitmap
import android.net.Uri
import com.henriquesebastiao.downtify.core.data.NetworkMonitor
import com.henriquesebastiao.downtify.core.data.offline.OfflineRepository
import com.henriquesebastiao.downtify.core.data.offline.OfflineState
import com.henriquesebastiao.downtify.core.model.OfflineFile
import com.henriquesebastiao.downtify.core.model.OfflinePlan
import com.henriquesebastiao.downtify.core.network.session.AuthInterceptor
import com.henriquesebastiao.downtify.core.network.session.Session
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import io.mockk.every
import io.mockk.mockk
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import okio.Buffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SessionArtworkCacheTest {
    private val offline = mockk<OfflineRepository>(relaxed = true) {
        every { state } returns MutableStateFlow<OfflineState?>(null)
    }
    private val network = mockk<NetworkMonitor> {
        every { status } returns MutableStateFlow(NetworkMonitor.Status(true, false))
    }

    @Test
    fun `concurrent car surfaces share one delayed cover request`() = runTest {
        MockWebServer().apply { start() }.use { server ->
            val paired = Session(server.url("/").toString(), "shared-cover", "Test", "device", "fixture")
            val sessions = mockk<SessionStore>(relaxed = true) {
                every { current } returns paired
                every { session } returns MutableStateFlow(paired)
            }
            val cache = SessionArtworkCache(
                RuntimeEnvironment.getApplication(),
                sessions,
                OkHttpClient(),
                backgroundScope,
                offline,
                network,
            )
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val bytes = ByteArrayOutputStream().also {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }.toByteArray()
            bitmap.recycle()
            server.enqueue(
                MockResponse.Builder().body(Buffer().write(bytes))
                    .headersDelay(250, TimeUnit.MILLISECONDS).build(),
            )
            val source = Uri.parse(server.url("/cover").toString())

            val images = List(4) { async { cache.prepare("shared", source) } }.awaitAll()

            assertNotNull(images.first())
            assertEquals(1, images.distinct().size)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun `authenticated cover is shared locally and reused without network`() = runTest {
        MockWebServer().apply { start() }.use { server ->
            val base = server.url("/").toString().trimEnd('/')
            val paired = MutableStateFlow<Session?>(Session(base, "server", "Test", "device-cache", "fixture-token"))
            val sessions = mockk<SessionStore>(relaxed = true)
            every { sessions.session } returns paired
            every { sessions.current } answers { paired.value }
            val cache = SessionArtworkCache(
                RuntimeEnvironment.getApplication(),
                sessions,
                OkHttpClient.Builder().addInterceptor(AuthInterceptor(sessions)).build(),
                backgroundScope,
                offline,
                network,
            )
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val bytes = ByteArrayOutputStream().also {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }.toByteArray()
            bitmap.recycle()
            server.enqueue(
                MockResponse.Builder().body(Buffer().write(bytes)).addHeader("Content-Type", "image/png").build(),
            )
            val source = Uri.parse("$base/api/v1/tracks/one/cover")
            val uri = cache.prepare("one", source)
            assertNotNull(uri)
            assertEquals("content", uri!!.scheme)
            assertEquals("Bearer fixture-token", server.takeRequest().headers["Authorization"])
            cache.open(uri, "r").use { assertEquals(true, it.statSize > 0) }
            assertEquals(uri, cache.prepare("one", source, allowNetwork = false))
            assertEquals(1, server.requestCount)
            assertThrows(FileNotFoundException::class.java) { cache.open(uri, "rw") }
            assertThrows(FileNotFoundException::class.java) {
                cache.open(Uri.parse("content://${uri.authority}/../secret"), "r")
            }
            paired.value = paired.value!!.copy(deviceId = "another-account")
            assertThrows(FileNotFoundException::class.java) { cache.open(uri, "r") }
        }
    }

    @Test
    fun `downloaded artwork survives clearing cache changing server address and losing network`() = runTest {
        MockWebServer().apply { start() }.use { server ->
            val paired =
                MutableStateFlow<Session?>(
                    Session(server.url("/").toString().trimEnd('/'), "permanent-server", "Test", "device", "fixture"),
                )
            val sessions = mockk<SessionStore>(relaxed = true)
            every { sessions.session } returns paired
            every { sessions.current } answers { paired.value }
            every { offline.state } returns MutableStateFlow(
                OfflineState(
                    emptyList(),
                    mapOf("downloaded" to OfflineFile("downloaded", "song.flac", 100)),
                    OfflinePlan.Empty,
                    Long.MAX_VALUE,
                    false,
                ),
            )
            val context = RuntimeEnvironment.getApplication()
            File(context.filesDir, "offline-artwork").deleteRecursively()
            val cache = SessionArtworkCache(context, sessions, OkHttpClient(), backgroundScope, offline, network)
            val bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
            val bytes = ByteArrayOutputStream().also {
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
            }.toByteArray()
            bitmap.recycle()
            server.enqueue(MockResponse.Builder().body(Buffer().write(bytes)).build())
            val source = Uri.parse(server.url("/cover").toString())
            val uri = cache.prepare("downloaded", source)!!
            assertEquals("offline", uri.lastPathSegment)
            File(context.cacheDir, "session-artwork").deleteRecursively()
            paired.value = paired.value!!.copy(baseUrl = "https://unreachable.invalid")
            val changedSource = Uri.parse("https://unreachable.invalid/cover")
            assertEquals(uri, cache.cached("downloaded", changedSource))
            assertEquals(
                uri,
                cache.resolveLocal(Uri.parse("https://unreachable.invalid/api/v1/tracks/downloaded/cover?size=150")),
            )
            assertEquals(
                Uri.parse("https://untrusted.invalid/api/v1/tracks/downloaded/cover?size=150"),
                cache.resolveLocal(Uri.parse("https://untrusted.invalid/api/v1/tracks/downloaded/cover?size=150")),
            )
            every { offline.state } returns MutableStateFlow<OfflineState?>(null)
            assertEquals(uri, cache.cached("downloaded", changedSource))
            assertEquals(uri, cache.prepare("downloaded", changedSource, allowNetwork = false))
            cache.open(uri, "r").use { assertEquals(true, it.statSize > 0) }
            assertEquals(1, server.requestCount)
            paired.value = null
            assertThrows(FileNotFoundException::class.java) { cache.open(uri, "r") }
        }
    }

    @Test
    fun `offline cache miss and invalid images do not expose a network proxy`() = runTest {
        MockWebServer().apply { start() }.use { server ->
            val paired = Session(server.url("/").toString().trimEnd('/'), "server", "Test", "missing-art", "fixture")
            val sessions = mockk<SessionStore>(relaxed = true)
            every { sessions.session } returns MutableStateFlow(paired)
            every { sessions.current } returns paired
            val cache =
                SessionArtworkCache(
                    RuntimeEnvironment.getApplication(),
                    sessions,
                    OkHttpClient(),
                    backgroundScope,
                    offline,
                    network,
                )
            val source = Uri.parse(server.url("/cover").toString())
            assertNull(cache.prepare("missing", source, allowNetwork = false))
            assertEquals(0, server.requestCount)
            server.enqueue(MockResponse.Builder().body("not an image").build())
            assertNull(cache.prepare("missing", source))
            assertNull(cache.prepare("missing", Uri.parse("file:///private/secret")))
            assertEquals(1, server.requestCount)
        }
    }
}
