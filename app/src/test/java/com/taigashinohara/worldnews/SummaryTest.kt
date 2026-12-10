package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.data.Article
import com.taigashinohara.worldnews.data.Summary
import com.taigashinohara.worldnews.data.SummaryModelState
import com.taigashinohara.worldnews.data.SummaryParseStage
import com.taigashinohara.worldnews.data.SummaryParser
import com.taigashinohara.worldnews.data.SummaryPrompts
import com.taigashinohara.worldnews.data.SummaryStore
import com.taigashinohara.worldnews.ui.SummaryUiState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Summary cache persistence (JSON file round-trip). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SummaryCacheTest {

    @Test
    fun summariesSurviveReload() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-sum").toFile()
        val file = File(dir, "world-news-summaries.json")
        val cache = SummaryStore.fromFile(file)
        cache.put("https://example.org/a1", Summary("起きた1", "大事1", "影響1"))
        cache.put("https://example.org/a2", Summary("起きた2", "", ""))

        val reloaded = SummaryStore.fromFile(file)
        assertEquals(Summary("起きた1", "大事1", "影響1"), reloaded.get("https://example.org/a1"))
        assertEquals(Summary("起きた2", "", ""), reloaded.get("https://example.org/a2"))
        assertNull(reloaded.get("https://example.org/none"))
        assertEquals(2, reloaded.all().size)
        dir.deleteRecursively()
    }

    @Test
    fun preV2CacheEntriesAreDropped() {
        // A v0.11-era file (no format version, Japanese in/out
        // pipeline) must not leak its entries into the v0.12 pipeline.
        val dir = java.nio.file.Files.createTempDirectory("worldnews-sum-old").toFile()
        val file = File(dir, "world-news-summaries.json")
        file.writeText(
            """{"summaries":{"https://example.org/old":{"h":"旧1","w":"旧2","i":"旧3"}}}""",
        )
        val cache = SummaryStore.fromFile(file)
        assertNull(cache.get("https://example.org/old"))
        assertTrue(cache.all().isEmpty())
        // New writes are stamped with the current version and reload.
        cache.put("https://example.org/new", Summary("新1", "新2", "新3"))
        val reloaded = SummaryStore.fromFile(file)
        assertEquals(Summary("新1", "新2", "新3"), reloaded.get("https://example.org/new"))
        assertNull(reloaded.get("https://example.org/old"))
        dir.deleteRecursively()
    }
}

