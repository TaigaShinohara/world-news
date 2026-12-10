package com.taigashinohara.worldnews.ui

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.content.res.ResourcesCompat
import com.taigashinohara.worldnews.R
import com.taigashinohara.worldnews.data.Article
import com.taigashinohara.worldnews.data.DayBundle
import com.taigashinohara.worldnews.data.ModelState
import com.taigashinohara.worldnews.data.NewsLibrary
import com.taigashinohara.worldnews.data.Regions
import com.taigashinohara.worldnews.data.Summary
import com.taigashinohara.worldnews.data.SummaryFailure
import com.taigashinohara.worldnews.data.SummaryModelState
import com.taigashinohara.worldnews.data.ThumbnailLoader
import com.taigashinohara.worldnews.data.Translation
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Design F "ネオ・レトロゲーム" (design/DESIGN_F_NEO_RETRO.md) as reduced
 * twice by the minimal_information_design audits:
 * - v1 (design/NOISE_AUDIT_v1.md): text noise removed, pixel font narrowed.
 * - v2 (design/NOISE_AUDIT_v2.md): text replaced by shapes — the source is
 *   a coloured left bar + short badge (no "出典：" line), the STAGE label
 *   became a number chip, articles are grouped by bar + whitespace instead
 *   of divider lines, and the pixel font survives ONLY on the screen
 *   title. Contrast was raised (MUTED #A6B0DE -> #C3CDF2, 9.12:1 -> 12.30:1
 *   on BG). No points/scores anywhere — the "圧をかけない" concept rule
 *   outranks the board art.
 * - v0.7 (design/DESIGN_PIXEL_v1.md): pixel art becomes the lead —
 *   code-drawn assets (PixelArt.kt) for the world-map header, all
 *   icons, the rocket end mark and the telescope empty state; every
 *   box frame is now a stepped pixel frame. Body text, contrast and
 *   the audits' noise removals are unchanged.
 * - v0.8: RSS rows gain a fixed thumbnail slot (feed-published photo,
 *   center-cropped, in the same pixel frame; a pixel satellite stands
 *   in when the feed ships no image or the photo cannot load). Text
 *   layout, sizes and contrast are untouched; sample rows are unchanged.
 * - v0.10 (DESIGN_PIXEL_v1, board v3 direction H): the pixel art is
 *   polished — every grid redrawn finer with 2–3 tone shading, frames
 *   step in three smaller stairs, divider dots are finer. No layout,
 *   text, colour-of-text or function changes.
 * - v0.11: the article sheet gains the on-device AI summary block
 *   (trial) in the same frame/palette — a framed box when the model
 *   is available, one quiet status line when it is not. The list is
 *   untouched; samples keep their editorial 3 lines.
 * - v0.12: the summary failure note names its category (モデル未取得／
 *   生成エラー／形式が取れませんでした) — still one quiet line, never
 *   a raw error string. No layout change.
 */
