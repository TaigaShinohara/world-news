package com.taigashinohara.worldnews

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import com.taigashinohara.worldnews.ui.Rooftop
import com.taigashinohara.worldnews.ui.RooftopView
import android.view.ViewGroup
import android.widget.ScrollView
import android.widget.TextView
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.os.Looper

/**
* Pre-delivery UI verification on the JVM (no emulator in this VM):
* Robolectric launches the real activity, structural assertions catch
* blank/collapsed screens, Roborazzi goldens catch visual regressions.
*/
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w393dp-h915dp")
class ScreenScreenshotTest {

private val shotOptions = RoborazziOptions(
compareOptions = RoborazziOptions.CompareOptions(changeThreshold = 0.02f),
)

private fun shot(activity: MainActivity, name: String) {
// Keep golden comparisons independent of the local calendar.
activity.window.decorView.findViewWithTag<RooftopView>("rooftop")?.show(Rooftop.TOKYO)
activity.window.decorView.captureRoboImage(
File("src/test/screenshots/$name.png"),
shotOptions,
)
}

private fun allTexts(root: View): List<String> {
val out = mutableListOf<String>()
fun walk(v: View) {
if (v is TextView) v.text?.toString()?.let { out += it}
if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
}
walk(root)
return out
}

/** Fetcher that always fails: launch falls back to cache/samples. */
private val failingFetcher = object : com.taigashinohara.worldnews.data.FeedFetcher {
override fun fetchTop10(): List<com.taigashinohara.worldnews.data.Article> =
throw RuntimeException("fixture: offline")
}

private fun launch(): MainActivity {
if (MainActivity.feedFetcherOverride == null) {
MainActivity.feedFetcherOverride = failingFetcher
}
if (MainActivity.translatorOverride == null) {
MainActivity.translatorOverride = FakeTranslator()
}
if (MainActivity.imageLoaderOverride == null) {
MainActivity.imageLoaderOverride = FakeThumbnailLoader()
}
if (MainActivity.summarizerOverride == null) {
MainActivity.summarizerOverride = FakeSummarizer()
}
val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
awaitFeedSettled(activity)
awaitTranslationsSettled(activity)
awaitSummariesSettled(activity)
return activity
}

/** Fake fetcher over the fixture XML (BBC + Al Jazeera + The Guardian): no network. */
private val liveFixtureFetcher = object : com.taigashinohara.worldnews.data.FeedFetcher {
override fun fetchTop10(): List<com.taigashinohara.worldnews.data.Article> {
val bbc = com.taigashinohara.worldnews.data.RssParser.parse(
TestFixtures.BBC_XML.byteInputStream(), "BBC")
val aj = com.taigashinohara.worldnews.data.RssParser.parse(
TestFixtures.AJ_XML.byteInputStream(), "Al Jazeera")
val guardian = com.taigashinohara.worldnews.data.RssParser.parse(
TestFixtures.GUARDIAN_XML.byteInputStream(), "The Guardian")
return com.taigashinohara.worldnews.data.FeedSelection.topN(bbc + aj + guardian)
}
}

/** The feed fetch runs on a background thread; wait until it has landed. */
private fun awaitFeedSettled(activity: MainActivity) {
repeat(100) {
shadowOf(Looper.getMainLooper()).idle()
if (!activity.feedInFlight) return
Thread.sleep(50)
}
shadowOf(Looper.getMainLooper()).idle()
}

/** Translations finish via posted UI work; idle until none are pending. */
private fun awaitTranslationsSettled(activity: MainActivity) {
repeat(100) {
shadowOf(Looper.getMainLooper()).idle()
if (!activity.translationBusy) return
Thread.sleep(50)
}
shadowOf(Looper.getMainLooper()).idle()
}

/** Summaries finish via posted UI work; idle until none are pending. */
private fun awaitSummariesSettled(activity: MainActivity) {
repeat(100) {
// v0.13: the generation-exception retry waits 1s on the main
// handler, so advance the looper clock past it while waiting.
shadowOf(Looper.getMainLooper()).idleFor(1100, java.util.concurrent.TimeUnit.MILLISECONDS)
if (!activity.summaryBusy) return
Thread.sleep(50)
}
shadowOf(Looper.getMainLooper()).idle()
}

@org.junit.After
fun resetFetcherOverride() {
MainActivity.feedFetcherOverride = null
MainActivity.translatorOverride = null
MainActivity.imageLoaderOverride = null
MainActivity.summarizerOverride = null
}

/** First view with [tag] inside [root]'s subtree (sheet-scoped search). */
private fun findInSubtree(root: View, tag: String): View? {
if (root.tag == tag) return root
if (root is ViewGroup) {
for (i in 0 until root.childCount) {
findInSubtree(root.getChildAt(i), tag)?.let { return it }
}
}
return null
}

private fun clickTagged(activity: MainActivity, tag: String): Boolean {
var clicked = false
fun walk(v: View) {
if (v.tag == tag) {
v.performClick()
clicked = true
}
if (v is ViewGroup) for (i in 0 until v.childCount) walk(v.getChildAt(i))
}
walk(activity.window.decorView)
shadowOf(Looper.getMainLooper()).idle()
return clicked
}

@Test
fun rooftopDrawsFourDistinctCitiesWithinTheHeader() {
    val activity = launch()
    val view = activity.window.decorView.findViewWithTag<RooftopView>("rooftop")
    assertTrue(view.width > 0 && view.height > 0)
    assertTrue(view.height <= activity.window.decorView.height / 3 + 1)
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val pixels = IntArray(view.width * view.height)
    val scenes = Rooftop.entries.map { scene ->
        view.show(scene)
        assertTrue(view.contentDescription.contains(scene.city))
        view.draw(canvas)
        bitmap.getPixels(pixels, 0, view.width, 0, 0, view.width, view.height)
        assertTrue(pixels.toSet().size > 10)
        pixels.contentHashCode()
    }
    assertEquals(4, scenes.distinct().size)
}

@Test
fun todayShowsSampleBannerTenItemsAndEndMark_notBlank() {
val activity = launch()
val root = activity.window.decorView
assertTrue("content height > 0", root.height > 0)
val texts = allTexts(root)
assertTrue("sample banner visible", texts.any { it.contains("サンプル版")})
assertTrue("end mark visible", texts.any { it.contains("今日はここまで")})
// Noise audit v1 (T18): the duplicate end line was removed.
assertTrue("duplicate end line gone", texts.none { it.contains("今日の世界は掴めた")})
// All 10 sample headlines are on the main screen.
val headlines = texts.filter { it.contains("【サンプル】")}
assertTrue("10 headlines, got ${headlines.size}", headlines.size >= 10)
shot(activity, "today")
}

@Test
fun articleTapOpensSheetWithSourceAndSave() {
val activity = launch()
val firstTag = "article-" + com.taigashinohara.worldnews.data.SampleData
.bundles().first().articles.first().id
assertTrue("first article row exists", clickTagged(activity, firstTag))
val texts = allTexts(activity.window.decorView)
assertTrue("sheet has open-original", texts.any { it.contains("原文を開く")})
assertTrue("sheet has save", texts.any { it == "保存する"})
assertNotNull(activity.window.decorView.findViewWithTag<View>("sheet-overlay"))
shot(activity, "sheet")
}

@Test
fun todayLiveFeedShowsRssWithoutSummaryLabels() {
// Fake fetcher over the fixture XML: no network involved.
MainActivity.feedFetcherOverride = liveFixtureFetcher
val activity = launch()
val texts = allTexts(activity.window.decorView)
// v0.11: the banner names the feed only — the trial summary in the
// sheet labels itself, so the old "・要約なし" suffix is gone.
assertTrue("live banner", texts.any { it == MainActivity.NOTE_LIVE })
assertTrue("newest fixture headline visible",
texts.any { it.contains("Fixture Guardian one") })
assertTrue("BBC fixture headline visible", texts.any { it.contains("Fixture BBC two") })
// v0.9: capture the unfiltered 3-source list (purple Guardian badges).
shot(activity, "today_live_all")
// v0.9: the third source joins the same list and gets its own chip.
assertTrue("Guardian chip filters",
clickTagged(activity, "chip-The Guardian"))
val guardianOnly = allTexts(activity.window.decorView)
assertTrue("Guardian items stay", guardianOnly.any { it.contains("Fixture Guardian") })
assertTrue("BBC items filtered out", guardianOnly.none { it.contains("Fixture BBC") })
assertTrue("back to all", clickTagged(activity, "chip-すべて"))
// The excerpt must NOT be dressed up as the 3-line summary.
assertTrue("no summary labels in live mode", texts.none { it == "起きたこと" })
assertTrue("no sample headlines in live mode", texts.none { it.contains("【サンプル】") })
// Source filter chips replace the region chips in live mode.
assertTrue("BBC chip", clickTagged(activity, "chip-BBC"))
val filtered = allTexts(activity.window.decorView)
assertTrue("BBC items stay", filtered.any { it.contains("Fixture BBC") })
assertTrue("AJ items filtered out", filtered.none { it.contains("Fixture AJ") })
shot(activity, "today_live")
}

@Test
fun liveModeShowsPhotoForBbcAndPixelPlaceholderForAj() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
MainActivity.imageLoaderOverride = FakeThumbnailLoader()
val activity = launch()
val root = activity.window.decorView
// BBC fixture item 1 is the only item whose feed entry carries a
// thumbnail URL (measured: BBC ships media:thumbnail, AJ ships none).
val bbcOneId = "https://www.bbc.co.uk/news/articles/fixture-bbc-1?at_medium=RSS&at_campaign=rss"
val bbcThumb = findInSubtree(root, "thumb-$bbcOneId")
as com.taigashinohara.worldnews.ui.ThumbnailView?
assertNotNull("BBC row has a thumbnail slot", bbcThumb)
assertTrue("BBC photo is shown", bbcThumb!!.hasPhoto)
// AJ items have no image in the feed: the fixed slot stays, quietly
// showing the pixel placeholder instead of collapsing.
val ajTwoId = "https://www.aljazeera.com/news/2026/12/2/fixture-aj-2?traffic_source=rss"
val ajThumb = findInSubtree(root, "thumb-$ajTwoId")
as com.taigashinohara.worldnews.ui.ThumbnailView?
assertNotNull("AJ row keeps its thumbnail slot", ajThumb)
assertTrue("AJ shows the placeholder, not a photo", !ajThumb!!.hasPhoto)
// v0.9: Guardian items ship photos too (media:content) — the newest
// fixture item is a Guardian one and its slot shows the photo.
val guardianOneId = "https://www.theguardian.com/world/2026/dec/02/fixture-guardian-1"
val guardianThumb = findInSubtree(root, "thumb-$guardianOneId")
as com.taigashinohara.worldnews.ui.ThumbnailView?
assertNotNull("Guardian row has a thumbnail slot", guardianThumb)
assertTrue("Guardian photo is shown", guardianThumb!!.hasPhoto)
val ajPlaceholder = findInSubtree(root, "thumb-ph-$ajTwoId")
assertNotNull(ajPlaceholder)
assertTrue("placeholder visible", ajPlaceholder!!.visibility == View.VISIBLE)
// The sheet shows the same photo, larger.
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
val overlay = activity.window.decorView.findViewWithTag<View>("sheet-overlay")
assertNotNull(overlay)
val sheetThumb = findInSubtree(overlay, "thumb-$bbcOneId")
as com.taigashinohara.worldnews.ui.ThumbnailView?
assertNotNull("sheet has a thumbnail slot", sheetThumb)
assertTrue("sheet photo is shown", sheetThumb!!.hasPhoto)
assertTrue("sheet photo is the wide slot", sheetThumb.height > bbcThumb.height)
}