/** Failure-diagnostics preservation (v0.13, JSON file round-trip). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SummaryDiagnosticsTest {

    @Test
    fun diagnosticsSurviveReloadWithDetailCapped() {
        val dir = java.nio.file.Files.createTempDirectory("worldnews-diag").toFile()
        val file = File(dir, "world-news-summary-diagnostics.json")
        val store = com.taigashinohara.worldnews.data.SummaryDiagnosticsStore.fromFile(file)
        store.record(
            "https://example.org/a1",
            com.taigashinohara.worldnews.data.SummaryFailure.GENERATION_ERROR,
            "GenAiException: " + "x".repeat(1000),
        )
        store.record(
            "https://example.org/a2",
            com.taigashinohara.worldnews.data.SummaryFailure.PARSE_ERROR,
            null,
        )
        val reloaded = com.taigashinohara.worldnews.data.SummaryDiagnosticsStore.fromFile(file)
        val a1 = reloaded.lastFor("https://example.org/a1")
        assertEquals(
            com.taigashinohara.worldnews.data.SummaryFailure.GENERATION_ERROR,
            a1?.failure,
        )
        assertEquals(
            com.taigashinohara.worldnews.data.SummaryDiagnostics.MAX_DETAIL_CHARS,
            a1?.detail?.length,
        )
        assertTrue(a1!!.detail.startsWith("GenAiException:"))
        // A missing detail is still recorded, honestly marked.
        assertEquals("(詳細なし)", reloaded.lastFor("https://example.org/a2")?.detail)
        assertEquals(
            a1.detail,
            reloaded.detailsByArticle()["https://example.org/a1"],
        )
        dir.deleteRecursively()
    }

    @Test
    fun diagnosticsKeepLatestPerArticleAndEvictBeyondCap() {
        val store = com.taigashinohara.worldnews.data.SummaryDiagnosticsStore.inMemory()
        store.record("id-x", com.taigashinohara.worldnews.data.SummaryFailure.PARSE_ERROR, "first")
        store.record("id-x", com.taigashinohara.worldnews.data.SummaryFailure.GENERATION_ERROR, "second")
        assertEquals("second", store.lastFor("id-x")?.detail)
        repeat(com.taigashinohara.worldnews.data.SummaryDiagnostics.MAX_RECORDS + 5) { i ->
            store.record("id-$i", com.taigashinohara.worldnews.data.SummaryFailure.PARSE_ERROR, "d$i")
        }
        assertEquals(
            com.taigashinohara.worldnews.data.SummaryDiagnostics.MAX_RECORDS,
            store.all().size,
        )
        assertNull(store.lastFor("id-x"))
    }

    @Test
    fun parseStageNotesSurviveReload() {
        // v0.14: which parser stage produced a summary is recorded
        // in the same diagnostics file ("parsed via sentences").
        val dir = java.nio.file.Files.createTempDirectory("worldnews-diag-stage").toFile()
        val file = File(dir, "world-news-summary-diagnostics.json")
        val store = com.taigashinohara.worldnews.data.SummaryDiagnosticsStore.fromFile(file)
        store.recordParseStage(
            "https://example.org/a1",
            com.taigashinohara.worldnews.data.SummaryParseStage.SENTENCES,
        )
        store.recordParseStage(
            "https://example.org/a2",
            com.taigashinohara.worldnews.data.SummaryParseStage.LABELS,
        )
        val reloaded = com.taigashinohara.worldnews.data.SummaryDiagnosticsStore.fromFile(file)
        assertEquals("parsed via sentences", reloaded.parseStageFor("https://example.org/a1"))
        assertEquals("parsed via labels", reloaded.parseStageFor("https://example.org/a2"))
        assertNull(reloaded.parseStageFor("https://example.org/none"))
        assertEquals(
            "parsed via sentences",
            reloaded.parseStagesByArticle()["https://example.org/a1"],
        )
        dir.deleteRecursively()
    }

    @Test
    fun detailOfFormatsClassAndMessage() {
        val detail = com.taigashinohara.worldnews.data.SummaryDiagnostics.detailOf(
            IllegalStateException("boom"),
        )
        assertEquals("IllegalStateException: boom", detail)
    }
}

/** Prompt building + output parsing + display selection (pure JVM). */
class SummaryLogicTest {

    @Test
    fun promptIsEnglishAndCarriesHeadlineExcerptAndCapsLongInput() {
        // v0.12: the prompt is English end to end (Nano is
        // English-first); the Japanese lines are produced afterwards
        // by the translation layer, not by the prompt.
        val prompt = SummaryPrompts.build("Headline X", "Excerpt Y")
        assertTrue(prompt.contains("Headline X"))
        assertTrue(prompt.contains("Excerpt Y"))
        assertTrue(prompt.contains("What happened"))
        assertTrue(prompt.contains("Why it matters"))
        assertTrue(prompt.contains("Impact"))
        val long = SummaryPrompts.build("h", "a".repeat(5000))
        assertTrue("description is capped", long.length < 3000)
    }

    @Test
    fun parsesEnglishThreeLines() {
        val raw = """
            What happened: A train carried passengers for the first time
            Why it matters: It changes regional transport
            Impact: Limited direct impact on readers in Japan
        """.trimIndent()
        assertEquals(
            Summary(
                "A train carried passengers for the first time",
                "It changes regional transport",
                "Limited direct impact on readers in Japan",
            ),
            SummaryParser.parse(raw),
        )
    }

    @Test
    fun parsesEnglishInlineBlobAndLowerCaseLabels() {
        val raw = "what happened: They reached an agreement. " +
            "why it matters: It is the first deal. impact: Limited."
        val parsed = SummaryParser.parse(raw)
        assertEquals("They reached an agreement.", parsed?.happened)
        assertEquals("It is the first deal.", parsed?.whyItMatters)
        assertEquals("Limited.", parsed?.impact)
    }

