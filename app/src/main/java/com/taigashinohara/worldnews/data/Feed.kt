package com.taigashinohara.worldnews.data

import android.content.Context
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import org.json.JSONArray
import org.json.JSONObject
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/*
 * Live RSS delivery (v0.2, the user's choice: "RSS only, no summaries,
 * first"). Official first-party feeds only — no scraping, no aggregator
 * feeds (the concept's "direct from primary sources" pillar):
 *   BBC World    https://feeds.bbci.co.uk/news/world/rss.xml
 *   Al Jazeera   https://www.aljazeera.com/xml/rss/all.xml
 *   The Guardian https://www.theguardian.com/world/rss  (added v0.9)
 * (RESEARCH_feed_v1.md verified BBC/AJ live on 2026-12-02; Reuters/AP no
 * longer offer free official RSS. The Guardian was measured live on
 * 2026-12-05: HTTP 200, 45 items, EVERY item carrying three
 * <media:content> image variants — adopted at the user's request for a
 * third source that ships photos, since Al Jazeera's feed ships none.)
 *
 * NO summary is generated anywhere here: an item keeps the feed's headline
 * verbatim, its source, its publication time, and the feed's own
 * description excerpt verbatim. The 3 summary lines stay empty.
 */

object FeedSources {
    data class Feed(val sourceName: String, val url: String)

    val BBC = Feed("BBC", "https://feeds.bbci.co.uk/news/world/rss.xml")
    val AL_JAZEERA = Feed("Al Jazeera", "https://www.aljazeera.com/xml/rss/all.xml")
    val GUARDIAN = Feed("The Guardian", "https://www.theguardian.com/world/rss")
    val ALL = listOf(BBC, AL_JAZEERA, GUARDIAN)
}

/** RSS pubDate parsing (RFC-1123, e.g. "Tue, 02 Dec 2026 09:00:00 GMT" / "+0000"). */
object FeedDates {
    private val formatters = listOf(
        DateTimeFormatter.RFC_1123_DATE_TIME,
        DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss Z", java.util.Locale.ENGLISH),
        DateTimeFormatter.ISO_OFFSET_DATE_TIME,
    )

    /** Epoch millis, or 0 when the date is missing/unparseable. */
    fun parsePubDate(raw: String?): Long {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return 0L
        for (f in formatters) {
            try {
                return ZonedDateTime.parse(text, f).toInstant().toEpochMilli()
            } catch (_: Exception) {
                // try the next format
            }
        }
        return 0L
    }
}

/**
 * RSS 2.0 parser for the BBC / Al Jazeera shapes. Pure pull parsing over
 * <item> elements; unknown tags (category, …) are skipped.
 *
 * Thumbnails (v0.8, measured live 2026-12-05, one fetch per feed):
 * - BBC World: EVERY item (32/32) carries
 *   <media:thumbnail width="240" height="134" url="https://ichef.bbci.co.uk/…"/>
 * - Al Jazeera: NO image element at all (25 items checked: no
 *   media:thumbnail, no media:content, no <enclosure>, no <img> in the
 *   description) — AJ articles therefore always get the pixel-art
 *   placeholder in the UI.
 * - The Guardian (v0.9, measured live 2026-12-05): EVERY item (45/45)
 *   carries three <media:content> variants of the same photo (widths
 *   140/460/700, no type/medium attributes). The parser keeps the best
 *   size fit (widest up to 700px) instead of blindly taking the first.
 * The parser still accepts media:content (image type) and image
 * enclosures generically, so a feed that starts shipping them is picked
 * up without a code change. Only feed-published elements are used;
 * article pages are never scraped for images.
 */
object RssParser {

    fun parse(input: InputStream, sourceName: String): List<Article> {
        val factory = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }
        val parser = factory.newPullParser()
        parser.setInput(input, null)

