package com.taigashinohara.worldnews.data

/**
 * One news item.
 *
 * Two shapes share this model:
 * - Bundled samples (v0.1): headline + the fixed 3 lines
 *   (起きたこと／なぜ大事／影響) + source, [description] empty.
 * - Live RSS items (v0.2): headline (verbatim) + source + [publishedAtMillis]
 *   + [description] (the feed's own excerpt, verbatim). The 3 summary lines
 *   stay EMPTY for RSS items — no summary is generated, and the UI must
 *   never present the excerpt as if it were the 3-line summary.
 */
data class Article(
    val id: String,
    val headline: String,
    val happened: String,
    val whyItMatters: String,
    val impact: String,
    val sourceName: String,
    val sourceUrl: String,
    val region: String,
    val field: String,
    val order: Int,
    val description: String = "",
    val publishedAtMillis: Long = 0L,
    /**
     * Thumbnail image URL exactly as published by the feed itself
     * (v0.8: BBC's <media:thumbnail>; empty when the feed ships no image
     * element for the item — Al Jazeera's feed ships none at all).
     * Never scraped from the article page.
     */
    val thumbnailUrl: String = "",
) {
    /** True for live-RSS items (excerpt instead of the 3-line summary). */
    val isRss: Boolean get() = description.isNotBlank()
}

/** One day's set of 10. [date] is an ISO local date (yyyy-MM-dd). */
data class DayBundle(
    val date: String,
    val articles: List<Article>,
)

object Regions {
    const val ALL = "すべて"
    val ORDER = listOf("北米", "欧州", "アジア", "中東", "アフリカ", "南米", "オセアニア")
}

/**
 * Filter for the today screen. The bundled samples carry a region per item,
 * so they filter by region. Live RSS items carry NO region (the feeds do not
 * provide one), so in live mode the filter honestly switches to filtering
 * by source instead of pretending a region exists.
 */
object Sources {
    const val ALL = Regions.ALL
    val ORDER = listOf("BBC", "Al Jazeera", "The Guardian")
}