    @Test
    fun parsesStandardThreeLines() {
        val raw = """
            起きたこと: 列車が初めて乗客を運んだ
            なぜ大事: 地域の交通が変わるから
            影響: 日本の読者には直接の影響は小さい
        """.trimIndent()
        assertEquals(
            Summary("列車が初めて乗客を運んだ", "地域の交通が変わるから", "日本の読者には直接の影響は小さい"),
            SummaryParser.parse(raw),
        )
    }

    @Test
    fun parsesFullWidthColonsBulletsAndNumbers() {
        val raw = """
            - **起きたこと**：嵐で打ち上げが延期された
            2. なぜ大事： 計画全体に遅れが出る
            ・影響：読み取れない
        """.trimIndent()
        val parsed = SummaryParser.parse(raw)
        assertEquals("嵐で打ち上げが延期された", parsed?.happened)
        assertEquals("計画全体に遅れが出る", parsed?.whyItMatters)
        assertEquals("読み取れない", parsed?.impact)
    }

    @Test
    fun missingLineStaysBlankAndIsNotShown() {
        val raw = "起きたこと: 何か起きた\nなぜ大事: 大事だから"
        val parsed = SummaryParser.parse(raw)
        assertEquals(Summary("何か起きた", "大事だから", ""), parsed)
        assertEquals(2, parsed!!.presentLines().size)
        assertEquals("起きたこと", parsed.presentLines()[0].first)
    }

    @Test
    fun parsesInlineBlob() {
        val raw = "起きたこと: 合意に達した。なぜ大事: 初の合意だから。影響: 限定的。"
        val parsed = SummaryParser.parse(raw)
        assertEquals("合意に達した。", parsed?.happened)
        assertEquals("初の合意だから。", parsed?.whyItMatters)
        assertEquals("限定的。", parsed?.impact)
    }

    @Test
    fun promptAsksForNumberedLines() {
        // v0.14: the numbered shape is the parser's most reliable
        // target; the labels ride inside each numbered line.
        val prompt = SummaryPrompts.build("Headline X", "Excerpt Y")
        assertTrue(prompt.contains("1. What happened"))
        assertTrue(prompt.contains("2. Why it matters"))
        assertTrue(prompt.contains("3. Impact"))
    }

    @Test
    fun numberedLinesWithLabelsParseViaLabels() {
        val raw = """
            1. What happened: A copper mine was attacked
            2. Why it matters: It raises espionage concerns
            3. Impact: Limited direct impact on readers in Japan
        """.trimIndent()
        val result = SummaryParser.parseDetailed(raw)
        assertEquals(SummaryParseStage.LABELS, result?.stage)
        assertEquals("A copper mine was attacked", result?.summary?.happened)
        assertEquals("It raises espionage concerns", result?.summary?.whyItMatters)
        assertEquals(
            "Limited direct impact on readers in Japan",
            result?.summary?.impact,
        )
    }

    @Test
    fun parsesJsonOutput() {
        val raw = """
            Here you go:
            {"happened": "A mine was attacked", "why_it_matters": "Espionage concerns grow", "impact": "Limited"}
        """.trimIndent()
        val result = SummaryParser.parseDetailed(raw)
        assertEquals(SummaryParseStage.JSON, result?.stage)
        assertEquals("A mine was attacked", result?.summary?.happened)
        assertEquals("Espionage concerns grow", result?.summary?.whyItMatters)
        assertEquals("Limited", result?.summary?.impact)
    }

    @Test
    fun parsesNumberedLinesWithoutLabels() {
        val raw = """
            1. A copper mine was attacked overnight
            2. It raises serious espionage concerns
            3. The impact on Japan is limited
        """.trimIndent()
        val result = SummaryParser.parseDetailed(raw)
        assertEquals(SummaryParseStage.NUMBERED, result?.stage)
        assertEquals("A copper mine was attacked overnight", result?.summary?.happened)
        assertEquals("It raises serious espionage concerns", result?.summary?.whyItMatters)
        assertEquals("The impact on Japan is limited", result?.summary?.impact)
    }