@Test
fun savedTabShowsSavedAndPastDays() {
val activity = launch()
assertTrue(clickTagged(activity, "tab-1"))
val texts = allTexts(activity.window.decorView)
assertTrue(texts.any { it.contains("保存／ふりかえり")})
assertTrue(texts.any { it.contains("過去の日の10件")})
assertTrue("past days' articles are listed", texts.count { it.contains("【サンプル】")} >= 20)
shot(activity, "saved")
}

@Test
fun liveModeShowsTranslationsByDefaultAndToggleSwitchesToOriginal() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
MainActivity.translatorOverride = FakeTranslator()
val activity = launch()
var texts = allTexts(activity.window.decorView)
// Model ready + Japanese default: headlines are the (fake) translations,
// honestly labelled as machine translation once in the strip.
assertTrue("translated headline shown", texts.any { it.contains("訳文：Fixture AJ two") })
assertTrue("machine translation note shown", texts.any { it == "機械翻訳" })
assertTrue("toggle chips present",
activity.window.decorView.findViewWithTag<View>("lang-ja") != null &&
activity.window.decorView.findViewWithTag<View>("lang-original") != null)
// Switch to the original: English headlines return, translations go.
assertTrue(clickTagged(activity, "lang-original"))
awaitTranslationsSettled(activity)
texts = allTexts(activity.window.decorView)
assertTrue("original headline back", texts.any { it == "Fixture AJ two: desert railway carries first passengers" })
assertTrue("no translated headline in original mode", texts.none { it.contains("訳文：") })
// And back to Japanese.
assertTrue(clickTagged(activity, "lang-ja"))
awaitTranslationsSettled(activity)
texts = allTexts(activity.window.decorView)
assertTrue("translated headline back", texts.any { it.contains("訳文：Fixture AJ two") })
}

