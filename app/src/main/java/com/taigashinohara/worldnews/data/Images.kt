package com.taigashinohara.worldnews.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.util.LruCache
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.Executors

/*
 * Article thumbnails (v0.8). The feeds publish the image URLs themselves
 * (BBC: <media:thumbnail>); this layer only downloads THOSE URLs — it
 * never opens article pages and never scrapes.
 *
 * No image library: the local dependency mirror cannot be relied on for
 * Coil/Glide here, and the need is small — one fixed-size image per row.
 * Plain HttpURLConnection + BitmapFactory, with two cache levels so a
 * thumbnail is fetched at most once:
 * - memory: an LruCache of decoded bitmaps (~12MB), and
 * - disk:   the raw bytes under filesDir/thumbs/, keyed by the URL hash,
 *           capped at [ThumbnailDiskCache.MAX_FILES] entries (oldest
 *           evicted first). Saved articles keep working because their
 *           snapshot keeps the same URL, which keeps hitting this cache.
 *
 * Offline honesty: when the app is showing the previous fetch (cached
 * feed state), loads run with allowNetwork = false and only the two
 * caches are consulted — nothing reaches out to the network.
 *
 * The [ThumbnailLoader] interface exists so JVM tests can substitute a
 * fake (Robolectric has no usable network in this environment).
 * Contract: [ThumbnailLoader.load]'s callback is always delivered on
 * the main thread, with null on any failure (the UI then keeps the
 * pixel-art placeholder, quietly).
 */

/** Raw byte fetch for one URL. Implementations may throw. */
interface ImageFetcher {
    fun fetch(url: String): ByteArray?
}

/** Real fetcher: plain HTTPS GET of the feed-published image URL. */
class HttpImageFetcher(private val timeoutMs: Int = 12_000) : ImageFetcher {
    override fun fetch(url: String): ByteArray? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "WorldNews/0.8 (RSS reader)")
            setRequestProperty("Accept", "image/*")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) return null
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }
}

/** Disk cache of raw image bytes, one file per URL, oldest-evicted cap. */
class ThumbnailDiskCache(private val dir: File?) {

    companion object {
        const val MAX_FILES = 80

        /** Stable file name for a URL (hash, so any URL is a safe name). */
        fun fileNameFor(url: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(url.toByteArray(Charsets.UTF_8))
            return digest.joinToString("") { "%02x".format(it) } + ".img"
        }
    }

    @Synchronized
    fun load(url: String): ByteArray? {
        val d = dir ?: return null
        val f = File(d, fileNameFor(url))
        if (!f.exists()) return null
        return try {
            f.readBytes().also { f.setLastModified(System.currentTimeMillis()) }
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun save(url: String, bytes: ByteArray) {
        val d = dir ?: return
        try {
            d.mkdirs()
            val tmp = File(d, fileNameFor(url) + ".tmp")
            tmp.writeBytes(bytes)
            tmp.renameTo(File(d, fileNameFor(url)))
            evictOverflow(d)
        } catch (_: Exception) {
            // Cache is best-effort; a failed write only costs a refetch.
        }
    }

    private fun evictOverflow(d: File) {
        val files = d.listFiles { f -> f.name.endsWith(".img") } ?: return
        if (files.size <= MAX_FILES) return
        files.sortedBy { it.lastModified() }
            .take(files.size - MAX_FILES)
            .forEach { runCatching { it.delete() } }
    }
}

interface ThumbnailLoader {
    /**
     * Load the bitmap for [url]. Memory and disk caches are always
     * consulted; the network is used only when [allowNetwork] is true.
     * [onDone] runs on the main thread; null means "no image" (missing,
     * undecodable, or not cached while offline) — never an error state.
     */
    fun load(url: String, allowNetwork: Boolean, onDone: (Bitmap?) -> Unit)
}

class HttpThumbnailLoader(
    context: Context,
    private val fetcher: ImageFetcher = HttpImageFetcher(),
    diskDir: File? = File(context.applicationContext.filesDir, "thumbs"),
) : ThumbnailLoader {

    private val disk = ThumbnailDiskCache(diskDir)
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val memory = object : LruCache<String, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    override fun load(url: String, allowNetwork: Boolean, onDone: (Bitmap?) -> Unit) {
        if (url.isBlank()) {
            onDone(null)
            return
        }
        synchronized(memory) { memory.get(url) }?.let {
            onDone(it)
            return
        }
        executor.execute {
            var bitmap = synchronized(memory) { memory.get(url) }
            if (bitmap == null) {
                disk.load(url)?.let { bytes -> bitmap = decode(bytes) }
            }
            if (bitmap == null && allowNetwork) {
                val bytes = try {
                    fetcher.fetch(url)
                } catch (_: Exception) {
                    null
                }
                if (bytes != null) {
                    bitmap = decode(bytes)
                    if (bitmap != null) disk.save(url, bytes)
                }
            }
            val result = bitmap
            if (result != null) synchronized(memory) { memory.put(url, result) }
            main.post { onDone(result) }
        }
    }

    /** Decode sampled so no thumbnail bitmap exceeds ~800px on a side. */
    private fun decode(bytes: ByteArray): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) >= MAX_DIMENSION &&
                bounds.outHeight / (sample * 2) >= MAX_DIMENSION
            ) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        private const val MAX_DIMENSION = 800
    }
}

object ThumbnailStore {
    fun create(context: Context): ThumbnailLoader = HttpThumbnailLoader(context)
}

/**
 * Display variants of a feed-published thumbnail URL.
 *
 * BBC's ichef CDN serves the same official image at standard widths —
 * the feed ships /ace/standard/240/…, and the article sheet (full panel
 * width) asks the same CDN path for the 640-wide variant of the SAME
 * image instead of upscaling a 240px bitmap. Any URL that does not
 * match the ichef pattern is returned unchanged.
 */
object ThumbnailUrls {
    private val ichefPattern = Regex("^(https://ichef\\.bbci\\.co\\.uk/ace/standard/)240(/.*)$")

    fun larger(url: String): String {
        val m = ichefPattern.matchEntire(url) ?: return url
        return m.groupValues[1] + "640" + m.groupValues[2]
    }
}