    @Test
    fun parsesBulletedLinesWithoutLabels() {
        val raw = """
            - A copper mine was attacked overnight
            - It raises serious espionage concerns
            - The impact on Japan is limited
        """.trimIndent()
        val result = SummaryParser.parseDetailed(raw)
        assertEquals(SummaryParseStage.NUMBERED, result?.stage)
        assertEquals("A copper mine was attacked overnight", result?.summary?.happened)
        assertEquals("It raises serious espionage concerns", result?.summary?.whyItMatters)
        assertEquals("The impact on Japan is limited", result?.summary?.impact)
    }

    @Test
    fun deviceProseOutputParsesViaSentences() {
        // Fixture: the actual on-device output captured 2026-12-07
        // in the v0.13 診断 line. The model ignored the requested
        // label format and answered in plain prose, and the
        // label-strict parser discarded ALL of it. The preserved
        // snippet was capped mid-second-sentence ("…espionage and
        // cr"); the second sentence is completed here — what the
        // test pins is that this prose yields exactly 2 lines via
        // the sentence stage, in order, with no invented 3rd line.
        val raw = "Pakistan has accused India's spy agency of orchestrating " +
            "an attack on a copper mine. This incident raises serious " +
            "concerns about espionage and cross-border crime."
        val result = SummaryParser.parseDetailed(raw)
        assertEquals(SummaryParseStage.SENTENCES, result?.stage)
        assertEquals(
            "Pakistan has accused India's spy agency of orchestrating an attack on a copper mine.",
            result?.summary?.happened,
        )
        assertEquals(
            "This incident raises serious concerns about espionage and cross-border crime.",
            result?.summary?.whyItMatters,
        )
        assertEquals("", result?.summary?.impact)
        assertEquals(2, result?.summary?.presentLines()?.size)
    }

    @Test
    fun proseWithThreeSentencesFillsAllLines() {
        val raw = "A dam burst after heavy rain. Thousands of residents " +
            "were evacuated. Japan has offered emergency aid to the region."
        val result = SummaryParser.parseDetailed(raw)
        assertEquals(SummaryParseStage.SENTENCES, result?.stage)
        assertEquals("A dam burst after heavy rain.", result?.summary?.happened)
        assertEquals(
            "Thousands of residents were evacuated.",
            result?.summary?.whyItMatters,
        )
        assertEquals(
            "Japan has offered emergency aid to the region.",
            result?.summary?.impact,
        )
    }

    @Test
    fun singleProseSentenceIsNotASummary() {
        // The sentence fallback needs at least 2 sentences: a lone
        // sentence (or a lead-in) must not be dressed up as a
        // 3-line summary.
        assertNull(SummaryParser.parseDetailed("Just one sentence about something."))
        assertNull(SummaryParser.parse("Just one sentence about something."))
        assertNull(SummaryParser.parse("Here is a summary of the article."))
    }

    @Test
    fun garbageAndEmptyProduceNoSummary() {
        assertNull(SummaryParser.parse(null))
        assertNull(SummaryParser.parse(""))
        assertNull(SummaryParser.parse("ラベルなしの文章だけがここにある"))
        assertNull(SummaryParser.parse("起きたこと: \nなぜ大事: \n影響: "))
    }

    @Test
    fun fakeSummarizerContract() {
        val fake = FakeSummarizer(
            failIfContains = setOf("bad"),
            parseFailIfContains = setOf("garbled"),
        )
        var ok: com.taigashinohara.worldnews.data.SummaryOutcome? = null
        fake.summarize("good headline", "excerpt") { ok = it }
        val success = ok as com.taigashinohara.worldnews.data.SummaryOutcome.Success
        // Success lines are English (the activity translates them).
        assertEquals("What happened EN: good headline", success.summary.happened)
        var genFail: com.taigashinohara.worldnews.data.SummaryOutcome? = null
        fake.summarize("bad headline", "excerpt") { genFail = it }
        assertEquals(
            com.taigashinohara.worldnews.data.SummaryOutcome.Failed(
                com.taigashinohara.worldnews.data.SummaryFailure.GENERATION_ERROR,
            ),
            genFail,
        )
        var parseFail: com.taigashinohara.worldnews.data.SummaryOutcome? = null
        fake.summarize("garbled headline", "excerpt") { parseFail = it }
        assertEquals(
            com.taigashinohara.worldnews.data.SummaryOutcome.Failed(
                com.taigashinohara.worldnews.data.SummaryFailure.PARSE_ERROR,
            ),
            parseFail,
        )
        assertEquals(3, fake.summarizeCalls)
    }

