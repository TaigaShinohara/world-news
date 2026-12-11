package com.taigashinohara.worldnews

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.taigashinohara.worldnews.data.Article
import com.taigashinohara.worldnews.data.FeedCache
import com.taigashinohara.worldnews.data.FeedCacheStore
import com.taigashinohara.worldnews.data.FeedFetcher
import com.taigashinohara.worldnews.data.FeedSelection
import com.taigashinohara.worldnews.data.HttpFeedFetcher
import com.taigashinohara.worldnews.data.MlKitTranslator
import com.taigashinohara.worldnews.data.ModelState
import com.taigashinohara.worldnews.data.NewsLibrary
import com.taigashinohara.worldnews.data.NewsStore
import com.taigashinohara.worldnews.data.MlKitSummarizer
import com.taigashinohara.worldnews.data.Regions
import com.taigashinohara.worldnews.data.SampleData
import com.taigashinohara.worldnews.data.Summarizer
import com.taigashinohara.worldnews.data.Summary
import com.taigashinohara.worldnews.data.SummaryCache
import com.taigashinohara.worldnews.data.SummaryDiagnostics
import com.taigashinohara.worldnews.data.SummaryDiagnosticsStore
import com.taigashinohara.worldnews.data.SummaryFailure
import com.taigashinohara.worldnews.data.SummaryModelState
import com.taigashinohara.worldnews.data.SummaryOutcome
import com.taigashinohara.worldnews.data.SummaryPrompts
import com.taigashinohara.worldnews.data.SummaryStore
import com.taigashinohara.worldnews.data.ThumbnailLoader
import com.taigashinohara.worldnews.data.ThumbnailStore
import com.taigashinohara.worldnews.data.TranslationCache
import com.taigashinohara.worldnews.data.TranslationStore
import com.taigashinohara.worldnews.data.Translator
import com.taigashinohara.worldnews.ui.ScreenCallbacks
import com.taigashinohara.worldnews.ui.Screens
import com.taigashinohara.worldnews.ui.SummaryUiState
import com.taigashinohara.worldnews.ui.ThumbnailUiState
import com.taigashinohara.worldnews.ui.ThumbnailView
import com.taigashinohara.worldnews.ui.TranslationUiState
import com.taigashinohara.worldnews.ui.Ui
import java.util.concurrent.Executors

/**
 * Two tabs only (SPEC_v1): 今日の世界 / 保存・ふりかえり.
 *
 * v0.2 adds live RSS (the user's choice at the time: RSS only, no
 * summaries). On launch and on the 更新 button the app fetches the
 * BBC World, Al Jazeera and The Guardian feeds (v0.9) on-device and
 * shows the newest 10, time-ordered, with each feed's own excerpt.
 * v0.11 (the user's later choice: 端末内要約で試す) adds a TRIAL
 * on-device AI summary (ML Kit GenAI / Gemini Nano) inside the
 * article sheet only, clearly labelled 「端末内AIの要約（試行）」;
 * the list still shows excerpts, never dressed-up summaries.
 * v0.12 rebuilds that pipeline after on-device feedback (generation
 * failed on a supported Pixel): Nano now generates in ENGLISH from
 * the original headline + excerpt, and the finished lines are
 * translated by the ML Kit translation layer. Failures are retried
 * once and reported by short category. v0.12 also gives the tab bar
 * (and the sheet panel) real navigation-bar clearance — the gesture
 * bar no longer covers the tab labels.
 * v0.13 applies the on-device-AI guide's lessons (probe past a
 * failed status check, a waited retry for generation exceptions,
 * parse regeneration with shrinking excerpt budgets, preserved
 * failure diagnostics) — see Summary.kt's header note.
 * Feed state is always labelled honestly:
 * - LIVE:    実配信（RSS）
 * - CACHED:  前回取得分を表示中 (offline / fetch failed, cache exists)
 * - SAMPLE:  the bundled v0.1 samples (no cache + fetch failed), labelled
 * Layout is pure FrameLayout layering (no weight children) with
 * edge-to-edge insets handled from the start.
 */
class MainActivity : ComponentActivity(), ScreenCallbacks {