object Ui {
    fun dp(context: Context, value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()

    val BG = Color.rgb(10, 10, 38) // #0A0A26
    val PANEL = Color.rgb(23, 23, 68) // #171744
    val INK = Color.rgb(234, 246, 255) // #EAF6FF (17.64:1 on BG)
    val MUTED = Color.rgb(195, 205, 242) // #C3CDF2 (12.30:1 on BG; was #A6B0DE, 9.12:1)
    val PINK = Color.rgb(255, 46, 158) // #FF2E9E
    val CYAN = Color.rgb(53, 214, 245) // #35D6F5
    val PURPLE = Color.rgb(123, 47, 247) // #7B2FF7 (design F palette)
    val ACCENT = CYAN
    val LINE = Color.rgb(46, 46, 107) // #2E2E6B
    val SHEET_BG = PANEL

    @Volatile
    private var pixelTypeface: Typeface? = null
    private var pixelTried = false

    /** DotGothic16 (bundled, OFL). Falls back to bold monospace if unavailable. */
    fun pixel(context: Context): Typeface {
        pixelTypeface?.let { return it }
        synchronized(this) {
            if (!pixelTried) {
                pixelTried = true
                pixelTypeface = try {
                    ResourcesCompat.getFont(context, R.font.dotgothic16)
                } catch (_: Exception) {
                    null
                }
            }
        }
        return pixelTypeface ?: Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }

    fun text(
        context: Context,
        value: String,
        sizeSp: Float,
        color: Int = INK,
        bold: Boolean = false,
        pixel: Boolean = false,
    ): TextView = TextView(context).apply {
        text = value
        textSize = sizeSp
        setTextColor(color)
        if (pixel) {
            typeface = pixel(context)
        } else if (bold) {
            setTypeface(typeface, Typeface.BOLD)
        }
        includeFontPadding = true
    }

    /**
     * Box background (v0.7, DESIGN_PIXEL_v1): a pixel frame — corners
     * step in twice like stairs — instead of the old rounded corners,
     * so every frame in the app speaks pixel. Optional neon stroke.
     */
    fun box(context: Context, fill: Int, stroke: Int? = null): android.graphics.drawable.Drawable =
        PixelFrameDrawable(
            // v0.10: three finer stairs (2dp x 3) instead of two (3dp x 2);
            // the total corner inset is the same 6dp, just more delicate.
            stepPx = dp(context, 2).toFloat(),
            fill = fill,
            stroke = stroke,
            strokeWidthPx = dp(context, 1).toFloat(),
        )

    // ---- Source identity as shape (noise audit v2) ---------------------
    // The source is carried by a fixed colour + a short badge, never by a
    // repeated "出典：" text line. Colour is never the only cue: the badge
    // always carries the short name as text, and its contentDescription
    // keeps the full "出典：<name>" for screen readers.

    fun sourceColor(sourceName: String): Int = when (sourceName) {
        "BBC" -> PINK
        "Al Jazeera" -> CYAN
        // v0.9: the palette's until-now unused purple, no new colour added.
        "The Guardian" -> PURPLE
        else -> MUTED
    }

    fun sourceShort(sourceName: String): String = when (sourceName) {
        "BBC" -> "BBC"
        "Al Jazeera" -> "AJ"
        "The Guardian" -> "Guardian"
        else -> sourceName.removeSuffix("（サンプル）").take(5)
    }

    /** Small rounded badge with the source's short name. */
    fun sourceBadge(context: Context, sourceName: String): TextView {
        val known = sourceName == "BBC" || sourceName == "Al Jazeera" || sourceName == "The Guardian"
        // Badge text sits on the source colour: dark text on the bright
        // pink/cyan, but light text on the Guardian purple (BG on #7B2FF7
        // would be only 3.3:1; INK on it is ~5.7:1).
        val badgeText = when {
            sourceName == "The Guardian" -> INK
            known -> BG
            else -> MUTED
        }
        val v = text(
            context, sourceShort(sourceName), 12f,
            badgeText, bold = true,
        )
        v.background = if (known) {
            box(context, sourceColor(sourceName))
        } else {
            box(context, PANEL, LINE)
        }
        v.setPadding(dp(context, 7), dp(context, 2), dp(context, 7), dp(context, 2))
        v.contentDescription = "出典：$sourceName"
        v.tag = "source-badge"
        return v
    }

    /** The article's left grouping bar, coloured by source. */
    fun sourceBar(context: Context, sourceName: String): View = View(context).apply {
        background = GradientDrawable().apply {
            cornerRadius = dp(context, 2).toFloat()
            setColor(sourceColor(sourceName))
        }
    }

    /** Order as a number chip (replaces the pixel "STAGE" label, audit v2). */
    fun numberBadge(context: Context, order: Int): TextView {
        val v = text(context, "%02d".format(order), 12f, CYAN, bold = true)
        v.gravity = Gravity.CENTER
        v.background = box(context, PANEL, CYAN)
        v.setPadding(dp(context, 6), dp(context, 2), dp(context, 6), dp(context, 2))
        v.contentDescription = "$order 件目"
        return v
    }

    fun chip(context: Context, label: String, selected: Boolean, onClick: () -> Unit): LinearLayout {
        // Noise audit v2: one typeface/weight for every chip (selection is
        // frame + ink colour, not a different font), plus a source-colour
        // dot so the filter reads as shape before it reads as text.
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = if (selected) box(context, PANEL, PINK) else box(context, Color.TRANSPARENT, LINE)
            setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6))
            tag = "chip-$label"
            contentDescription = label
            isClickable = true
            setOnClickListener { onClick() }
        }
        val dot = View(context).apply {
            // v0.7: the chip's dot is a square pixel, not a circle.
            setBackgroundColor(if (label == Regions.ALL) MUTED else sourceColor(label))
        }
        row.addView(dot, LinearLayout.LayoutParams(dp(context, 8), dp(context, 8)))
        val labelView = text(context, label, 13f, if (selected) INK else MUTED)
        labelView.setPadding(dp(context, 6), 0, 0, 0)
        row.addView(labelView)
        return row
    }

    fun divider(context: Context): View = PixelDotsView(context, LINE).apply {
        layoutParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 5),
        ).apply {
            topMargin = dp(context, 10)
            bottomMargin = dp(context, 10)
        }
    }

    fun dateLabel(iso: String): String {
        val d = LocalDate.parse(iso)
        return d.format(DateTimeFormatter.ofPattern("M/d（E）", Locale.JAPAN))
    }

    /** Publication time for RSS items, device-local: "12/2 09:41". */
    fun timeLabel(epochMillis: Long): String {
        if (epochMillis <= 0L) return ""
        val dt = java.time.Instant.ofEpochMilli(epochMillis)
            .atZone(java.time.ZoneId.systemDefault())
        return dt.format(DateTimeFormatter.ofPattern("M/d HH:mm", Locale.JAPAN))
    }
}