    @Test
    fun excerptBudgetShrinksPerParseRound() {
        // v0.13 (guide): a parse failure regenerates with a smaller
        // excerpt budget each round.
        assertEquals(1200, SummaryPrompts.excerptBudget(0))
        assertEquals(600, SummaryPrompts.excerptBudget(1))
        assertEquals(300, SummaryPrompts.excerptBudget(2))
        assertEquals(300, SummaryPrompts.excerptBudget(5))
        val excerpt = "a".repeat(5000)
        assertTrue(SummaryPrompts.build("h", excerpt).length < 3000)
        assertTrue(
            "round budget caps the excerpt",
            SummaryPrompts.build("h", excerpt, excerptChars = 300).length < 1500,
        )
        assertTrue(
            "budget never exceeds the hard cap",
            SummaryPrompts.build("h", excerpt, excerptChars = 99999).length < 3000,
        )
    }

    @Test
    fun estimatedInputTokensStayUnderCeilingForCappedInputs() {
        // v0.13 (guide): the input-token ceiling is checked, and the
        // excerpt caps keep any real prompt far below it.
        val tokens = SummaryPrompts.estimatedInputTokens(
            "h".repeat(100), "a".repeat(SummaryPrompts.MAX_DESCRIPTION_CHARS),
        )
        assertTrue("capped input under ceiling: $tokens", tokens < SummaryPrompts.MAX_INPUT_TOKENS)
        // ASCII estimates at ~4 chars/token; non-ASCII at ~1/token.
        assertTrue(SummaryPrompts.estimatedInputTokens("", "aaaa") in 1..2)
        assertEquals(10, SummaryPrompts.estimatedInputTokens("", "あ".repeat(10)))
    }

    @Test
    fun fakeSummarizerCarriesFailureDetail() {
        val fake = FakeSummarizer(
            failIfContains = setOf("bad"),
            failureDetail = "GenAiException: simulated boom",
        )
        var outcome: com.taigashinohara.worldnews.data.SummaryOutcome? = null
        fake.summarize("bad headline", "excerpt") { outcome = it }
        val failed = outcome as com.taigashinohara.worldnews.data.SummaryOutcome.Failed
        assertEquals(
            com.taigashinohara.worldnews.data.SummaryFailure.GENERATION_ERROR,
            failed.reason,
        )
        assertEquals("GenAiException: simulated boom", failed.detail)
    }

    @Test
    fun fakeSummarizerDownloadFlow() {
        val fake = FakeSummarizer(state = SummaryModelState.DOWNLOADABLE)
        var result: Boolean? = null
        fake.downloadModel { result = it }
        assertEquals(true, result)
        assertEquals(SummaryModelState.AVAILABLE, fake.currentState())

        val failing = FakeSummarizer(
            state = SummaryModelState.DOWNLOADABLE, downloadSucceeds = false,
        )
        var result2: Boolean? = null
        failing.downloadModel { result2 = it }
        assertEquals(false, result2)
        assertEquals(SummaryModelState.FAILED, failing.currentState())
    }

    private fun rssArticle(id: String) = Article(
        id = id,
        headline = "English headline",
        happened = "",
        whyItMatters = "",
        impact = "",
        sourceName = "BBC",
        sourceUrl = id,
        region = "",
        field = "",
        order = 1,
        description = "English excerpt",
        publishedAtMillis = 1L,
    )

    private fun sampleArticle(id: String) = Article(
        id = id,
        headline = "日本語の見出し",
        happened = "起きたこと",
        whyItMatters = "なぜ大事",
        impact = "影響",
        sourceName = "サンプル",
        sourceUrl = id,
        region = "欧州",
        field = "",
        order = 1,
    )

    @Test
    fun displayForOnlyServesRssArticles() {
        val rss = rssArticle("https://example.org/rss")
        val sample = sampleArticle("sample-1")
        val summary = Summary("a", "b", "c")
        val state = SummaryUiState(
            modelState = SummaryModelState.AVAILABLE,
            summaries = mapOf(rss.id to summary, sample.id to summary),
        )
        assertEquals(summary, state.displayFor(rss))
        assertNull(state.displayFor(sample))
    }
}