    companion object {
        /** Test hook: when set, used instead of the real HTTP fetcher. */
        @Volatile
        var feedFetcherOverride: FeedFetcher? = null

        /** Test hook: when set, used instead of the real ML Kit translator. */
        @Volatile
        var translatorOverride: Translator? = null

        /** Test hook: when set, used instead of the real thumbnail loader. */
        @Volatile
        var imageLoaderOverride: ThumbnailLoader? = null

        /** Test hook: when set, used instead of the real GenAI summarizer. */
        @Volatile
        var summarizerOverride: Summarizer? = null

        // Noise audit v1 (T4/T5): short honest labels only — the mode name
        // carries the information; the long explanations repeated it.
        const val NOTE_LOADING = "ニュースサイトから取得中…"
        // v0.11: the sheet now offers a trial on-device summary, so the
        // old "・要約なし" suffix would be a lie on supported devices;
        // the banner describes the feed only, the summary labels itself.
        const val NOTE_LIVE = "ニュースサイトから取得"
        const val NOTE_CACHED = "前回取得分を表示中"
        const val NOTE_CACHED_AFTER_FAILURE = "取得できませんでした・前回分を表示中"

        private const val PREFS = "world-news-ui"
        private const val PREF_SHOW_JAPANESE = "showJapanese"

        /** Tab bar base height; the nav-bar inset is added on top (v0.12). */
        private const val TAB_BAR_HEIGHT_DP = 60

        /** Sheet panel base bottom padding; the nav-bar inset is added (v0.12). */
        private const val SHEET_PADDING_BOTTOM_DP = 20

        /**
         * Generation-exception retries per article (v0.13, guide):
         * AICore's first call often fails while it initialises, so a
         * GENERATION_ERROR gets exactly ONE retry, after a wait.
         */
        private const val MAX_GENERATION_RETRIES = 1

        /** Wait before the generation-exception retry (v0.13). */
        private const val GENERATION_RETRY_DELAY_MS = 1000L

        /**
         * Parse-failure regenerations per article (v0.13, guide):
         * output that yields no 3 lines is regenerated up to this
         * many extra rounds, each with a smaller excerpt budget
         * (see SummaryPrompts.excerptBudget).
         */
        private const val MAX_PARSE_ROUNDS = 2

        /**
         * After this long a summary that is still generating says so on
         * the sheet (v0.15, UX review 4). The generation has no timeout
         * API, so nothing is cancelled — the wait is only made visible.
         */
        private const val SLOW_HINT_DELAY_MS = 12_000L

        /** Bytes per megabyte, for the download progress line. */
        private const val BYTES_PER_MB = 1024L * 1024L
    }

    private lateinit var library: NewsLibrary
    private lateinit var feedCache: FeedCache
    private lateinit var content: FrameLayout
    private lateinit var root: FrameLayout
    private var sheetOverlay: FrameLayout? = null
    private var tabBar: LinearLayout? = null
    private var sheetPanel: LinearLayout? = null

    /** The sheet's scroll container (v0.15): long content scrolls. */
    private var sheetScroll: ScrollView? = null

    /** Last navigation-bar bottom inset seen (px); 0 until insets arrive. */
    private var navBarInsetBottom: Int = 0

    private var tab = 0 // 0 今日の世界 / 1 保存・ふりかえり
    private var filter: String = Regions.ALL

    private enum class FeedState { LOADING, LIVE, CACHED, SAMPLE }

    @Volatile
    private var feedState: FeedState = FeedState.LOADING

    @Volatile
    var feedInFlight: Boolean = false
        private set

    private var fetchFailedWithCache = false
    private val executor = Executors.newSingleThreadExecutor()

    // ---- Thumbnails (v0.8, feed-published photos) ----------------------
    private lateinit var thumbnailLoader: ThumbnailLoader

    // ---- Translation (v0.6, ML Kit on-device EN->JA) -------------------
    private lateinit var translator: Translator
    private lateinit var translationCache: TranslationCache

    @Volatile
    private var modelState: ModelState = ModelState.NOT_DOWNLOADED

    private var showJapanese = true
    private val translationInFlight = mutableSetOf<String>()
    private val translationFailed = mutableSetOf<String>()
    private val pendingTranslations = ArrayDeque<Article>()
    private var rendering = false
    private var sheetArticle: Article? = null

    /** Test hook: true while any translation is queued or in flight. */
    val translationBusy: Boolean
        get() = pendingTranslations.isNotEmpty() || translationInFlight.isNotEmpty()

    // ---- On-device AI summary (v0.11, ML Kit GenAI trial) --------------
    private lateinit var summarizer: Summarizer
    private lateinit var summaryCache: SummaryCache

    /** Preserved failure diagnostics (v0.13); diagnosis only. */
    private lateinit var summaryDiagnostics: SummaryDiagnostics

    private val mainHandler = Handler(Looper.getMainLooper())

    @Volatile
    private var summaryModelState: SummaryModelState = SummaryModelState.CHECKING

    private val summaryInFlight = mutableSetOf<String>()
    private val summaryFailed = mutableSetOf<String>()
    private val summaryFailureReasons = mutableMapOf<String, SummaryFailure>()

    /** Generations past [SLOW_HINT_DELAY_MS] (v0.15); sheet wording only. */
    private val summarySlow = mutableSetOf<String>()

    /** Bytes of the summary model downloaded so far (v0.15 progress line). */
    private var summaryDownloadedBytes = 0L
    private val pendingSummaries = ArrayDeque<Article>()
    private var buildingSheet = false
    private var drainingSummaries = false

