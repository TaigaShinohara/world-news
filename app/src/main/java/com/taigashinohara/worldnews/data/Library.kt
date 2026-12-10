package com.taigashinohara.worldnews.data

import java.time.LocalDate

/**
 * Pure logic over the day bundles + the user's own store.
 *
 * Two modes for "today":
 * - Sample mode (v0.1): today's 10 are the first bundled sample day, and the
 *   region filter only ever narrows THAT day's 10 (SPEC_v1: no back door
 *   that pulls articles from outside the day's set).
 * - Live mode (v0.2): today's set is replaced by the latest RSS top-10 via
 *   [setLiveBundle]. RSS items have no region, so the filter honestly
 *   switches to filtering by source (see [Sources]).
 */
class NewsLibrary(
    private val dao: NewsDao,
    private val bundles: List<DayBundle>,
) {
    private var liveBundle: DayBundle? = null

    /** Replace today's set with a live (or cached) RSS bundle; null = samples. */
    fun setLiveBundle(bundle: DayBundle?) {
        liveBundle = bundle
    }

    fun isLive(): Boolean = liveBundle != null

    fun today(): DayBundle = liveBundle ?: bundles.first()

    fun pastDays(): List<DayBundle> = bundles.drop(1)

    fun allDays(): List<DayBundle> = bundles

    /** Regions present in today's 10, in canonical order (sample mode). */
    fun todayRegions(): List<String> {
        val present = today().articles.map { it.region }.toSet()
        return Regions.ORDER.filter { it in present }
    }

    /** Sources present in today's 10, in canonical order (live RSS mode). */
    fun todaySources(): List<String> {
        val present = today().articles.map { it.sourceName }.toSet()
        return Sources.ORDER.filter { it in present }
    }

    /** Filter chips for the current mode: sources when live, regions otherwise. */
    fun filterOptions(): List<String> =
        if (isLive()) todaySources() else todayRegions()

    /**
     * Filter narrows today's 10 only; [Regions.ALL] returns all 10 in order.
     * In live mode [filter] is a source name, otherwise a region name.
     */
    fun filterToday(filter: String): List<Article> {
        val items = today().articles.sortedBy { it.order }
        if (filter == Regions.ALL) return items
        return if (isLive()) {
            items.filter { it.sourceName == filter }
        } else {
            items.filter { it.region == filter }
        }
    }

    fun articleById(id: String): Article? =
        sequenceOf(liveBundle)
            .filterNotNull()
            .plus(bundles.asSequence())
            .flatMap { it.articles.asSequence() }
            .firstOrNull { it.id == id }
            ?: dao.snapshot(id)

    fun isRead(article: Article): Boolean = article.id in dao.readIds()

    fun markRead(article: Article) = dao.markRead(article.id)

    fun isSaved(article: Article): Boolean = dao.isSaved(article.id)

    /** Active saving only (SPEC_v1). Returns the new saved state. */
    fun toggleSaved(article: Article, today: LocalDate = LocalDate.now()): Boolean {
        return if (dao.isSaved(article.id)) {
            dao.unsave(article.id)
            false
        } else {
            // RSS items are not in the bundles: keep a content snapshot so a
            // saved live article survives later feed refreshes.
            dao.save(article.id, today.toString(), if (article.isRss) article else null)
            true
        }
    }

    /** Saved articles, newest saved date first; unknown ids are skipped. */
    fun savedArticles(): List<Pair<SavedEntry, Article>> =
        dao.saved().mapNotNull { entry -> articleById(entry.articleId)?.let { entry to it } }
}
