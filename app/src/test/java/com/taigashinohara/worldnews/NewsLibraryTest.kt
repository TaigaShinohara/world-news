package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.data.NewsLibrary
import com.taigashinohara.worldnews.data.NewsStore
import com.taigashinohara.worldnews.data.Regions
import com.taigashinohara.worldnews.data.SampleData
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Pure logic over the bundled sample bundles (SPEC_v1 rules). */
class NewsLibraryLogicTest {

    private val bundles = SampleData.bundles(LocalDate.of(2026, 12, 2))
    private val library = NewsLibrary(NewsStore.inMemory(), bundles)

    @Test
    fun threeDaysOfTen_each() {
        assertEquals(3, bundles.size)
        bundles.forEach { assertEquals("day ${it.date} has 10", 10, it.articles.size) }
        assertEquals("2026-12-02", library.today().date)
        assertEquals(2, library.pastDays().size)
    }

    @Test
    fun everyArticleHasThreeLinesAndSource_andIsMarkedSample() {
        bundles.flatMap { it.articles }.forEach { a ->
            assertTrue(a.headline.contains("サンプル"))
            assertTrue(a.happened.isNotBlank())
            assertTrue(a.whyItMatters.isNotBlank())
            assertTrue(a.impact.isNotBlank())
            assertTrue(a.sourceName.isNotBlank())
            assertTrue(a.sourceUrl.isNotBlank())
        }
    }

    @Test
    fun filterNarrowsTodaysTenOnly() {
        val all = library.filterToday(Regions.ALL)
        assertEquals(10, all.size)
        assertEquals((1..10).toList(), all.map { it.order })
        val todayIds = library.today().articles.map { it.id }.toSet()
        library.todayRegions().forEach { region ->
            val filtered = library.filterToday(region)
            assertTrue(filtered.isNotEmpty())
            assertTrue(filtered.all { it.region == region })
            assertTrue("filter must not pull from other days", filtered.all { it.id in todayIds })
        }
    }

    @Test
    fun saveToggleAndReadMark() {
        val article = library.today().articles.first()
        assertFalse(library.isSaved(article))
        assertTrue(library.toggleSaved(article, LocalDate.of(2026, 12, 2)))
        assertTrue(library.isSaved(article))
        assertEquals(listOf(article.id), library.savedArticles().map { it.second.id })
        assertFalse(library.toggleSaved(article, LocalDate.of(2026, 12, 2)))
        assertTrue(library.savedArticles().isEmpty())

        assertFalse(library.isRead(article))
        library.markRead(article)
        assertTrue(library.isRead(article))
    }
}

/** Persistence: saved + read survive a store reload (JSON file round-trip). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class NewsStorePersistenceTest {

    @Test
    fun savedAndReadSurviveReload() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-test").toFile()
        val file = File(dir, "world-news.json")
        val bundles = SampleData.bundles(LocalDate.of(2026, 12, 2))
        val first = NewsLibrary(NewsStore.fromFile(file), bundles)
        val a1 = first.today().articles[0]
        val a2 = first.pastDays()[0].articles[3]
        first.toggleSaved(a1, LocalDate.of(2026, 12, 2))
        first.toggleSaved(a2, LocalDate.of(2026, 12, 1))
        first.markRead(a1)

        val reloaded = NewsLibrary(NewsStore.fromFile(file), bundles)
        assertTrue(reloaded.isSaved(a1))
        assertTrue(reloaded.isSaved(a2))
        assertTrue(reloaded.isRead(a1))
        // Saved list is newest saved date first.
        assertEquals(listOf(a1.id, a2.id), reloaded.savedArticles().map { it.second.id })
        dir.deleteRecursively()
    }
}