    /** Test hook: true while any summary is queued or in flight. */
    val summaryBusy: Boolean
        get() = pendingSummaries.isNotEmpty() || summaryInFlight.isNotEmpty()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        library = NewsLibrary(NewsStore.create(this), SampleData.bundles())
        feedCache = FeedCacheStore.create(this)
        translationCache = TranslationStore.create(this)
        translator = translatorOverride ?: MlKitTranslator(applicationContext)
        thumbnailLoader = imageLoaderOverride ?: ThumbnailStore.create(this)
        showJapanese = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getBoolean(PREF_SHOW_JAPANESE, true)
        modelState = translator.currentState()
        // Re-check whether the ~30MB model is already on the device; the
        // strip re-renders when the answer lands. Never blocks launch.
        translator.refreshState { state ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (state != modelState) {
                    modelState = state
                    if (::root.isInitialized) render()
                }
            }
        }
        summaryCache = SummaryStore.create(this)
        summaryDiagnostics = SummaryDiagnosticsStore.create(this)
        summarizer = summarizerOverride ?: MlKitSummarizer(applicationContext)
        summaryModelState = summarizer.currentState()
        // Check AICore support / model presence once; the summary block
        // in an open sheet re-renders when the answer lands. An
        // unsupported device just keeps the quiet status line.
        summarizer.refreshState { state ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (state != summaryModelState) {
                    summaryModelState = state
                    sheetArticle?.let { showSheet(it) }
                }
            }
        }

        // Show the previous fetch immediately (clearly labelled), then refresh.
        val cached = feedCache.load()
        if (cached != null) {
            library.setLiveBundle(FeedSelection.todayBundle(cached.articles))
            feedState = FeedState.CACHED
        }

        root = FrameLayout(this)
        root.tag = "app-root"
        root.setBackgroundColor(Ui.BG)
        content = FrameLayout(this)
        content.setBackgroundColor(Ui.BG)
        root.addView(
            content,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ).apply { bottomMargin = Ui.dp(this@MainActivity, TAB_BAR_HEIGHT_DP) },
        )
        tabBar = buildTabBar()
        root.addView(tabBar)

        ViewCompat.setOnApplyWindowInsetsListener(root) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            // Status-bar side: the content starts below the clock.
            content.setPadding(0, bars.top, 0, 0)
            // Navigation-bar side (v0.12): remember the inset and give
            // the tab bar / sheet real clearance — on the device the
            // gesture bar was drawn over the tab labels.
            navBarInsetBottom = bars.bottom
            applyNavBarClearance()
            insets
        }
        setContentView(root)
        render()
        refreshFeed()
    }

    override fun onDestroy() {
        executor.shutdownNow()
        if (::translator.isInitialized) translator.close()
        if (::summarizer.isInitialized) summarizer.close()
        super.onDestroy()
    }

    /**
     * Thumbnail state for the current render (v0.8). The loader is only
     * offered in live mode (samples have no feed photos); the network is
     * allowed only while live data is on screen — when the previous
     * fetch is being shown (CACHED), loads are cache-only so an offline
     * launch never reaches out for images.
     */
    private fun thumbnailUiState(): ThumbnailUiState = ThumbnailUiState(
        loader = if (library.isLive()) thumbnailLoader else null,
        allowNetwork = feedState == FeedState.LIVE || feedState == FeedState.LOADING,
    )

    private fun translationUiState(): TranslationUiState = TranslationUiState(
        visible = library.isLive(),
        modelState = modelState,
        showJapanese = showJapanese,
        translations = translationCache.all(),
        failedIds = translationFailed.toSet(),
    )

    override fun onToggleLanguage(japanese: Boolean) {
        if (showJapanese == japanese) return
        showJapanese = japanese
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
            .putBoolean(PREF_SHOW_JAPANESE, japanese).apply()
        render()
        sheetArticle?.let { showSheet(it) }
    }

    override fun onDownloadTranslationModel() {
        if (modelState == ModelState.DOWNLOADING || modelState == ModelState.READY) return
        modelState = ModelState.DOWNLOADING
        render()
        translator.downloadModel { ok ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                modelState = if (ok) ModelState.READY else ModelState.FAILED
                render()
            }
        }
    }

    override fun onNeedsTranslation(article: Article) {
        if (!showJapanese || modelState != ModelState.READY) return
        val id = article.id
        if (translationCache.get(id) != null) return
        if (id in translationInFlight || id in translationFailed) return
        if (pendingTranslations.any { it.id == id }) return
        pendingTranslations.addLast(article)
        if (!rendering) drainTranslations()
    }

    /** Start queued translations; each result is cached, then re-render. */
    private fun drainTranslations() {
        while (pendingTranslations.isNotEmpty()) {
            val article = pendingTranslations.removeFirst()
            val id = article.id
            if (translationCache.get(id) != null) continue
            if (!translationInFlight.add(id)) continue
            translator.translate(article.headline, article.description) { result ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    translationInFlight.remove(id)
                    if (result != null) {
                        translationCache.put(id, result)
                    } else {
                        // Quiet failure: the article stays in the original
                        // with a small "原文" mark; nothing else changes.
                        translationFailed += id
                    }
                    render()
                    sheetArticle?.takeIf { it.id == id }?.let { showSheet(it) }
                }
            }
        }
    }

    private fun summaryUiState(): SummaryUiState = SummaryUiState(
        modelState = summaryModelState,
        summaries = summaryCache.all(),
        generatingIds = summaryInFlight + pendingSummaries.map { it.id },
        failedIds = summaryFailed.toSet(),
        failureReasons = summaryFailureReasons.toMap(),
        failureDetails = if (::summaryDiagnostics.isInitialized) {
            summaryDiagnostics.detailsByArticle()
        } else {
            emptyMap()
        },
        slowIds = summarySlow.toSet(),
        downloadedBytes = summaryDownloadedBytes,
    )

    override fun onDownloadSummaryModel() {
        if (summaryModelState == SummaryModelState.DOWNLOADING ||
            summaryModelState == SummaryModelState.AVAILABLE
        ) {
            return
        }
        summaryModelState = SummaryModelState.DOWNLOADING
        summaryDownloadedBytes = 0L
        summarizer.setDownloadProgressListener { bytes -> onSummaryDownloadProgress(bytes) }
        sheetArticle?.let { showSheet(it) }
        summarizer.downloadModel { ok ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                summarizer.setDownloadProgressListener(null)
                summaryDownloadedBytes = 0L
                summaryModelState = if (ok) {
                    SummaryModelState.AVAILABLE
                } else {
                    SummaryModelState.FAILED
                }
                // Re-showing the sheet re-triggers generation when the
                // model just became available.
                sheetArticle?.let { showSheet(it) }
            }
        }
    }

    /**
     * Download progress (v0.15): the sheet's progress line updates when
     * the shown megabyte count changes, not on every chunk, so the sheet
     * is rebuilt about once per megabyte.
     */
    private fun onSummaryDownloadProgress(bytes: Long) {
        val shownBefore = summaryDownloadedBytes / BYTES_PER_MB
        summaryDownloadedBytes = bytes
        if (bytes / BYTES_PER_MB != shownBefore) {
            sheetArticle?.let { showSheet(it) }
        }
    }

    /**
     * Another try at a failed summary (v0.15, UX review 1): the failure
     * is cleared and the article is queued again. Until now a failed
     * article stayed failed for the whole app session.
     */
    override fun onRetrySummary(article: Article) {
        if (!article.isRss) return
        if (article.id in summaryInFlight) return
        if (summaryModelState != SummaryModelState.AVAILABLE &&
            summaryModelState != SummaryModelState.CHECK_FAILED
        ) {
            return
        }
        summaryFailed.remove(article.id)
        summaryFailureReasons.remove(article.id)
        onNeedsSummary(article)
        sheetArticle?.takeIf { it.id == article.id }?.let { showSheet(it) }
    }

    /**
     * Another try at a failed translation (v0.15, UX review 12): the
     * article goes back into the queue instead of staying in its
     * original text for the whole app session.
     */
    override fun onRetryTranslation(article: Article) {
        if (modelState != ModelState.READY) return
        if (article.id in translationInFlight) return
        translationFailed.remove(article.id)
        onNeedsTranslation(article)
        render()
        sheetArticle?.takeIf { it.id == article.id }?.let { showSheet(it) }
    }

    override fun onNeedsSummary(article: Article) {
        if (!article.isRss) return
        // v0.13 probe: CHECK_FAILED also queues a generation — the
        // status check failing is not proof the device cannot
        // generate (see the guide). Success promotes the state to
        // AVAILABLE in attemptSummary.
        if (summaryModelState != SummaryModelState.AVAILABLE &&
            summaryModelState != SummaryModelState.CHECK_FAILED
        ) {
            return
        }
        val id = article.id
        if (summaryCache.get(id) != null) return
        if (id in summaryInFlight || id in summaryFailed) return
        if (pendingSummaries.any { it.id == id }) return
        pendingSummaries.addLast(article)
        if (!buildingSheet) drainSummaries()
    }

    /**
     * Start queued summary generations (v0.12 pipeline). The input is
     * the ORIGINAL English headline + excerpt — Gemini Nano is
     * English-first, and feeding it the Japanese translation (v0.11)
     * is the prime suspect for the on-device generation failure. The
     * English 3 lines it returns are translated to Japanese by the
     * existing ML Kit translation layer (see [localizeSummary]) and
     * only then cached and shown. Nothing is ever sent anywhere —
     * both engines run on the device.
     */
    private fun drainSummaries() {
        if (drainingSummaries) return
        drainingSummaries = true
        try {
            while (pendingSummaries.isNotEmpty()) {
                val article = pendingSummaries.removeFirst()
                val id = article.id
                if (summaryCache.get(id) != null) continue
                if (!summaryInFlight.add(id)) continue
                scheduleSlowHint(article)
                attemptSummary(article, generationRetries = 0, parseRound = 0)
            }
        } finally {
            drainingSummaries = false
        }
    }

    /**
     * One generation attempt for [article] (v0.13 retry policy, from
     * the on-device-AI guide):
     * - GENERATION_ERROR (AICore often fails its first call while
     *   initialising): wait [GENERATION_RETRY_DELAY_MS], then ONE
     *   retry of the whole generation.
     * - PARSE_ERROR (output came back but NO parser stage could
     *   take lines from it — v0.14's tolerant parser makes this the
     *   last resort, not the common case): regenerate immediately,
     *   up to [MAX_PARSE_ROUNDS] extra rounds, each round with a
     *   smaller excerpt budget. A success through any parser stage
     *   (labels / JSON / numbered / sentences) ends the attempt at
     *   once — rescued output is never regenerated.
     * - MODEL_NOT_READY: no retry — the model is simply not there.
     * The excerpt handed over is pre-capped to the round's budget;
     * SummaryPrompts caps again defensively.
     */
    private fun attemptSummary(article: Article, generationRetries: Int, parseRound: Int) {
        val excerpt = article.description.take(SummaryPrompts.excerptBudget(parseRound))
        summarizer.summarize(article.headline, excerpt) { outcome ->
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                when (outcome) {
                    is SummaryOutcome.Success -> {
                        // v0.14 diagnostics: note which parser stage
                        // produced this summary ("parsed via …"), so
                        // a rescued prose answer is distinguishable
                        // from a clean labelled one after the fact.
                        outcome.parseStage?.let {
                            summaryDiagnostics.recordParseStage(article.id, it)
                        }
                        if (outcome.summary.isEmpty()) {
                            handleSummaryFailure(
                                article, SummaryFailure.PARSE_ERROR, null,
                                generationRetries, parseRound,
                            )
                        } else {
                            // Probe promotion (v0.13): a generation
                            // that succeeds under CHECK_FAILED proves
                            // the device can generate after all.
                            if (summaryModelState == SummaryModelState.CHECK_FAILED) {
                                summaryModelState = SummaryModelState.AVAILABLE
                            }
                            localizeSummary(article, outcome.summary)
                        }
                    }
                    is SummaryOutcome.Failed ->
                        handleSummaryFailure(
                            article, outcome.reason, outcome.detail,
                            generationRetries, parseRound,
                        )
                }
            }
        }
    }

    /**
     * Makes a long generation visible (v0.15): after the delay, an article
     * still in flight is marked slow and an open sheet is rebuilt with
     * the 「時間がかかっています」 wording. Nothing is cancelled.
     */
    private fun scheduleSlowHint(article: Article) {
        mainHandler.postDelayed(
            {
                if (isFinishing || isDestroyed) return@postDelayed
                if (article.id !in summaryInFlight) return@postDelayed
                summarySlow += article.id
                sheetArticle?.takeIf { it.id == article.id }?.let { showSheet(it) }
            },
            SLOW_HINT_DELAY_MS,
        )
    }

    /** Route a failed attempt into its retry lane, or finish it. */
    private fun handleSummaryFailure(
        article: Article,
        reason: SummaryFailure,
        detail: String?,
        generationRetries: Int,
        parseRound: Int,
    ) {
        when (reason) {
            SummaryFailure.GENERATION_ERROR -> {
                if (generationRetries < MAX_GENERATION_RETRIES) {
                    // The article stays in-flight during the wait, so
                    // the sheet keeps its quiet 生成中 state.
                    mainHandler.postDelayed(
                        {
                            if (isFinishing || isDestroyed) return@postDelayed
                            if (article.id in summaryInFlight) {
                                attemptSummary(article, generationRetries + 1, parseRound)
                            }
                        },
                        GENERATION_RETRY_DELAY_MS,
                    )
                    return
                }
            }
            SummaryFailure.PARSE_ERROR -> {
                if (parseRound < MAX_PARSE_ROUNDS) {
                    attemptSummary(article, generationRetries, parseRound + 1)
                    return
                }
            }
            SummaryFailure.MODEL_NOT_READY -> Unit // no retry lane
        }
        failSummary(article, reason, detail)
    }

    /**
     * Final failure for [article]: the category is recorded for the
     * sheet (which shows the category, never the raw error as its
     * message) and the raw detail is preserved in the on-device
     * diagnostics store (v0.13). The article stays un-summarized —
     * nothing is invented.
     */
    private fun failSummary(article: Article, reason: SummaryFailure, detail: String?) {
        summaryInFlight.remove(article.id)
        summarySlow.remove(article.id)
        summaryFailed += article.id
        summaryFailureReasons[article.id] = reason
        summaryDiagnostics.record(article.id, reason, detail)
        if (reason == SummaryFailure.MODEL_NOT_READY &&
            summaryModelState == SummaryModelState.AVAILABLE
        ) {
            // Generation itself reported the model missing despite
            // the earlier check: trust the newer fact, so the sheet
            // offers the download instead of a bare failure note.
            summaryModelState = SummaryModelState.DOWNLOADABLE
        }
        sheetArticle?.takeIf { it.id == article.id }?.let { showSheet(it) }
    }

    /**
     * Turn the generated English lines into Japanese via the ML Kit
     * translator, one line at a time. When the translation model is
     * not ready, or a single line cannot be translated, that line
     * stays in English rather than blocking the whole summary — the
     * block is labelled 試行 either way.
     */
    private fun localizeSummary(article: Article, english: Summary) {
        if (modelState != ModelState.READY) {
            finishSummary(article, english)
            return
        }
        val lines = listOf(english.happened, english.whyItMatters, english.impact)
        val localized = arrayOf("", "", "")
        fun step(index: Int) {
            if (index >= lines.size) {
                finishSummary(article, Summary(localized[0], localized[1], localized[2]))
                return
            }
            val line = lines[index]
            if (line.isBlank()) {
                step(index + 1)
                return
            }
            translator.translate(line, "") { result ->
                runOnUiThread {
                    if (isFinishing || isDestroyed) return@runOnUiThread
                    localized[index] =
                        result?.headlineJa?.takeIf { it.isNotBlank() } ?: line
                    step(index + 1)
                }
            }
        }
        step(0)
    }

    /** Cache the finished (Japanese) summary and refresh an open sheet. */
    private fun finishSummary(article: Article, summary: Summary) {
        summaryInFlight.remove(article.id)
        summarySlow.remove(article.id)
        summaryFailureReasons.remove(article.id)
        summaryCache.put(article.id, summary)
        sheetArticle?.takeIf { it.id == article.id }?.let { showSheet(it) }
    }

    /** Fetch both feeds off the main thread; swap today's set on success. */
    fun refreshFeed() {
        if (feedInFlight) return
        feedInFlight = true
        val fetcher = feedFetcherOverride ?: HttpFeedFetcher()
        executor.execute {
            val result = try {
                fetcher.fetchTop10()
            } catch (_: Exception) {
                null
            }
            runOnUiThread {
                feedInFlight = false
                if (isFinishing || isDestroyed) return@runOnUiThread
                if (result != null && result.isNotEmpty()) {
                    feedCache.save(result, System.currentTimeMillis())
                    library.setLiveBundle(FeedSelection.todayBundle(result))
                    feedState = FeedState.LIVE
                    fetchFailedWithCache = false
                    // The filter vocabulary changes with the mode (region ->
                    // source); a stale selection would show an empty list.
                    if (filter != Regions.ALL && filter !in library.filterOptions()) {
                        filter = Regions.ALL
                    }
                } else {
                    fetchFailedWithCache = library.isLive()
                    feedState = if (library.isLive()) FeedState.CACHED else FeedState.SAMPLE
                }
                if (tab == 0) render()
            }
        }
    }

    private fun bannerNote(): String = when (feedState) {
        FeedState.LOADING -> NOTE_LOADING
        FeedState.LIVE -> NOTE_LIVE
        FeedState.CACHED ->
            if (fetchFailedWithCache) NOTE_CACHED_AFTER_FAILURE else NOTE_CACHED
        FeedState.SAMPLE -> SampleData.SAMPLE_NOTE
    }

    /**
     * Edge-to-edge clearance for the navigation bar (v0.12, on-device
     * feedback): the tab bar GROWS by the nav-bar inset and pads its
     * content up by the same amount, so the system gesture bar sits in
     * the bar's own padding zone instead of over the tab labels. The
     * content's bottom margin grows to match, and an open sheet panel
     * gets the same extra bottom padding so its last button (保存する)
     * stays clear too. With a zero inset everything is exactly the
     * pre-v0.12 geometry.
     */
    private fun applyNavBarClearance() {
        val total = Ui.dp(this, TAB_BAR_HEIGHT_DP) + navBarInsetBottom
        tabBar?.let { bar ->
            val lp = bar.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && lp.height != total) {
                lp.height = total
                bar.layoutParams = lp
            }
            if (bar.paddingBottom != navBarInsetBottom) {
                bar.setPadding(0, 0, 0, navBarInsetBottom)
            }
        }
        if (::content.isInitialized) {
            val lp = content.layoutParams as? FrameLayout.LayoutParams
            if (lp != null && lp.bottomMargin != total) {
                lp.bottomMargin = total
                content.layoutParams = lp
            }
        }
        sheetPanel?.let { panel ->
            val bottom = Ui.dp(this, SHEET_PADDING_BOTTOM_DP) + navBarInsetBottom
            if (panel.paddingBottom != bottom) {
                panel.setPadding(
                    Ui.dp(this, 20), Ui.dp(this, 16), Ui.dp(this, 20), bottom,
                )
            }
        }
    }

    private fun buildTabBar(): LinearLayout {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Ui.PANEL)
            elevation = Ui.dp(this@MainActivity, 4).toFloat()
        }
        val params = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, TAB_BAR_HEIGHT_DP), Gravity.BOTTOM,
        )
        bar.layoutParams = params
        // Noise audit v2: a tab is icon + short label. Selection is a small
        // pill behind the icon only — the full-width pink block (white on
        // pink = 3.42:1, and louder than the articles, the actual main
        // content) is gone. Icons are fixed-meaning (globe / bookmark);
        // the labels stay as text and as contentDescription.
        // v0.7 (DESIGN_PIXEL_v1): the icons are pixel art now (PixelView);
        // the pill is a stepped pixel frame via Ui.box.
        val arts = listOf(
            com.taigashinohara.worldnews.ui.PixelArts.GLOBE,
            com.taigashinohara.worldnews.ui.PixelArts.BOOKMARK,
        )
        listOf("今日の世界", "保存／ふりかえり").forEachIndexed { index, label ->
            val tabView = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                tag = "tab-$index"
                contentDescription = label
                isClickable = true
                setOnClickListener {
                    tab = index
                    render()
                }
            }
            val pill = FrameLayout(this).apply {
                tag = "tab-pill-$index"
            }
            val icon = com.taigashinohara.worldnews.ui.PixelView(this, arts[index], Ui.MUTED)
            icon.tag = "tab-icon-$index"
            pill.addView(
                icon,
                FrameLayout.LayoutParams(Ui.dp(this, 22), Ui.dp(this, 22), Gravity.CENTER),
            )
            tabView.addView(
                pill,
                LinearLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 32)),
            )
            val labelView = Ui.text(this, label, 12f, Ui.MUTED)
            labelView.tag = "tab-label-$index"
            labelView.gravity = Gravity.CENTER
            tabView.addView(labelView)
            bar.addView(
                tabView,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f),
            )
        }
        bar.tag = "tabbar"
        return bar
    }

    private fun render() {
        rendering = true
        content.removeAllViews()
        val translation = translationUiState()
        val thumbnails = thumbnailUiState()
        val summary = summaryUiState()
        val view = if (tab == 0) {
            Screens.today(this, library, filter, bannerNote(), this, translation, thumbnails, summary)
        } else {
            Screens.saved(this, library, this, translation, thumbnails, summary)
        }
        content.addView(
            view,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        refreshTabBar()
        rendering = false
        // Rows built above may have queued translation requests; starting
        // them only now keeps a synchronous (fake) translator from
        // re-entering render() mid-build.
        drainTranslations()
    }

    private fun refreshTabBar() {
        // Noise audit v2: selection = pink pill behind the icon + white
        // icon + ink label. No full-width fill, no ▶ text marker.
        for (i in 0..1) {
            val selected = i == tab
            val pill = root.findViewWithTag<FrameLayout>("tab-pill-$i") ?: continue
            pill.background = if (selected) Ui.box(this, Ui.PINK) else null
            val icon = root.findViewWithTag<com.taigashinohara.worldnews.ui.PixelView>("tab-icon-$i")
            icon?.inkColor = if (selected) Color.WHITE else Ui.MUTED
            val label = root.findViewWithTag<TextView>("tab-label-$i") ?: continue
            label.setTextColor(if (selected) Ui.INK else Ui.MUTED)
            label.setTypeface(label.typeface, if (selected) android.graphics.Typeface.BOLD else android.graphics.Typeface.NORMAL)
        }
    }

    override fun onFilterChange(region: String) {
        filter = region
        render()
    }

    override fun onRefresh() {
        refreshFeed()
    }

    override fun onArticleClick(article: Article) {
        library.markRead(article)
        render()
        showSheet(article)
    }

    /**
     * Detail as a bottom sheet overlay; closing returns to the list position.
     * Rebuilding the same article's sheet (a summary or download finished)
     * keeps its scroll position (v0.15), and a fresh open is announced to
     * screen readers.
     */
    private fun showSheet(article: Article) {
        val wasOpen = sheetOverlay != null
        val keepScrollY = if (wasOpen && sheetArticle?.id == article.id) {
            sheetScroll?.scrollY ?: 0
        } else {
            0
        }
        buildingSheet = true
        closeSheet()
        sheetArticle = article
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(120, 0, 0, 0))
            tag = "sheet-overlay"
            setOnClickListener { closeSheet() }
            // The tab bar carries elevation (4dp), which reorders it
            // above flat siblings — the modal sheet must sit higher,
            // or its bottom button slides under the tab bar (v0.7:
            // the taller pixel-decorated panel exposed this).
            elevation = Ui.dp(this@MainActivity, 8).toFloat()
        }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.SHEET_BG)
            // v0.12: the bottom padding carries the nav-bar inset, so
            // the panel's last button clears the gesture bar; the
            // insets listener keeps it current while the sheet is open.
            setPadding(
                Ui.dp(this@MainActivity, 20), Ui.dp(this@MainActivity, 16),
                Ui.dp(this@MainActivity, 20),
                Ui.dp(this@MainActivity, SHEET_PADDING_BOTTOM_DP) + navBarInsetBottom,
            )
            setOnClickListener { /* swallow taps so the scrim doesn't close */ }
        }
        sheetPanel = panel
        // v0.15 close control: a 48dp text target at the top right — the
        // scrim and the back action still close the sheet as before.
        val closeLabel = Ui.text(this, "閉じる", 14f, Ui.MUTED, bold = true)
        closeLabel.tag = "sheet-close"
        closeLabel.contentDescription = "記事を閉じる"
        closeLabel.isClickable = true
        closeLabel.setOnClickListener { closeSheet() }
        val closeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        closeRow.addView(Ui.touchTarget(this, closeLabel))
        panel.addView(closeRow)
        // Noise audit v1 (S1): no stage/number label in the sheet — the
        // list row already showed it; the sheet adds no new information
        // by repeating.
        // Translation (v0.6): in Japanese mode the sheet shows the cached
        // machine translation too (requested here if missing); the
        // "機械翻訳" label in the meta row keeps it honest — it is a
        // machine translation, not the 3-line summary.
        val translated = translationUiState().displayFor(article)
        if (article.isRss && translated == null) onNeedsTranslation(article)
        // v0.7: three small pixel stars decorate the sheet's top edge
        // (pink / cyan / pink). Decoration only — nothing to read.
        val starRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 0, 0, Ui.dp(this@MainActivity, 8))
        }
        listOf(Ui.PINK, Ui.CYAN, Ui.PINK).forEach { color ->
            val star = com.taigashinohara.worldnews.ui.PixelView(
                this, com.taigashinohara.worldnews.ui.PixelArts.STAR,
            ).apply { recolor = mapOf('S' to color) }
            starRow.addView(
                star,
                LinearLayout.LayoutParams(Ui.dp(this, 11), Ui.dp(this, 11)).apply {
                    leftMargin = Ui.dp(this@MainActivity, 4)
                    rightMargin = Ui.dp(this@MainActivity, 4)
                },
            )
        }
        panel.addView(starRow)
        if (article.isRss) {
            // v0.8: the sheet shows the same feed-published photo, larger
            // (full panel width, fixed height, center crop). The slot is
            // the same fixed size with the pixel placeholder when the
            // feed ships no image or it cannot load.
            val sheetThumb = ThumbnailView(this, placeholderSizeDp = 72)
            sheetThumb.bind(
                article.id, article.thumbnailUrl,
                thumbnailLoader, thumbnailUiState().allowNetwork,
                largeVariant = true,
            )
            val thumbParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 190),
            ).apply { bottomMargin = Ui.dp(this@MainActivity, 12) }
            panel.addView(sheetThumb, thumbParams)
        }
        panel.addView(
            Ui.text(
                this,
                translated?.headlineJa?.takeIf { it.isNotBlank() } ?: article.headline,
                17f, Ui.INK, bold = true,
            ),
        )
        if (article.isRss) {
            // Same honest shape as the list: excerpt verbatim + source + time.
            val excerpt = Screens.excerptBlock(
                this, article, compact = false,
                displayText = translated?.descriptionJa?.takeIf { it.isNotBlank() },
            )
            excerpt.setPadding(0, Ui.dp(this, 8), 0, 0)
            panel.addView(excerpt)
        } else {
            panel.addView(Screens.summaryLines(this, article, compact = false))
        }
        // Noise audit v2: the source is the badge shape here too (its
        // contentDescription keeps "出典：<name>" for screen readers); the
        // sheet remains the canonical home of the publication time (v1 T14).
        val metaRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(this@MainActivity, 12), 0, 0)
        }
        metaRow.addView(Ui.sourceBadge(this, article.sourceName))
        if (translated != null) {
            val mt = Ui.text(this, "機械翻訳", 12f, Ui.MUTED)
            mt.tag = "machine-translation-label"
            mt.setPadding(Ui.dp(this, 8), 0, 0, 0)
            metaRow.addView(mt)
        }
        if (article.isRss) {
            val time = Ui.timeLabel(article.publishedAtMillis)
            if (time.isNotEmpty()) {
                val timeView = Ui.text(this, time, 12f, Ui.MUTED)
                timeView.setPadding(Ui.dp(this, 8), 0, 0, 0)
                metaRow.addView(timeView)
            }
        }
        panel.addView(metaRow)

        if (article.isRss) {
            // On-device AI summary (v0.11, trial): RSS articles only —
            // samples already carry their editorial 3 lines above. The
            // block asks for generation when the model is available and
            // nothing is cached yet; every other state is one quiet
            // status line (see Screens.summaryBlock).
            val sState = summaryUiState()
            if ((sState.modelState == SummaryModelState.AVAILABLE ||
                    sState.modelState == SummaryModelState.CHECK_FAILED) &&
                sState.displayFor(article) == null
            ) {
                onNeedsSummary(article)
            }
            val summaryParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = Ui.dp(this@MainActivity, 12) }
            panel.addView(
                Screens.summaryBlock(this, article, sState, this),
                summaryParams,
            )
        }

        val openBtn = sheetButton(
            "原文を開く",
            com.taigashinohara.worldnews.ui.PixelArts.OPEN_ARROW,
        ) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.sourceUrl)))
        }
        panel.addView(openBtn)
        val savedNow = library.isSaved(article)
        val saveBtn = sheetButton(
            if (savedNow) "保存を取り消す" else "保存する",
            if (savedNow) {
                com.taigashinohara.worldnews.ui.PixelArts.CLOSE
            } else {
                com.taigashinohara.worldnews.ui.PixelArts.FLOPPY
            },
        ) {
            library.toggleSaved(article)
            closeSheet()
            render()
        }
        saveBtn.tag = "sheet-save"
        panel.addView(saveBtn)
        // Noise audit v1 (S7): no "閉じる" button — closing is already
        // covered by tapping the scrim and by the system back action.

        // v0.15: the panel scrolls inside a ScrollView. Its wrap height is
        // capped by the screen, so a long article (or a large font size)
        // reaches the last button (保存する) instead of running off-screen.
        val scroll = ScrollView(this).apply {
            isVerticalScrollBarEnabled = true
            // Taps on the panel's margin area must not close the sheet.
            setOnClickListener { /* swallow taps so the scrim doesn't close */ }
            addView(panel)
        }
        sheetScroll = scroll
        val panelParams = FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM,
        )
        overlay.addView(scroll, panelParams)
        root.addView(
            overlay,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            ),
        )
        sheetOverlay = overlay
        buildingSheet = false
        if (keepScrollY > 0) {
            scroll.post { scroll.scrollTo(0, keepScrollY) }
        } else if (!wasOpen) {
            // Screen readers hear that the sheet opened (v0.15): focus does
            // not move on its own when a plain overlay appears.
            overlay.announceForAccessibility("記事の詳細を開きました。${article.headline}")
        }
        // Requests queued while the sheet was being built start now, so
        // a synchronous (fake) summarizer cannot re-enter showSheet
        // mid-build.
        drainSummaries()
    }

    private fun sheetButton(
        label: String,
        art: com.taigashinohara.worldnews.ui.PixelArt,
        onClick: () -> Unit,
    ): View {
        // Noise audit v1 (C2): buttons are read text — regular bold font in
        // the neon outline box; pixel font stays on title / STAGE / tabs.
        // v0.7: the outline box is a pixel frame and a pixel icon leads
        // the label; the label text itself is unchanged.
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            background = Ui.box(this@MainActivity, Ui.BG, Ui.CYAN)
            setPadding(0, Ui.dp(this@MainActivity, 10), 0, Ui.dp(this@MainActivity, 10))
            isClickable = true
            setOnClickListener { onClick() }
            contentDescription = label
        }
        row.addView(
            com.taigashinohara.worldnews.ui.PixelView(this, art),
            LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 18)).apply {
                rightMargin = Ui.dp(this@MainActivity, 8)
            },
        )
        row.addView(Ui.text(this, label, 15f, Ui.CYAN, bold = true))
        val p = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = Ui.dp(this@MainActivity, 6) }
        row.layoutParams = p
        return row
    }

    private fun closeSheet() {
        sheetOverlay?.let { root.removeView(it) }
        sheetOverlay = null
        sheetPanel = null
        sheetScroll = null
        sheetArticle = null
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (sheetOverlay != null) closeSheet() else super.onBackPressed()
    }
}
