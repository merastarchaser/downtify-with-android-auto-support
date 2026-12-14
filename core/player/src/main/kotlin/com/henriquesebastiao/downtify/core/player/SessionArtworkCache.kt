package com.henriquesebastiao.downtify.core.player

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.ParcelFileDescriptor
import com.henriquesebastiao.downtify.core.data.NetworkMonitor
import com.henriquesebastiao.downtify.core.data.di.ApplicationScope
import com.henriquesebastiao.downtify.core.data.offline.OfflineRepository
import com.henriquesebastiao.downtify.core.network.ServerUrls
import com.henriquesebastiao.downtify.core.network.di.StreamingClient
import com.henriquesebastiao.downtify.core.network.session.Session
import com.henriquesebastiao.downtify.core.network.session.SessionStore
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Local, bounded artwork for the media session; HTTP credentials never leave this process. */
@Singleton
class SessionArtworkCache @Inject constructor(
    @ApplicationContext private val context: Context,
    private val sessions: SessionStore,
    @StreamingClient client: OkHttpClient,
    @ApplicationScope scope: CoroutineScope,
    private val offline: OfflineRepository,
    private val network: NetworkMonitor,
) {
    private val root = File(context.cacheDir, "session-artwork")
    private val permanent = File(context.filesDir, "offline-artwork")
    private val revision = MutableStateFlow(0L)
    val changes = revision.asStateFlow()
    private val lock = Mutex()
    private val preparations = Array(16) { Mutex() }
    private val http = client.newBuilder().callTimeout(15, TimeUnit.SECONDS).build()

    init {
        scope.launch(Dispatchers.IO) {
            sessions.ensureLoaded()
            sessions.session.map { it?.artworkOwner }.distinctUntilChanged().collect { owner ->
                lock.withLock {
                    listOf(root, permanent).forEach { directory ->
                        directory.listFiles()?.filter {
                            it.name != owner && HEX.matches(it.name)
                        }?.forEach(File::deleteRecursively)
                    }
                }
            }
        }
        // Backfills existing downloads as well as new ones. This runs without a phone Activity.
        scope.launch(Dispatchers.IO) {
            sessions.ensureLoaded()
            combine(offline.state.filterNotNull(), sessions.session, network.status) { files, session, status ->
                Triple(files, session, status.online)
            }.collectLatest { (files, paired, online) ->
                if (paired == null) return@collectLatest
                val keep = files.files.keys.mapTo(mutableSetOf()) { digest(it) + ".jpg" }
                lock.withLock {
                    File(permanent, paired.artworkOwner).listFiles()?.filter { it.name !in keep }?.forEach(File::delete)
                }
                val tracks = files.collections.flatMap { it.tracks }.distinctBy { it.id }
                    .filter { it.id in files.files && it.hasCover }
                for (track in tracks) {
                    currentCoroutineContext().ensureActive()
                    val source = Uri.parse(ServerUrls.cover(paired.baseUrl, track.id, ServerUrls.COVER_LARGE))
                    prepare(track.id, source, online)
                }
            }
        }
    }

    suspend fun prepare(mediaId: String, source: Uri, allowNetwork: Boolean = true): Uri? =
        withContext(Dispatchers.IO) {
            val owner = sessions.current?.artworkOwner ?: return@withContext null
            if (source.scheme !in setOf("http", "https")) return@withContext null
            cachedBlocking(mediaId, source)?.takeIf { it.lastPathSegment == "offline" }?.let { return@withContext it }
            val downloaded = mediaId in offline.state.value?.files.orEmpty()
            val key = if (downloaded) digest(mediaId) else digest("$mediaId\u0000$source")
            val directory = if (downloaded) permanent else root
            val file = File(File(directory, owner), "$key.jpg")
            try {
                preparations[(key.hashCode() and Int.MAX_VALUE) % preparations.size].withLock {
                    if (!file.isFile) ensureImage(file, mediaId, source, owner, downloaded, allowNetwork)
                }
                if (sessions.current?.artworkOwner != owner || !file.isFile) return@withContext null
                file.setLastModified(System.currentTimeMillis())
                if (!downloaded) lock.withLock { trim(file) }
                contentUri(owner, key, downloaded)
            } catch (_: IOException) {
                currentCoroutineContext().ensureActive()
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

    private suspend fun ensureImage(
        file: File,
        mediaId: String,
        source: Uri,
        owner: String,
        downloaded: Boolean,
        allowNetwork: Boolean,
    ) {
        val bitmap = localBitmap(mediaId, source, owner, downloaded)
            ?: (if (allowNetwork && network.status.value.online) download(source) else null)
            ?: return
        try {
            currentCoroutineContext().ensureActive()
            lock.withLock {
                if (sessions.current?.artworkOwner != owner) return@withLock
                val parent = checkNotNull(file.parentFile)
                if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Could not save artwork")
                if (!file.isFile) {
                    publish(bitmap, file, parent)
                    revision.value++
                }
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun localBitmap(mediaId: String, source: Uri, owner: String, downloaded: Boolean): Bitmap? {
        if (!downloaded) return null
        val temporary = File(File(root, owner), "${digest("$mediaId\u0000$source")}.jpg")
        return (if (temporary.isFile) decode(temporary.readBytes()) else null) ?: embedded(mediaId)
    }

    /** Cache-only lookup never waits for a network fetch or the writer mutex. */
    suspend fun cached(mediaId: String, source: Uri): Uri? = withContext(Dispatchers.IO) {
        cachedBlocking(mediaId, source)
    }

    /** Called by Media3's artwork loader before it opens an initial HTTP artwork URI. */
    fun resolveLocal(source: Uri): Uri {
        val paired = sessions.current ?: return source
        if (source.pathSegments.lastOrNull() != "cover") return source
        val id = source.pathSegments.dropLast(1).lastOrNull() ?: return source
        val expected = Uri.parse(ServerUrls.cover(paired.baseUrl, id, ServerUrls.COVER_LARGE))
        if (source.buildUpon().clearQuery().build() != expected.buildUpon().clearQuery().build()) return source
        return cachedBlocking(id, expected) ?: source
    }

    private fun cachedBlocking(mediaId: String, source: Uri): Uri? {
        val owner = sessions.current?.artworkOwner ?: return null
        val localKey = digest(mediaId)
        if (File(File(permanent, owner), "$localKey.jpg").isFile && sessions.current?.artworkOwner == owner) {
            return contentUri(owner, localKey, true)
        }
        val key = digest("$mediaId\u0000$source")
        val file = File(File(root, owner), "$key.jpg")
        if (!file.isFile || sessions.current?.artworkOwner != owner) return null
        return contentUri(owner, key, false)
    }

    private fun contentUri(owner: String, key: String, downloaded: Boolean): Uri =
        Uri.Builder().scheme("content").authority("${context.packageName}.artwork")
            .appendPath(owner).appendPath(key).apply { if (downloaded) appendPath("offline") }.build()

    private fun embedded(mediaId: String): Bitmap? {
        val audio = offline.localAudio(mediaId) ?: return null
        val reader = MediaMetadataRetriever()
        return try {
            reader.setDataSource(context, audio.uri)
            reader.embeddedPicture?.takeIf { it.size <= MAX_INPUT_BYTES }?.let(::decode)
        } catch (_: RuntimeException) {
            null
        } finally {
            reader.release()
        }
    }

    /** Resolves only previously prepared images for the current association, never a URL or arbitrary path. */
    fun open(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r" || uri.scheme != "content" ||
            uri.authority != "${context.packageName}.artwork"
        ) {
            throw FileNotFoundException()
        }
        val parts = uri.pathSegments
        val validPath = parts.size in 2..3 && parts.take(2).all { HEX.matches(it) } &&
            (parts.size == 2 || parts.last() == "offline")
        if (!validPath || parts.firstOrNull() != sessions.current?.artworkOwner) {
            throw FileNotFoundException()
        }
        val directory = if (parts.size == 3) permanent else root
        val file = File(File(directory, parts[0]), "${parts[1]}.jpg")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun publish(bitmap: Bitmap, file: File, parent: File) {
        val temporary = File.createTempFile("cover-", ".part", parent)
        try {
            temporary.outputStream().use {
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it)) throw IOException("Invalid artwork")
            }
            if (!temporary.renameTo(file)) throw IOException("Could not publish artwork")
        } finally {
            temporary.delete()
        }
    }

    private suspend fun fetch(source: Uri): ByteArray? {
        val call = http.newCall(Request.Builder().url(source.toString()).build())
        val cancel = currentCoroutineContext()[Job]?.invokeOnCompletion { call.cancel() }
        return try {
            call.execute().use { response ->
                if (!response.isSuccessful) return@use null
                val body = response.body
                if (body.contentLength() > MAX_INPUT_BYTES) return@use null
                body.byteStream().use(::readLimited)
            }
        } finally {
            cancel?.dispose()
        }
    }

    private fun readLimited(input: InputStream): ByteArray? {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            if (output.size() + count > MAX_INPUT_BYTES) return null
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private suspend fun download(source: Uri): Bitmap? = fetch(source)?.let(::decode)

    private fun decode(bytes: ByteArray): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > EDGE * 2) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val scale = EDGE.toFloat() / maxOf(bitmap.width, bitmap.height)
        if (scale >= 1f) return bitmap
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * scale).toInt().coerceAtLeast(1),
            (bitmap.height * scale).toInt().coerceAtLeast(1),
            true,
        ).also { if (it !== bitmap) bitmap.recycle() }
    }

    private fun trim(current: File) {
        val files = root.listFiles()?.flatMap {
            it.listFiles().orEmpty().filter { file -> file.extension == "jpg" }
        }.orEmpty()
        var size = files.sumOf(File::length)
        for (file in files.sortedBy(File::lastModified)) {
            if (size <= CACHE_BYTES) break
            if (file != current) {
                val length = file.length()
                if (file.delete()) size -= length
            }
        }
    }

    private companion object {
        val HEX = Regex("[a-f0-9]{64}")
        const val EDGE = 512
        const val JPEG_QUALITY = 85
        const val MAX_INPUT_BYTES = 8 * 1024 * 1024
        const val CACHE_BYTES = 32L * 1024 * 1024
    }
}

internal val Session.artworkOwner: String get() = digest("${serverId.ifBlank { baseUrl }}\u0000$deviceId")

private fun digest(value: String): String =
    MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