@Test
@Config(qualifiers = "w320dp-h640dp")
fun narrowFeedKeepsControlsReachable() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val activity = launch()
shot(activity, "today_narrow")
val root = activity.window.decorView
val headline = root.findViewWithTag<TextView>("article-headline")
val titlePos = IntArray(2)
val tabsPos = IntArray(2)
headline.getLocationOnScreen(titlePos)
root.findViewWithTag<View>("tabbar").getLocationOnScreen(tabsPos)
assertTrue("first headline above tabs", titlePos[1] + headline.height <= tabsPos[1])
for (tag in listOf("refresh-button", "lang-ja", "lang-original", "chip-すべて")) {
    val target = root.findViewWithTag<View>(tag).parent as View
    val min = com.taigashinohara.worldnews.ui.Ui.dp(activity, 48)
    assertTrue(tag, target.height >= min && target.width >= min)
    val pos = IntArray(2)
    target.getLocationOnScreen(pos)
    assertTrue(tag, pos[0] >= 0 && pos[0] + target.width <= root.width)
    assertEquals(tag == "lang-ja" || tag == "chip-すべて", target.isSelected)
}
}

@Test
fun modelNotDownloadedShowsPrepPromptThenDownloadEnablesJapanese() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeTranslator(state = com.taigashinohara.worldnews.data.ModelState.NOT_DOWNLOADED)
MainActivity.translatorOverride = fake
val activity = launch()
var texts = allTexts(activity.window.decorView)
// Before the model: originals only, plus the quiet preparation prompt
// (size + Wi-Fi note + one button). No pressure UI, no fake Japanese.
assertTrue("prep prompt visible", texts.any { it.contains("翻訳モデルの取得が必要です") && it.contains("Wi-Fi") })
assertTrue("original headline shown", texts.any { it.contains("Fixture AJ two") })
assertTrue("no translation before model", texts.none { it.contains("訳文：") })
assertTrue("download button exists",
activity.window.decorView.findViewWithTag<View>("translate-download") != null)
shot(activity, "translation_setup")
// Download: state flips to ready and translations appear.
assertTrue(clickTagged(activity, "translate-download"))
awaitTranslationsSettled(activity)
assertTrue("download called once", fake.downloadCalls == 1)
texts = allTexts(activity.window.decorView)
assertTrue("translated after download", texts.any { it.contains("訳文：Fixture AJ two") })
assertTrue("prep prompt gone", texts.none { it.contains("翻訳モデルの取得が必要です") })
}