        val items = mutableListOf<Article>()
        var event = parser.eventType
        var inItem = false
        var title = ""
        var link = ""
        var description = ""
        var pubDate = ""
        var thumbMediaContent = ""
        var thumbMediaContentScore = -1
        var thumbMediaThumbnail = ""
        var thumbEnclosure = ""
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "item" -> {
                        inItem = true
                        title = ""; link = ""; description = ""; pubDate = ""
                        thumbMediaContent = ""; thumbMediaContentScore = -1
                        thumbMediaThumbnail = ""; thumbEnclosure = ""
                    }
                    "title" -> if (inItem) title = parser.nextText().trim()
                    "link" -> if (inItem && link.isEmpty()) link = parser.nextText().trim()
                    "description" -> if (inItem) description = cleanExcerpt(parser.nextText())
                    "pubDate" -> if (inItem) pubDate = parser.nextText().trim()
                    // Feed-published image elements only (v0.8). These are
                    // empty elements: the URL lives in the attributes.
                    "media:thumbnail" -> if (inItem && thumbMediaThumbnail.isEmpty()) {
                        thumbMediaThumbnail =
                            parser.getAttributeValue(null, "url")?.trim().orEmpty()
                    }
                    "media:content" -> if (inItem) {
                        val type = parser.getAttributeValue(null, "type")?.trim().orEmpty()
                        val medium = parser.getAttributeValue(null, "medium")?.trim().orEmpty()
                        if (type.isEmpty() || type.startsWith("image") || medium == "image") {
                            val url = parser.getAttributeValue(null, "url")?.trim().orEmpty()
                            if (url.isNotEmpty()) {
                                // A feed may publish several sizes of the
                                // same photo (The Guardian: 140/460/700).
                                // Keep the best fit: the widest variant up
                                // to 700px; width-less entries score 0 and
                                // only the first one is kept.
                                val w = parser.getAttributeValue(null, "width")
                                    ?.trim()?.toIntOrNull() ?: 0
                                val score = when {
                                    w <= 0 -> 0
                                    w <= 700 -> w
                                    else -> maxOf(0, 1400 - w)
                                }
                                if (thumbMediaContent.isEmpty() || score > thumbMediaContentScore) {
                                    thumbMediaContent = url
                                    thumbMediaContentScore = score
                                }
                            }
                        }
                    }
                    "enclosure" -> if (inItem && thumbEnclosure.isEmpty()) {
                        val type = parser.getAttributeValue(null, "type")?.trim().orEmpty()
                        if (type.startsWith("image")) {
                            thumbEnclosure =
                                parser.getAttributeValue(null, "url")?.trim().orEmpty()
                        }
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "item" && inItem) {
                    inItem = false
                    if (title.isNotEmpty() && link.isNotEmpty()) {
                        items += Article(
                            // The article URL is the stable id (save/read keys).
                            id = link,
                            headline = title,
                            happened = "",
                            whyItMatters = "",
                            impact = "",
                            sourceName = sourceName,
                            sourceUrl = link,
                            region = "",
                            field = "",
                            order = 0,
                            description = description,
                            publishedAtMillis = FeedDates.parsePubDate(pubDate),
                            // Prefer the full image (media:content) over the
                            // small thumbnail; enclosures are the last resort.
                            thumbnailUrl = thumbMediaContent
                                .ifEmpty { thumbMediaThumbnail }
                                .ifEmpty { thumbEnclosure },
                        )
                    }
                }
            }
            event = parser.next()
        }
        return items
    }

    /**
     * Feeds mostly ship plain text; strip any HTML tags defensively.
     * Al Jazeera double-encodes apostrophes inside CDATA (&#039;), which the
     * XML parser leaves literal, so common entities are decoded here too.
     */
    fun cleanExcerpt(raw: String): String =
        raw.replace(Regex("<[^>]+>"), " ")
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace(Regex("\\s+"), " ")
            .trim()
}

/** Merge all feeds, newest first, dedupe by article URL, keep the top N. */
object FeedSelection {
    fun topN(articles: List<Article>, n: Int = 10): List<Article> =
        articles
            .distinctBy { it.sourceUrl }
            .sortedByDescending { it.publishedAtMillis }
            .take(n)
            .mapIndexed { i, a -> a.copy(order = i + 1) }

    /** Today's bundle (dated today) from an already-selected top-10 list. */
    fun todayBundle(articles: List<Article>, today: LocalDate = LocalDate.now()): DayBundle =
        DayBundle(today.toString(), articles)
}

/** Fetches and merges the configured feeds. Implementations may throw. */
interface FeedFetcher {
    /**
     * Combined, time-ordered top 10 across all feeds.
     * A single feed failing is tolerated (the other feed's items are used);
     * throws only when nothing could be fetched at all.
     */
    fun fetchTop10(): List<Article>
}

/** Real fetcher: plain HTTPS GET of the official RSS URLs, nothing else. */
class HttpFeedFetcher(
    private val feeds: List<FeedSources.Feed> = FeedSources.ALL,
    private val timeoutMs: Int = 12_000,
) : FeedFetcher {

    override fun fetchTop10(): List<Article> {
        val all = mutableListOf<Article>()
        var lastError: Exception? = null
        for (feed in feeds) {
            try {
                all += fetchFeed(feed)
            } catch (e: Exception) {
                lastError = e
            }
        }
        if (all.isEmpty()) throw lastError ?: IllegalStateException("no feed items")
        return FeedSelection.topN(all, 10)
    }

    private fun fetchFeed(feed: FeedSources.Feed): List<Article> {
        val conn = (URL(feed.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "WorldNews/0.2 (RSS reader)")
            setRequestProperty("Accept", "application/rss+xml, application/xml, text/xml")
        }
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) {
                throw IllegalStateException("${feed.sourceName}: HTTP ${conn.responseCode}")
            }
            return conn.inputStream.use { RssParser.parse(it, feed.sourceName) }
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * On-device cache of the last successfully fetched top-10, so an offline
 * launch (or a failed refresh) can still show real articles — clearly
 * labelled as the previous fetch — instead of falling back to samples.
 */
data class CachedFeed(
    val fetchedAtMillis: Long,
    val articles: List<Article>,
)

class FeedCache(private val file: File?) {

    @Synchronized
    fun load(): CachedFeed? {
        val f = file ?: return null
        if (!f.exists()) return null
        return try {
            val root = JSONObject(f.readText())
            val arr = root.getJSONArray("articles")
            val items = (0 until arr.length()).map { ArticleJson.fromJson(arr.getJSONObject(it)) }
            if (items.isEmpty()) null else CachedFeed(root.getLong("fetchedAtMillis"), items)
        } catch (_: Exception) {
            null
        }
    }

    @Synchronized
    fun save(articles: List<Article>, fetchedAtMillis: Long) {
        val f = file ?: return
        try {
            f.parentFile?.mkdirs()
            val root = JSONObject()
                .put("fetchedAtMillis", fetchedAtMillis)
                .put("articles", JSONArray().apply { articles.forEach { put(ArticleJson.toJson(it)) } })
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(f)
        } catch (_: Exception) {
            // Cache is best-effort; the in-memory state is unaffected.
        }
    }
}

object FeedCacheStore {
    fun create(context: Context): FeedCache =
        FeedCache(File(context.applicationContext.filesDir, "world-news-feed.json"))

    fun inMemory(): FeedCache = FeedCache(null)

    fun fromFile(file: File): FeedCache = FeedCache(file)
}