/*
 * v0.7 (DESIGN_PIXEL_v1): the old line icons (IconView/IconKind) are
 * gone — every icon is now a pixel asset drawn by PixelView from
 * PixelArt.kt (GLOBE / BOOKMARK / REFRESH / …), same fixed meanings.
 */

interface ScreenCallbacks {
    fun onArticleClick(article: Article)
    fun onFilterChange(region: String)
    fun onRefresh()
    fun onToggleLanguage(japanese: Boolean)
    fun onDownloadTranslationModel()
    fun onNeedsTranslation(article: Article)
    fun onNeedsSummary(article: Article)
    fun onDownloadSummaryModel()
}

/**
 * Everything the screens need to render the translation layer (v0.6).
 * [visible] is true only in live RSS mode — the bundled samples are
 * already Japanese and never pass through the translator. Translations
 * are machine translations and are labelled as such; they are NOT the
 * concept's 3-line summary.
 */
data class TranslationUiState(
    val visible: Boolean = false,
    val modelState: ModelState = ModelState.NOT_DOWNLOADED,
    val showJapanese: Boolean = true,
    val translations: Map<String, Translation> = emptyMap(),
    val failedIds: Set<String> = emptySet(),
) {
    /** The translation to display for [article], or null for the original. */
    fun displayFor(article: Article): Translation? =
        if (showJapanese && article.isRss) translations[article.id] else null

    companion object {
        val HIDDEN = TranslationUiState()
    }
}

/**
 * Everything the screens need to render thumbnails (v0.8). [loader] is
 * null in sample mode (bundled articles have no feed-published photos,
 * so their rows keep the exact pre-v0.8 layout). [allowNetwork] is
 * false while the previous fetch is on screen, so an offline launch
 * only ever shows already-cached images.
 */
data class ThumbnailUiState(
    val loader: ThumbnailLoader? = null,
    val allowNetwork: Boolean = false,
) {
    companion object {
        val NONE = ThumbnailUiState()
    }
}

/**
 * Everything the article sheet needs to render the on-device summary
 * block (v0.11, trial). Summaries exist only for live RSS articles —
 * the bundled samples carry their own editorial 3 lines already.
 * [generatingIds] covers both queued and in-flight generation
 * (including the retries and the translation step).
 * [failureReasons] carries the short category per failed article
 * (v0.12) — the user-facing failure text is the category only.
 * [failureDetails] carries the preserved raw diagnostic per failed
 * article (v0.13), shown solely as the block's small muted 診断
 * line — never as the message itself.
 */
data class SummaryUiState(
    val modelState: SummaryModelState = SummaryModelState.CHECKING,
    val summaries: Map<String, Summary> = emptyMap(),
    val generatingIds: Set<String> = emptySet(),
    val failedIds: Set<String> = emptySet(),
    val failureReasons: Map<String, SummaryFailure> = emptyMap(),
    val failureDetails: Map<String, String> = emptyMap(),
) {
    /** The summary to display for [article], or null when none exists. */
    fun displayFor(article: Article): Summary? =
        if (article.isRss) summaries[article.id] else null

    companion object {
        val NONE = SummaryUiState()
    }
}

object Screens {