@Test
fun failedTranslationKeepsOriginalWithQuietMark() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
MainActivity.translatorOverride = FakeTranslator(
failHeadlines = setOf("Fixture AJ two: desert railway carries first passengers"),
)
val activity = launch()
val texts = allTexts(activity.window.decorView)
// The failing article stays in English; the others are translated.
assertTrue("failed article stays original",
texts.any { it == "Fixture AJ two: desert railway carries first passengers" })
assertTrue("other article translated", texts.any { it.contains("訳文：Fixture BBC two") })
assertTrue("quiet original mark present", texts.any { it == "原文" })
}

private val bbcOneId =
"https://www.bbc.co.uk/news/articles/fixture-bbc-1?at_medium=RSS&at_campaign=rss"

@Test
fun liveSheetShowsOnDeviceSummaryBlock() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer()
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// The trial block is labelled as on-device AI. v0.12 pipeline:
// generation ran on the ORIGINAL English headline + excerpt
// (Nano is English-first), and the displayed lines are the ML Kit
// translations of the generated English lines — hence the fake
// translator's 訳文： prefix over the fake summarizer's EN lines.
assertTrue("summary trial label", texts.any { it == "端末内AIの要約（お試し）" })
assertTrue("summary line labels", texts.any { it == "起きたこと" } &&
texts.any { it == "なぜ大事" } && texts.any { it == "影響" })
assertTrue("summary body is the translated generation",
texts.any { it.contains("訳文：What happened EN") })
assertTrue("generated once", fake.summarizeCalls == 1)
// The input was the original English, NOT the Japanese translation.
assertTrue("input is the original English",
fake.inputs.single().first == "Fixture BBC one: harbour talks resume")
shot(activity, "sheet_live_summary")
}

