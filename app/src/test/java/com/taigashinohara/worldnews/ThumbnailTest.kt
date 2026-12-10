package com.taigashinohara.worldnews

import android.graphics.Bitmap
import android.os.Looper
import com.taigashinohara.worldnews.data.HttpThumbnailLoader
import com.taigashinohara.worldnews.data.ImageFetcher
import com.taigashinohara.worldnews.data.ThumbnailDiskCache
import com.taigashinohara.worldnews.data.ThumbnailUrls
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Thumbnail loading (v0.8): disk cache round trip, cache-only behaviour
 * when the network is off-limits, fetch-then-cache, and the BBC ichef
 * size variant. All "network" here is a counting fake fetcher; the suite
 * never touches the real network.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ThumbnailTest {

    /** A real 240x135 PNG, generated once — decodable by BitmapFactory. */
    private val pngBytes: ByteArray by lazy {
        val bmp = Bitmap.createBitmap(240, 135, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(android.graphics.Color.rgb(53, 214, 245))
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }

    private class CountingFetcher(private val bytes: ByteArray?) : ImageFetcher {
        var calls = 0
        override fun fetch(url: String): ByteArray? {
            calls++
            return bytes
        }
    }

    /** Pump the main looper until [done] flips (loader callbacks post there). */
    private fun awaitDone(done: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 10_000
        while (!done() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (!done()) Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun loadSync(
        loader: HttpThumbnailLoader,
        url: String,
        allowNetwork: Boolean,
    ): Bitmap? {
        var result: Bitmap? = null
        var done = false
        loader.load(url, allowNetwork) { result = it; done = true }
        awaitDone { done }
        assertTrue("load callback arrived", done)
        return result
    }

    private fun newLoader(fetcher: ImageFetcher, dir: File): HttpThumbnailLoader =
        HttpThumbnailLoader(RuntimeEnvironment.getApplication(), fetcher, dir)

    @Test
    fun diskCacheRoundTripsBytes() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-thumbs").toFile()
        val cache = ThumbnailDiskCache(dir)
        val url = "https://example.org/thumb1.png"
        assertNull(cache.load(url))
        cache.save(url, pngBytes)
        assertTrue(cache.load(url)!!.contentEquals(pngBytes))
        // File names are stable per URL and differ across URLs.
        assertEquals(
            ThumbnailDiskCache.fileNameFor(url),
            ThumbnailDiskCache.fileNameFor(url),
        )
        assertTrue(
            ThumbnailDiskCache.fileNameFor(url) !=
                ThumbnailDiskCache.fileNameFor("https://example.org/other.png"),
        )
        dir.deleteRecursively()
    }

    @Test
    fun fetchThenCacheOnlySecondLoad() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-thumbs").toFile()
        val url = "https://example.org/thumb1.png"
        val fetcher = CountingFetcher(pngBytes)

        // First load: network allowed -> fetched, decoded, disk-cached.
        val first = newLoader(fetcher, dir)
        val bmp = loadSync(first, url, allowNetwork = true)
        assertNotNull(bmp)
        assertEquals(240, bmp!!.width)
        assertEquals(1, fetcher.calls)

        // A fresh loader (empty memory) with the network off-limits must
        // still produce the image — from the disk cache alone.
        val second = newLoader(fetcher, dir)
        val cached = loadSync(second, url, allowNetwork = false)
        assertNotNull(cached)
        assertEquals(1, fetcher.calls)
        dir.deleteRecursively()
    }

    @Test
    fun cacheOnlyLoadNeverFetchesWhenUncached() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-thumbs").toFile()
        val fetcher = CountingFetcher(pngBytes)
        val loader = newLoader(fetcher, dir)
        // Offline (previous-fetch display): nothing cached -> null, and
        // the fetcher must NOT be called at all.
        val bmp = loadSync(loader, "https://example.org/never.png", allowNetwork = false)
        assertNull(bmp)
        assertEquals(0, fetcher.calls)
        dir.deleteRecursively()
    }

    @Test
    fun failedFetchYieldsNullNotCrash() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-thumbs").toFile()
        val fetcher = CountingFetcher(null)
        val loader = newLoader(fetcher, dir)
        val bmp = loadSync(loader, "https://example.org/broken.png", allowNetwork = true)
        assertNull(bmp)
        assertEquals(1, fetcher.calls)
        dir.deleteRecursively()
    }

    @Test
    fun largerVariantOnlyRewritesIchef240() {
        assertEquals(
            "https://ichef.bbci.co.uk/ace/standard/640/cpsprodpb/aa/live/bb.jpg",
            ThumbnailUrls.larger(
                "https://ichef.bbci.co.uk/ace/standard/240/cpsprodpb/aa/live/bb.jpg",
            ),
        )
        // Other hosts and other shapes pass through untouched.
        assertEquals(
            "https://example.org/thumb1.png",
            ThumbnailUrls.larger("https://example.org/thumb1.png"),
        )
        assertEquals(
            "https://ichef.bbci.co.uk/ace/standard/976/x.jpg",
            ThumbnailUrls.larger("https://ichef.bbci.co.uk/ace/standard/976/x.jpg"),
        )
        assertEquals("", ThumbnailUrls.larger(""))
    }
}
