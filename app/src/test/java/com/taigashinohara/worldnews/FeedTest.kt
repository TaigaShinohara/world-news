package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.data.Article
import com.taigashinohara.worldnews.data.FeedCache
import com.taigashinohara.worldnews.data.FeedDates
import com.taigashinohara.worldnews.data.FeedSelection
import com.taigashinohara.worldnews.data.NewsLibrary
import com.taigashinohara.worldnews.data.NewsStore
import com.taigashinohara.worldnews.data.RssParser
import com.taigashinohara.worldnews.data.SampleData
import java.io.ByteArrayInputStream
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun epoch(y: Int, mo: Int, d: Int, h: Int, mi: Int, s: Int): Long =
    ZonedDateTime.of(y, mo, d, h, mi, s, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

/**
 * RSS parsing + selection + cache, all on fixtures — the suite never
 * depends on the live feeds. Robolectric runner because XmlPullParser and
 * org.json are Android-provided.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class FeedTest {

    private fun parse(xml: String, source: String): List<Article> =
        RssParser.parse(ByteArrayInputStream(xml.toByteArray(Charsets.UTF_8)), source)

    @Test
    fun parsesBbcShape() {
        val items = parse(TestFixtures.BBC_XML, "BBC")
        assertEquals(3, items.size)
        val first = items[0]
        assertEquals("Fixture BBC one: harbour talks resume", first.headline)
        assertEquals("Delegates returned to the table after a week of silence.", first.description)
        assertEquals("BBC", first.sourceName)
        // &amp; in the raw link is decoded by the parser; the URL is the id.
        assertEquals(
            "https://www.bbc.co.uk/news/articles/fixture-bbc-1?at_medium=RSS&at_campaign=rss",
            first.sourceUrl,
        )
        assertEquals(first.sourceUrl, first.id)
        assertEquals(epoch(2026, 12, 1, 21, 10, 26), first.publishedAtMillis)
        // No summary is ever fabricated for RSS items.
        assertTrue(first.happened.isEmpty() && first.whyItMatters.isEmpty() && first.impact.isEmpty())
        assertTrue(first.isRss)
    }

    @Test
    fun parsesAlJazeeraShape() {
        val items = parse(TestFixtures.AJ_XML, "Al Jazeera")
        assertEquals(3, items.size)
        val first = items[0]
        assertEquals("Fixture AJ one: river talks enter final round", first.headline)
        assertEquals("Al Jazeera", first.sourceName)
        assertEquals(epoch(2026, 12, 2, 0, 42, 53), first.publishedAtMillis)
        // Double-encoded apostrophe inside CDATA is decoded to a plain quote.
        assertEquals("Officials said the 'final round' would close on Friday.", first.description)
        assertTrue(first.sourceUrl.startsWith("https://www.aljazeera.com/news/"))
    }

    @Test
    fun parsesBbcThumbnailAndAjHasNone() {
        // Measured live 2026-12-05: BBC ships media:thumbnail on every
        // item; Al Jazeera ships no image element at all.
        val bbc = parse(TestFixtures.BBC_XML, "BBC")
        assertEquals("https://example.org/thumb1.png", bbc[0].thumbnailUrl)
        assertEquals("", bbc[1].thumbnailUrl)
        assertEquals("", bbc[2].thumbnailUrl)
        val aj = parse(TestFixtures.AJ_XML, "Al Jazeera")
        assertTrue(aj.all { it.thumbnailUrl.isEmpty() })
    }

    @Test
    fun parsesMediaContentAndImageEnclosureByPriority() {
        val xml = """<?xml version="1.0" encoding="UTF-8"?>
<rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
  <channel>
    <item>
      <title>Both content and thumbnail</title>
      <link>https://example.org/a1</link>
      <description>d</description>
      <pubDate>Wed, 02 Dec 2026 08:15:00 GMT</pubDate>
      <media:thumbnail url="https://example.org/small.jpg"/>
      <media:content type="image/jpeg" url="https://example.org/big.jpg"/>
    </item>
    <item>
      <title>Enclosure only</title>
      <link>https://example.org/a2</link>
      <description>d</description>
      <pubDate>Wed, 02 Dec 2026 08:15:00 GMT</pubDate>
      <enclosure url="https://example.org/enc.jpg" type="image/jpeg" length="123"/>
    </item>
    <item>
      <title>Audio enclosure is not an image</title>
      <link>https://example.org/a3</link>
      <description>d</description>
      <pubDate>Wed, 02 Dec 2026 08:15:00 GMT</pubDate>
      <enclosure url="https://example.org/song.mp3" type="audio/mpeg" length="123"/>
      <media:content type="video/mp4" url="https://example.org/clip.mp4"/>
    </item>
  </channel>
</rss>
"""
        val items = parse(xml, "BBC")
        assertEquals(3, items.size)
        // media:content (the full image) wins over media:thumbnail.
        assertEquals("https://example.org/big.jpg", items[0].thumbnailUrl)
        assertEquals("https://example.org/enc.jpg", items[1].thumbnailUrl)
        // Non-image media is never picked up as a thumbnail.
        assertEquals("", items[2].thumbnailUrl)
    }

    @Test
    fun parsesGuardianShape() {
        // Measured live 2026-12-05: every Guardian item ships three
        // media:content sizes (140/460/700, no type/medium attributes).
        val items = parse(TestFixtures.GUARDIAN_XML, "The Guardian")
        assertEquals(3, items.size)
        val first = items[0]
        assertEquals("Fixture Guardian one: harbour city launches solar ferries", first.headline)
        assertEquals("The Guardian", first.sourceName)
        assertEquals(epoch(2026, 12, 2, 9, 30, 0), first.publishedAtMillis)
        // The escaped <p> in the description is stripped like any tag.
        assertEquals(
            "The first solar ferry crossed the harbour at dawn, cheered by dock workers.",
            first.description,
        )
        // Best size fit wins: the widest variant up to 700px, NOT the
        // first (140px) one.
        assertEquals("https://example.org/g1-700.jpg", first.thumbnailUrl)
        // A single-variant item keeps that variant; a photo-less item
        // stays empty (placeholder in the UI).
        assertEquals("https://example.org/g2-140.jpg", items[1].thumbnailUrl)
        assertEquals("", items[2].thumbnailUrl)
        assertTrue(first.isRss)
    }

    @Test
    fun pubDateParsingHandlesGmtAndOffsetAndGarbage() {
        assertEquals(
            epoch(2026, 12, 2, 8, 15, 0),
            FeedDates.parsePubDate("Wed, 02 Dec 2026 08:15:00 GMT"),
        )
        assertEquals(
            epoch(2026, 12, 2, 0, 42, 53),
            FeedDates.parsePubDate("Wed, 02 Dec 2026 00:42:53 +0000"),
        )
        assertEquals(0L, FeedDates.parsePubDate("not a date"))
        assertEquals(0L, FeedDates.parsePubDate(null))
        assertEquals(0L, FeedDates.parsePubDate(""))
    }

    @Test
    fun selectionMergesNewestFirstDedupesAndCapsAtTen() {
        val combined = parse(TestFixtures.BBC_XML, "BBC") + parse(TestFixtures.AJ_XML, "Al Jazeera")
        val top3 = FeedSelection.topN(combined, 3)
        assertEquals(
            listOf(
                "Fixture AJ two: desert railway carries first passengers",
                "Fixture BBC two: storm crosses the coast",
                "Fixture AJ one: river talks enter final round",
            ),
            top3.map { it.headline },
        )
        assertEquals(listOf(1, 2, 3), top3.map { it.order })

        // Duplicate URLs collapse; cap holds at 10.
        val many = (1..15).map { i ->
            Article(
                id = "https://example.org/a$i", headline = "H$i", happened = "", whyItMatters = "",
                impact = "", sourceName = "BBC", sourceUrl = "https://example.org/a$i",
                region = "", field = "", order = 0,
                description = "d", publishedAtMillis = i * 1000L,
            )
        } + many0Duplicate()
        val top = FeedSelection.topN(many, 10)
        assertEquals(10, top.size)
        assertEquals("H15", top.first().headline)
        assertEquals((1..10).toList(), top.map { it.order })
    }

    private fun many0Duplicate(): Article = Article(
        id = "https://example.org/a15", headline = "duplicate of newest", happened = "",
        whyItMatters = "", impact = "", sourceName = "BBC",
        sourceUrl = "https://example.org/a15", region = "", field = "", order = 0,
        description = "d", publishedAtMillis = 999_000L,
    )

    @Test
    fun feedCacheRoundTrips() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-feed").toFile()
        val file = File(dir, "feed.json")
        val items = FeedSelection.topN(
            parse(TestFixtures.BBC_XML, "BBC") + parse(TestFixtures.AJ_XML, "Al Jazeera"),
        )
        FeedCache(file).save(items, 123456789L)
        val loaded = FeedCache(file).load()
        assertTrue(loaded != null)
        assertEquals(123456789L, loaded!!.fetchedAtMillis)
        assertEquals(items.map { it.id }, loaded.articles.map { it.id })
        assertEquals(items.map { it.headline }, loaded.articles.map { it.headline })
        assertEquals(items.map { it.publishedAtMillis }, loaded.articles.map { it.publishedAtMillis })
        // Thumbnail URLs survive the feed cache too (offline re-display).
        assertEquals(items.map { it.thumbnailUrl }, loaded.articles.map { it.thumbnailUrl })
        dir.deleteRecursively()
    }

    @Test
    fun savedRssArticleSurvivesLeavingTheFeed() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-save").toFile()
        val file = File(dir, "world-news.json")
        val bundles = SampleData.bundles(LocalDate.of(2026, 12, 2))
        val rss = FeedSelection.topN(parse(TestFixtures.AJ_XML, "Al Jazeera"))
        val library = NewsLibrary(NewsStore.fromFile(file), bundles)
        library.setLiveBundle(FeedSelection.todayBundle(rss, LocalDate.of(2026, 12, 2)))
        val article = rss.first()
        assertTrue(library.toggleSaved(article, LocalDate.of(2026, 12, 2)))

        // Reload with NO live bundle: the saved RSS article must still
        // resolve (from its stored snapshot) and stay readable.
        val reloaded = NewsLibrary(NewsStore.fromFile(file), bundles)
        assertFalse(reloaded.isLive())
        val saved = reloaded.savedArticles()
        assertEquals(listOf(article.id), saved.map { it.second.id })
        assertEquals(article.headline, saved[0].second.headline)
        assertEquals(article.description, saved[0].second.description)
        assertEquals(article.thumbnailUrl, saved[0].second.thumbnailUrl)

        // A saved article WITH a thumbnail keeps its URL in the snapshot,
        // so the saved screen can keep showing the photo from the cache.
        val bbcArticle = parse(TestFixtures.BBC_XML, "BBC").first()
        assertTrue(bbcArticle.thumbnailUrl.isNotEmpty())
        val library2 = NewsLibrary(NewsStore.fromFile(file), bundles)
        library2.setLiveBundle(
            FeedSelection.todayBundle(listOf(bbcArticle), LocalDate.of(2026, 12, 2)),
        )
        assertTrue(library2.toggleSaved(bbcArticle, LocalDate.of(2026, 12, 2)))
        val reloaded2 = NewsLibrary(NewsStore.fromFile(file), bundles)
        val savedBbc = reloaded2.savedArticles().first { it.second.id == bbcArticle.id }
        assertEquals(bbcArticle.thumbnailUrl, savedBbc.second.thumbnailUrl)
        dir.deleteRecursively()
    }

    @Test
    fun liveFilterNarrowsBySourceNotRegion() {
        val bundles = SampleData.bundles(LocalDate.of(2026, 12, 2))
        val library = NewsLibrary(NewsStore.inMemory(), bundles)
        val combined = FeedSelection.topN(
            parse(TestFixtures.BBC_XML, "BBC") + parse(TestFixtures.AJ_XML, "Al Jazeera"),
        )
        library.setLiveBundle(FeedSelection.todayBundle(combined, LocalDate.of(2026, 12, 2)))
        assertEquals(listOf("BBC", "Al Jazeera"), library.filterOptions())
        assertEquals(6, library.filterToday("すべて").size)
        val bbcOnly = library.filterToday("BBC")
        assertEquals(3, bbcOnly.size)
        assertTrue(bbcOnly.all { it.sourceName == "BBC" })
        val ajOnly = library.filterToday("Al Jazeera")
        assertEquals(3, ajOnly.size)
        assertTrue(ajOnly.all { it.sourceName == "Al Jazeera" })
    }

    @Test
    fun threeSourceMergeAndGuardianFilter() {
        // v0.9: The Guardian joins the same time-ordered merge; selection
        // rules are unchanged (no per-source quota).
        val bundles = SampleData.bundles(LocalDate.of(2026, 12, 2))
        val library = NewsLibrary(NewsStore.inMemory(), bundles)
        val combined = FeedSelection.topN(
            parse(TestFixtures.BBC_XML, "BBC") +
                parse(TestFixtures.AJ_XML, "Al Jazeera") +
                parse(TestFixtures.GUARDIAN_XML, "The Guardian"),
        )
        assertEquals(9, combined.size)
        // The newest item overall is the Guardian's 09:30 one.
        assertEquals("The Guardian", combined.first().sourceName)
        assertEquals(1, combined.first().order)
        // A Guardian article and a BBC article share no URL, so nothing
        // is lost to dedupe; all three sources are represented.
        assertEquals(
            setOf("BBC", "Al Jazeera", "The Guardian"),
            combined.map { it.sourceName }.toSet(),
        )
        library.setLiveBundle(FeedSelection.todayBundle(combined, LocalDate.of(2026, 12, 2)))
        assertEquals(listOf("BBC", "Al Jazeera", "The Guardian"), library.filterOptions())
        val guardianOnly = library.filterToday("The Guardian")
        assertEquals(3, guardianOnly.size)
        assertTrue(guardianOnly.all { it.sourceName == "The Guardian" })
        assertEquals(9, library.filterToday("すべて").size)
    }
}