@Test
fun liveSheetSummaryUnsupportedShowsQuietStatusOnly() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
MainActivity.summarizerOverride = FakeSummarizer(
state = com.taigashinohara.worldnews.data.SummaryModelState.UNAVAILABLE,
)
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
val texts = allTexts(activity.window.decorView)
// Unsupported device: no summary block, one quiet status line, and
// the rest of the sheet is exactly as before.
assertTrue("quiet unsupported status",
texts.any { it == "この端末では要約機能は使えません" })
assertTrue("no summary label", texts.none { it == "端末内AIの要約（お試し）" })
assertTrue("sheet still complete", texts.any { it.contains("原文を開く") } &&
texts.any { it == "保存する" })
}

@Test
fun liveSheetSummaryDownloadableDownloadsThenGenerates() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(
state = com.taigashinohara.worldnews.data.SummaryModelState.DOWNLOADABLE,
)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
var texts = allTexts(activity.window.decorView)
assertTrue("prep status visible",
texts.any { it == "要約用モデルの取得が必要です（容量が大きいためWi-Fi推奨）" })
assertTrue("no generation before download", fake.summarizeCalls == 0)
assertTrue("download button exists",
activity.window.decorView.findViewWithTag<View>("summary-download") != null)
assertTrue(clickTagged(activity, "summary-download"))
awaitSummariesSettled(activity)
assertTrue("download called once", fake.downloadCalls == 1)
texts = allTexts(activity.window.decorView)
assertTrue("summary appears after download",
texts.any { it == "端末内AIの要約（お試し）" } &&
texts.any { it.contains("訳文：What happened EN") })
}

@Test
fun liveSheetSummaryFailureIsQuiet() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(
failIfContains = setOf("Fixture BBC one"),
)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// Generation failed: exactly one automatic retry ran, then the
// block says so quietly WITH its category; no invented lines.
assertTrue("retried once", fake.summarizeCalls == 2)
assertTrue("quiet categorized failure note",
texts.any { it == "要約を作れませんでした（生成エラー）" })
assertTrue("no generated body", texts.none { it.contains("訳文：What happened") })
assertTrue("sheet still complete", texts.any { it == "保存する" })
}

@Test
fun liveSheetSummaryParseFailureShowsItsCategory() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(
parseFailIfContains = setOf("Fixture BBC one"),
)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// Unusable output is a different category from a generation error.
// v0.13: parse failures regenerate up to 2 extra rounds (with
// shrinking excerpt budgets) before the failure is final.
assertTrue("regenerated twice", fake.summarizeCalls == 3)
assertTrue("parse category shown",
texts.any { it == "要約を作れませんでした（形式が取れませんでした）" })
assertTrue("no generated body", texts.none { it.contains("訳文：What happened") })
}

@Test
fun liveSheetSummaryRetrySucceedsAfterOneFailure() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(failFirstCalls = 1)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// First attempt failed, the automatic retry succeeded: the
// summary is shown and no failure was recorded.
assertTrue("two attempts", fake.summarizeCalls == 2)
assertTrue("summary shown after retry",
texts.any { it == "端末内AIの要約（お試し）" } &&
texts.any { it.contains("訳文：What happened EN") })
assertTrue("no failure note", texts.none { it.contains("要約を作れませんでした") })
}

@Test
fun liveSheetSummaryProbeSucceedsWhenCheckFailed() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(
state = com.taigashinohara.worldnews.data.SummaryModelState.CHECK_FAILED,
)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// v0.13 probe (guide): the status check failed, yet the sheet
// still tried a real generation; it succeeded, so the state was
// promoted and the summary block shows as usual.
assertTrue("probe generated once", fake.summarizeCalls == 1)
assertTrue("summary shown after probe",
texts.any { it == "端末内AIの要約（お試し）" } &&
texts.any { it.contains("訳文：What happened EN") })
assertTrue("no check-failed line left",
texts.none { it == "要約用AIの状態を確認できませんでした" })
}

@Test
fun liveSheetSummaryProbeFailureStaysQuiet() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(
state = com.taigashinohara.worldnews.data.SummaryModelState.CHECK_FAILED,
failIfContains = setOf("Fixture BBC one"),
)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// The probe also failed (after the one waited retry): no summary
// block, just the quiet check-failed line; the sheet is complete.
assertTrue("probe retried once", fake.summarizeCalls == 2)
assertTrue("failure category shown even after a failed probe",
texts.any { it == "要約を作れませんでした（生成エラー）" })
assertTrue("check-failed note shown inside the failure box",
texts.any { it == "要約用AIの状態を確認できませんでした" })
assertTrue("retry offered", activity.window.decorView.findViewWithTag<View>("summary-retry") != null)
assertTrue("sheet still complete", texts.any { it == "保存する" })
}