    /**
     * One article as a shape-grouped block (noise audit v2): a source-
     * coloured left bar + whitespace define the item — no divider line —
     * and the meta row is two shapes (number chip + source badge) instead
     * of the STAGE text label and the "出典：" text line.
     */
    fun articleRow(
        context: Context,
        library: NewsLibrary,
        article: Article,
        callbacks: ScreenCallbacks,
        translation: TranslationUiState = TranslationUiState.HIDDEN,
        thumbnails: ThumbnailUiState = ThumbnailUiState.NONE,
    ): FrameLayout {
        val frame = FrameLayout(context).apply {
            tag = "article-${article.id}"
            isClickable = true
            setOnClickListener { callbacks.onArticleClick(article) }
            contentDescription = article.headline
            // Read items quietly fade (SPEC: no badges, no counts).
            alpha = if (library.isRead(article)) 0.5f else 1.0f
        }
        frame.addView(
            Ui.sourceBar(context, article.sourceName),
            FrameLayout.LayoutParams(Ui.dp(context, 4), ViewGroup.LayoutParams.MATCH_PARENT),
        )
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(context, 10), 0, Ui.dp(context, 10))
        }
        val meta = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        meta.addView(Ui.numberBadge(context, article.order))
        val badge = Ui.sourceBadge(context, article.sourceName)
        meta.addView(
            badge,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = Ui.dp(context, 8) },
        )
        // Translation layer (v0.6): in Japanese mode an RSS article shows
        // its cached machine translation; a missing one is requested (the
        // activity translates at most once per article, then caches). A
        // failed one keeps the original, quietly marked "原文".
        val translated = translation.displayFor(article)
        if (translation.showJapanese && article.isRss && translated == null) {
            if (article.id in translation.failedIds) {
                val orig = Ui.text(context, "原文", 11f, Ui.MUTED)
                orig.tag = "translation-failed-${article.id}"
                meta.addView(
                    orig,
                    LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                    ).apply { leftMargin = Ui.dp(context, 8) },
                )
            } else if (translation.modelState == ModelState.READY) {
                callbacks.onNeedsTranslation(article)
            }
        }
        col.addView(meta)
        val title = Ui.text(
            context,
            translated?.headlineJa?.takeIf { it.isNotBlank() } ?: article.headline,
            15f, Ui.INK, bold = true,
        )
        title.setPadding(0, Ui.dp(context, 6), 0, 0)
        col.addView(title)
        if (article.isRss) {
            // Live RSS: the feed's own excerpt, verbatim (or its machine
            // translation in Japanese mode). NOT a summary — no 3-line
            // labels are shown for RSS items.
            col.addView(
                excerptBlock(
                    context, article, compact = true,
                    displayText = translated?.descriptionJa?.takeIf { it.isNotBlank() },
                ),
            )
        } else {
            col.addView(summaryLines(context, article, compact = true))
        }
        if (article.isRss && thumbnails.loader != null) {
            // v0.8: RSS rows lead with the fixed thumbnail slot (photo
            // or pixel placeholder — the slot size never changes, so
            // the row height stays stable). Sample rows keep the
            // pre-v0.8 layout untouched: they have no feed photos.
            val rowContent = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
            }
            val thumb = ThumbnailView(context)
            thumb.bind(
                article.id, article.thumbnailUrl,
                thumbnails.loader, thumbnails.allowNetwork,
            )
            rowContent.addView(
                thumb,
                LinearLayout.LayoutParams(Ui.dp(context, 96), Ui.dp(context, 72)).apply {
                    topMargin = Ui.dp(context, 10)
                },
            )
            rowContent.addView(
                col,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    leftMargin = Ui.dp(context, 10)
                },
            )
            frame.addView(
                rowContent,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { leftMargin = Ui.dp(context, 12) },
            )
        } else {
            frame.addView(
                col,
                FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { leftMargin = Ui.dp(context, 12) },
            )
        }
        return frame
    }

    /**
     * The RSS excerpt (feed text as-is) for list rows and the article
     * sheet. [displayText] overrides the body with the machine translation
     * when Japanese display is on and a translation is cached.
     */
    fun excerptBlock(
        context: Context,
        article: Article,
        compact: Boolean,
        displayText: String? = null,
    ): TextView {
        val v = Ui.text(context, displayText ?: article.description, 14f, Ui.INK)
        v.setPadding(0, Ui.dp(context, 4), 0, 0)
        v.setLineSpacing(0f, 1.15f)
        if (compact) {
            // Audit v2: two lines in the list; the full excerpt's home is
            // the sheet, one tap away.
            v.maxLines = 2
            v.ellipsize = android.text.TextUtils.TruncateAt.END
        }
        return v
    }

    fun summaryLines(context: Context, article: Article, compact: Boolean): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(context, 4), 0, 0)
        }
        val size = if (compact) 13f else 14f
        listOf(
            "起きたこと" to article.happened,
            "なぜ大事" to article.whyItMatters,
            "影響" to article.impact,
        ).forEach { (label, body) ->
            val line = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            // Noise audit v1 (T12): labels are muted so 30 pink labels do
            // not compete with the screen title's pink.
            line.addView(Ui.text(context, label, size, Ui.MUTED, bold = true))
            val bodyView = Ui.text(context, body, size, Ui.INK)
            bodyView.setPadding(Ui.dp(context, 6), 0, 0, 0)
            line.addView(bodyView, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            col.addView(line)
        }
        return col
    }

    /**
     * The on-device summary block (v0.11, trial) — sheet only.
     *
     * When the model is AVAILABLE the block is a framed box with the
     * honest header 「端末内AIの要約（試行）」 and the generated lines
     * (only the lines that exist — a missing line is never padded).
     * In every other state the block collapses to ONE quiet status
     * line (plus the download button when a download is the way
     * forward), so an unsupported device keeps the pre-v0.11 sheet
     * plus that single line, exactly as the trial's rules promise.
     */
    fun summaryBlock(
        context: Context,
        article: Article,
        state: SummaryUiState,
        callbacks: ScreenCallbacks,
    ): View {
        val summary = state.displayFor(article)
        if (state.modelState != SummaryModelState.AVAILABLE) {
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                tag = "summary-block"
            }
            val (message, buttonLabel) = when (state.modelState) {
                SummaryModelState.CHECKING -> "端末内AIを確認中…" to null
                // v0.13 probe state: the check failed, but generation
                // is still tried for an opened article — the line
                // stays quiet either way.
                SummaryModelState.CHECK_FAILED -> "端末内AIを確認できませんでした" to null
                SummaryModelState.DOWNLOADING -> "端末内AIのモデルを取得中…" to null
                SummaryModelState.UNAVAILABLE -> "この端末では端末内AIは未対応です" to null
                SummaryModelState.DOWNLOADABLE ->
                    "端末内AIの要約にはモデルの取得が必要です" to "取得する"
                SummaryModelState.FAILED ->
                    "端末内AIのモデルを取得できませんでした" to "もう一度"
                SummaryModelState.AVAILABLE -> "" to null // unreachable
            }
            val label = Ui.text(context, message, 12f, Ui.MUTED)
            label.tag = "summary-status"
            row.addView(
                label,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            if (buttonLabel != null) {
                val btn = Ui.text(context, buttonLabel, 13f, Ui.CYAN, bold = true)
                btn.background = Ui.box(context, Ui.PANEL, Ui.CYAN)
                btn.setPadding(
                    Ui.dp(context, 10), Ui.dp(context, 6),
                    Ui.dp(context, 10), Ui.dp(context, 6),
                )
                btn.tag = "summary-download"
                btn.contentDescription = "端末内AIのモデルを取得する"
                btn.isClickable = true
                btn.setOnClickListener { callbacks.onDownloadSummaryModel() }
                row.addView(btn)
            }
            return row
        }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = Ui.box(context, Ui.BG, Ui.CYAN)
            setPadding(
                Ui.dp(context, 12), Ui.dp(context, 10),
                Ui.dp(context, 12), Ui.dp(context, 10),
            )
            tag = "summary-block"
        }
        val header = Ui.text(context, "端末内AIの要約（試行）", 12f, Ui.CYAN, bold = true)
        header.tag = "summary-label"
        box.addView(header)
        when {
            summary != null -> {
                val lines = LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(0, Ui.dp(context, 4), 0, 0)
                    tag = "summary-lines"
                }
                summary.presentLines().forEach { (label, body) ->
                    val line = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                    }
                    line.addView(Ui.text(context, label, 14f, Ui.MUTED, bold = true))
                    val bodyView = Ui.text(context, body, 14f, Ui.INK)
                    bodyView.setPadding(Ui.dp(context, 6), 0, 0, 0)
                    line.addView(
                        bodyView,
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                    )
                    lines.addView(line)
                }
                box.addView(lines)
            }
            article.id in state.failedIds -> {
                // v0.12: the quiet failure note names its category so
                // a reader (and a bug report) can tell a missing model
                // from a generation error from unusable output. The
                // category wording is fixed app text — never the raw
                // exception.
                val message = when (state.failureReasons[article.id]) {
                    SummaryFailure.MODEL_NOT_READY ->
                        "要約を作れませんでした（モデル未取得）"
                    SummaryFailure.PARSE_ERROR ->
                        "要約を作れませんでした（形式が取れませんでした）"
                    SummaryFailure.GENERATION_ERROR, null ->
                        "要約を作れませんでした（生成エラー）"
                }
                val note = Ui.text(context, message, 12f, Ui.MUTED)
                note.tag = "summary-status"
                note.setPadding(0, Ui.dp(context, 4), 0, 0)
                box.addView(note)
                // v0.13 diagnostics: the preserved raw detail rides
                // along as ONE small muted line under the category —
                // readable for a bug report, never the headline.
                val detail = state.failureDetails[article.id]
                if (!detail.isNullOrBlank()) {
                    val diag = Ui.text(context, "診断: $detail", 10f, Ui.MUTED)
                    diag.tag = "summary-diagnostic"
                    diag.maxLines = 3
                    diag.ellipsize = android.text.TextUtils.TruncateAt.END
                    diag.setPadding(0, Ui.dp(context, 2), 0, 0)
                    box.addView(diag)
                }
            }
            else -> {
                val note = Ui.text(context, "要約を生成中…", 12f, Ui.MUTED)
                note.tag = "summary-status"
                note.setPadding(0, Ui.dp(context, 4), 0, 0)
                box.addView(note)
            }
        }
        return box
    }

    /**
     * The translation strip (v0.6) — the ONLY UI the feature adds, per
     * the minimal audits: before the model is ready it is the quiet
     * preparation prompt (state + one button, no pressure); once ready
     * it shrinks to the 日本語／原文 toggle plus the honest
     * "機械翻訳" note (shown once here, not repeated per article).
     */
    fun translationRow(
        context: Context,
        state: TranslationUiState,
        callbacks: ScreenCallbacks,
    ): LinearLayout {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            tag = "translation-row"
        }
        // v0.7: pixel speech-bubble icon leads the strip in every state
        // (meaning "translation"; the text labels stay as they were).
        val bubble = PixelView(context, PixelArts.TRANSLATE)
        bubble.tag = "pixel-translate-icon"
        row.addView(
            bubble,
            LinearLayout.LayoutParams(Ui.dp(context, 24), Ui.dp(context, 15)).apply {
                rightMargin = Ui.dp(context, 8)
            },
        )
        when (state.modelState) {
            ModelState.READY -> {
                if (state.showJapanese) {
                    val note = Ui.text(context, "機械翻訳", 11f, Ui.MUTED)
                    note.tag = "machine-translation-note"
                    row.addView(note)
                }
                val spacer = View(context)
                row.addView(
                    spacer,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                row.addView(langChip(context, "日本語", state.showJapanese, "lang-ja") {
                    callbacks.onToggleLanguage(true)
                })
                val orig = langChip(context, "原文", !state.showJapanese, "lang-original") {
                    callbacks.onToggleLanguage(false)
                }
                orig.layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply { leftMargin = Ui.dp(context, 6) }
                row.addView(orig)
            }
            ModelState.DOWNLOADING -> {
                row.addView(Ui.text(context, "翻訳モデルを取得中…", 12f, Ui.MUTED))
            }
            ModelState.NOT_DOWNLOADED, ModelState.FAILED -> {
                val msg = if (state.modelState == ModelState.FAILED) {
                    "翻訳モデルを取得できませんでした"
                } else {
                    "日本語訳には翻訳モデルの取得が必要です（約30MB・Wi-Fi推奨）"
                }
                val label = Ui.text(context, msg, 12f, Ui.MUTED)
                row.addView(
                    label,
                    LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
                )
                val btn = Ui.text(
                    context,
                    if (state.modelState == ModelState.FAILED) "もう一度" else "取得する",
                    13f, Ui.CYAN, bold = true,
                )
                btn.background = Ui.box(context, Ui.PANEL, Ui.CYAN)
                btn.setPadding(Ui.dp(context, 10), Ui.dp(context, 6), Ui.dp(context, 10), Ui.dp(context, 6))
                btn.tag = "translate-download"
                btn.contentDescription = "翻訳モデルを取得する"
                btn.isClickable = true
                btn.setOnClickListener { callbacks.onDownloadTranslationModel() }
                row.addView(btn)
            }
        }
        return row
    }

    /** Small 日本語／原文 toggle chip (existing palette/fonts only). */
    private fun langChip(
        context: Context,
        label: String,
        selected: Boolean,
        tag: String,
        onClick: () -> Unit,
    ): TextView {
        val v = Ui.text(context, label, 12f, if (selected) Ui.INK else Ui.MUTED, bold = selected)
        v.background = if (selected) {
            Ui.box(context, Ui.PANEL, Ui.PINK)
        } else {
            Ui.box(context, android.graphics.Color.TRANSPARENT, Ui.LINE)
        }
        v.setPadding(Ui.dp(context, 10), Ui.dp(context, 5), Ui.dp(context, 10), Ui.dp(context, 5))
        v.tag = tag
        v.contentDescription = label
        v.isClickable = true
        v.setOnClickListener { onClick() }
        return v
    }

    /** Tab 0: today's 10 (the one main screen). */
    fun today(
        context: Context,
        library: NewsLibrary,
        filter: String,
        note: String,
        callbacks: ScreenCallbacks,
        translation: TranslationUiState = TranslationUiState.HIDDEN,
        thumbnails: ThumbnailUiState = ThumbnailUiState.NONE,
    ): ScrollView {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(Ui.dp(context, 16), Ui.dp(context, 12), Ui.dp(context, 16), Ui.dp(context, 16))
        }
        val today = library.today()
        // Header: date (support, quiet) over the big pixel title (the one
        // remaining pixel-font place, audit v2); refresh is a button-shaped
        // icon + short label, not a bare text link.
        val header = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        val titleCol = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        titleCol.addView(Ui.text(context, Ui.dateLabel(today.date), 13f, Ui.MUTED))
        val titleView = Ui.text(context, "今日の世界", 26f, Ui.PINK, pixel = true)
        titleCol.addView(titleView)
        header.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val refresh = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = Ui.box(context, Ui.PANEL, Ui.LINE)
            setPadding(Ui.dp(context, 10), Ui.dp(context, 6), Ui.dp(context, 10), Ui.dp(context, 6))
            tag = "refresh-button"
            contentDescription = "更新"
            isClickable = true
            setOnClickListener { callbacks.onRefresh() }
        }
        refresh.addView(
            PixelView(context, PixelArts.REFRESH, Ui.MUTED),
            LinearLayout.LayoutParams(Ui.dp(context, 16), Ui.dp(context, 16)),
        )
        val refreshLabel = Ui.text(context, "更新", 13f, Ui.INK, bold = true)
        refreshLabel.setPadding(Ui.dp(context, 6), 0, 0, 0)
        refresh.addView(refreshLabel)
        val refreshParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(refresh, refreshParams)
        col.addView(header)

        // Pixel world map (v0.7, DESIGN_PIXEL_v1): the header's
        // illustration — cyan continents, Japan in pink. Purely
        // decorative (no information the text doesn't already carry),
        // so it gets no contentDescription.
        val mapRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val map = PixelView(context, PixelArts.WORLD_MAP)
        map.tag = "pixel-world-map"
        mapRow.addView(
            map,
            LinearLayout.LayoutParams(Ui.dp(context, 232), Ui.dp(context, 87)),
        )
        val mapParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = Ui.dp(context, 6) }
        col.addView(mapRow, mapParams)

        // Honesty banner: says exactly what is on screen (live RSS without
        // summaries / previous fetch / bundled samples). Noise audit v1
        // (T4/T5/C3): the label itself is essential and stays, but as a
        // short quiet label — panel fill, hairline frame, regular text.
        val banner = Ui.text(context, note, 12f, Ui.INK)
        banner.background = Ui.box(context, Ui.PANEL, Ui.LINE)
        banner.setPadding(Ui.dp(context, 12), Ui.dp(context, 8), Ui.dp(context, 12), Ui.dp(context, 8))
        banner.tag = "sample-banner"
        val bannerParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = Ui.dp(context, 10); bottomMargin = Ui.dp(context, 10) }
        col.addView(banner, bannerParams)

        // Translation strip (v0.6): live RSS mode only. Before the model
        // is ready this is the preparation prompt and articles stay in
        // the original; afterwards it is just the language toggle.
        if (translation.visible) {
            val strip = translationRow(context, translation, callbacks)
            strip.layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = Ui.dp(context, 10) }
            col.addView(strip)
        }

        // Filter narrows today's 10 only. Live RSS has no region data, so
        // in live mode the chips filter by source instead (honest switch).
        val chipRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        (listOf(Regions.ALL) + library.filterOptions()).forEach { option ->
            val chip = Ui.chip(context, option, option == filter) { callbacks.onFilterChange(option) }
            val p = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { rightMargin = Ui.dp(context, 8) }
            chipRow.addView(chip, p)
        }
        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(chipRow)
        }
        col.addView(scroller)

        val items = library.filterToday(filter)
        if (items.isEmpty()) {
            val emptyText = if (library.isLive()) {
                "この出典の記事は今日の10件にありません"
            } else {
                "この地域の記事は今日の10件にありません"
            }
            val empty = Ui.text(context, emptyText, 13f, Ui.MUTED)
            empty.setPadding(0, Ui.dp(context, 16), 0, 0)
            col.addView(empty)
        }
        // Audit v2: items are grouped by their source bar + the rows' own
        // vertical padding; no divider lines between articles any more.
        items.forEach { article ->
            col.addView(articleRow(context, library, article, callbacks, translation, thumbnails))
        }

        if (filter == Regions.ALL) {
            col.addView(Ui.divider(context))
            // Noise audit v1 (T16/T17/T18): one end mark only — the
            // duplicate "今日の世界は掴めた" line stays gone. v0.7 adds
            // the pixel illustration (rocket + two stars) ABOVE the same
            // single line; the line still carries the finite ending.
            val endArt = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
            }
            val starL = PixelView(context, PixelArts.STAR)
            endArt.addView(
                starL,
                LinearLayout.LayoutParams(Ui.dp(context, 16), Ui.dp(context, 16)).apply {
                    rightMargin = Ui.dp(context, 10)
                    gravity = Gravity.CENTER_VERTICAL
                },
            )
            val rocket = PixelView(context, PixelArts.ROCKET)
            rocket.tag = "pixel-rocket"
            endArt.addView(
                rocket,
                LinearLayout.LayoutParams(Ui.dp(context, 30), Ui.dp(context, 36)),
            )
            val starR = PixelView(context, PixelArts.STAR).apply {
                recolor = mapOf('S' to Ui.CYAN)
            }
            endArt.addView(
                starR,
                LinearLayout.LayoutParams(Ui.dp(context, 16), Ui.dp(context, 16)).apply {
                    leftMargin = Ui.dp(context, 10)
                    gravity = Gravity.CENTER_VERTICAL
                },
            )
            col.addView(endArt)
            val done = Ui.text(context, "今日はここまで", 15f, Ui.PINK, bold = true)
            done.gravity = Gravity.CENTER_HORIZONTAL
            done.setPadding(0, Ui.dp(context, 8), 0, Ui.dp(context, 8))
            done.tag = "today-done"
            col.addView(done)
        }
        return ScrollView(context).apply {
            setBackgroundColor(Ui.BG)
            addView(col)
        }
    }

    /** Tab 1: actively saved items + past days for reference (no unread/late framing). */
    fun saved(
        context: Context,
        library: NewsLibrary,
        callbacks: ScreenCallbacks,
        translation: TranslationUiState = TranslationUiState.HIDDEN,
        thumbnails: ThumbnailUiState = ThumbnailUiState.NONE,
    ): ScrollView {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Ui.BG)
            setPadding(Ui.dp(context, 16), Ui.dp(context, 12), Ui.dp(context, 16), Ui.dp(context, 16))
        }
        // Noise audit v1 (V1): no big screen title here — it repeated the
        // bottom tab's label verbatim. The section titles carry the screen.
        col.addView(sectionTitle(context, "保存したもの"))
        val savedItems = library.savedArticles()
        if (savedItems.isEmpty()) {
            // V3/V3b: state only; the how-to sentence is gone (the sheet
            // shows the save button when an article is opened). v0.7:
            // the empty state gets the pixel telescope illustration.
            val telescope = PixelView(context, PixelArts.TELESCOPE)
            telescope.tag = "pixel-telescope"
            val telescopeRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(0, Ui.dp(context, 10), 0, Ui.dp(context, 6))
            }
            telescopeRow.addView(
                telescope,
                LinearLayout.LayoutParams(Ui.dp(context, 64), Ui.dp(context, 48)),
            )
            col.addView(telescopeRow)
            val emptyLabel = Ui.text(context, "まだ保存した記事はありません", 13f, Ui.MUTED)
            emptyLabel.gravity = Gravity.CENTER_HORIZONTAL
            col.addView(emptyLabel)
        } else {
            savedItems.forEachIndexed { i, (entry, article) ->
                if (i > 0) col.addView(Ui.divider(context))
                val dateNote = Ui.text(context, "${Ui.dateLabel(entry.savedDate)}に保存", 12f, Ui.MUTED)
                val wrap = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                wrap.addView(dateNote)
                wrap.addView(articleRow(context, library, article, callbacks, translation, thumbnails))
                col.addView(wrap)
            }
        }

        col.addView(sectionTitle(context, "過去の10件"))
        library.pastDays().forEach { day ->
            col.addView(pastDay(context, library, day, callbacks))
        }
        return ScrollView(context).apply {
            setBackgroundColor(Ui.BG)
            addView(col)
        }
    }

    private fun sectionTitle(context: Context, label: String): View {
        // Noise audit v1 (C2): section titles are read text, not decoration —
        // regular bold font (pixel stays on the screen title only, audit v2).
        // v0.7: a small pixel star leads the title; the text is unchanged.
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, Ui.dp(context, 18), 0, Ui.dp(context, 6))
        }
        val star = PixelView(context, PixelArts.STAR).apply {
            recolor = mapOf('S' to Ui.CYAN)
        }
        row.addView(
            star,
            LinearLayout.LayoutParams(Ui.dp(context, 14), Ui.dp(context, 14)).apply {
                rightMargin = Ui.dp(context, 6)
            },
        )
        row.addView(Ui.text(context, label, 15f, Ui.CYAN, bold = true))
        return row
    }

    /**
     * Compact row for past days (noise audit v1, V8/V9): reference material
     * gets headline + source badge only. The full text's canonical home is
     * the article sheet, one tap away. Audit v2: the source is the badge
     * shape here too — no "出典：" text line anywhere in the app.
     */
    fun pastArticleRow(
        context: Context,
        library: NewsLibrary,
        article: Article,
        callbacks: ScreenCallbacks,
    ): FrameLayout {
        val frame = FrameLayout(context).apply {
            tag = "article-${article.id}"
            isClickable = true
            setOnClickListener { callbacks.onArticleClick(article) }
            contentDescription = article.headline
            alpha = if (library.isRead(article)) 0.5f else 1.0f
        }
        frame.addView(
            Ui.sourceBar(context, article.sourceName),
            FrameLayout.LayoutParams(Ui.dp(context, 4), ViewGroup.LayoutParams.MATCH_PARENT),
        )
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(context, 6), 0, Ui.dp(context, 6))
        }
        col.addView(Ui.text(context, article.headline, 14f, Ui.INK, bold = true))
        val badge = Ui.sourceBadge(context, article.sourceName)
        val badgeParams = LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
        ).apply { topMargin = Ui.dp(context, 4) }
        col.addView(badge, badgeParams)
        frame.addView(
            col,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT,
            ).apply { leftMargin = Ui.dp(context, 12) },
        )
        return frame
    }

    private fun pastDay(
        context: Context,
        library: NewsLibrary,
        day: DayBundle,
        callbacks: ScreenCallbacks,
    ): LinearLayout {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            tag = "past-${day.date}"
        }
        val head = Ui.text(context, Ui.dateLabel(day.date), 13f, Ui.MUTED, bold = true)
        head.setPadding(0, Ui.dp(context, 10), 0, Ui.dp(context, 2))
        col.addView(head)
        day.articles.sortedBy { it.order }.forEach { article ->
            col.addView(pastArticleRow(context, library, article, callbacks))
        }
        return col
    }
}