@Test
fun liveSheetSummaryParseRetrySucceedsOnThirdRound() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(parseFailFirstCalls = 2)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// v0.13: two unparseable outputs were regenerated (rounds with
// shrinking budgets); the third round parsed and shows.
assertTrue("three generations", fake.summarizeCalls == 3)
assertTrue("summary shown after parse retries",
texts.any { it == "端末内AIの要約（お試し）" } &&
texts.any { it.contains("訳文：What happened EN") })
assertTrue("no failure note", texts.none { it.contains("要約を作れませんでした") })
}

@Test
fun liveSheetSummaryFailureShowsSmallDiagnostic() {
MainActivity.feedFetcherOverride = liveFixtureFetcher
val fake = FakeSummarizer(
failIfContains = setOf("Fixture BBC one"),
failureDetail = "GenAiException: simulated boom",
)
MainActivity.summarizerOverride = fake
val activity = launch()
assertTrue("open BBC one sheet", clickTagged(activity, "article-$bbcOneId"))
awaitSummariesSettled(activity)
val texts = allTexts(activity.window.decorView)
// v0.13 diagnostics: the user-facing note stays the category;
// the preserved raw detail appears only as the small 診断 line.
assertTrue("category note shown",
texts.any { it == "要約を作れませんでした（生成エラー）" })
assertTrue("small diagnostic line",
texts.any { it.startsWith("診断:") && it.contains("simulated boom") })
assertNotNull("diagnostic view exists",
findInSubtree(activity.window.decorView, "summary-diagnostic"))
}

@Test
fun navigationBarInsetClearsTabBarAndSheet() {
val activity = launch()
val root = activity.window.decorView.findViewWithTag<ViewGroup>("app-root")
assertNotNull("app root exists", root)
// Simulate the gesture-navigation strip: dispatch system-bar
// insets with a bottom inset, as the OS does on the device.
val bottomPx = com.taigashinohara.worldnews.ui.Ui.dp(activity, 28)
val insets = androidx.core.view.WindowInsetsCompat.Builder()
.setInsets(
androidx.core.view.WindowInsetsCompat.Type.systemBars(),
androidx.core.graphics.Insets.of(0, 0, 0, bottomPx),
)
.build()
androidx.core.view.ViewCompat.dispatchApplyWindowInsets(root, insets)
shadowOf(Looper.getMainLooper()).idle()
shot(activity, "today_insets")
val tabBar = root.findViewWithTag<ViewGroup>("tabbar")
assertNotNull("tab bar exists", tabBar)
// The bar grew by the inset and pads its content above it, so the
// gesture bar lands in the padding zone, not on the labels.
assertEquals("tab bar height grew by the inset",
com.taigashinohara.worldnews.ui.Ui.dp(activity, 60) + bottomPx,
tabBar.layoutParams.height)
assertEquals("tab bar bottom padding is the inset", bottomPx, tabBar.paddingBottom)
val label = root.findViewWithTag<View>("tab-label-1")
assertNotNull("saved tab label exists", label)
val rect = android.graphics.Rect()
label.getDrawingRect(rect)
tabBar.offsetDescendantRectToMyCoords(label, rect)
assertTrue("label bottom (${rect.bottom}) clears the gesture strip " +
"(bar height ${tabBar.height}, inset $bottomPx)",
rect.bottom <= tabBar.height - bottomPx)
// The open sheet's panel carries the same clearance, so its last
// button is not covered either.
val firstTag = "article-" + com.taigashinohara.worldnews.data.SampleData
.bundles().first().articles.first().id
assertTrue("open sheet", clickTagged(activity, firstTag))
val overlay = activity.window.decorView.findViewWithTag<ViewGroup>("sheet-overlay")
assertNotNull(overlay)
// The panel now sits inside the sheet's ScrollView (v0.15).
val panel = (overlay.getChildAt(0) as ScrollView).getChildAt(0)
assertEquals("sheet panel bottom padding carries the inset",
com.taigashinohara.worldnews.ui.Ui.dp(activity, 20) + bottomPx,
panel.paddingBottom)
}
}
