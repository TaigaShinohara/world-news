package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.data.Article
import com.taigashinohara.worldnews.data.ModelState
import com.taigashinohara.worldnews.data.Translation
import com.taigashinohara.worldnews.data.TranslationCache
import com.taigashinohara.worldnews.data.TranslationStore
import com.taigashinohara.worldnews.ui.TranslationUiState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Translation cache persistence (JSON file round-trip). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class TranslationCacheTest {

@Test
fun translationsSurviveReload() {
val dir = java.nio.file.Files.createTempDirectory("worldnews-tr").toFile()
val file = File(dir, "world-news-translations.json")
val cache = TranslationStore.fromFile(file)
cache.put("https://example.org/a1", Translation("見出し1", "抜粋1"))
cache.put("https://example.org/a2", Translation("見出し2", ""))

val reloaded = TranslationStore.fromFile(file)
assertEquals(Translation("見出し1", "抜粋1"), reloaded.get("https://example.org/a1"))
assertEquals(Translation("見出し2", ""), reloaded.get("https://example.org/a2"))
assertNull(reloaded.get("https://example.org/none"))
assertEquals(2, reloaded.all().size)
dir.deleteRecursively()
}

@Test
fun inMemoryCacheDoesNotNeedAFile() {
val cache = TranslationCache(null)
cache.put("id", Translation("あ", "い"))
assertEquals(Translation("あ", "い"), cache.get("id"))
}
}

/** Display-selection logic + the fake translator contract (pure JVM). */
class TranslationDisplayTest {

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
fun japaneseModeShowsCachedTranslation_originalModeDoesNot() {
val a = rssArticle("https://example.org/x")
val translations = mapOf(a.id to Translation("日本語の見出し", "日本語の抜粋"))
val ja = TranslationUiState(
visible = true, modelState = ModelState.READY,
showJapanese = true, translations = translations,
)
assertEquals(Translation("日本語の見出し", "日本語の抜粋"), ja.displayFor(a))
val orig = ja.copy(showJapanese = false)
assertNull(orig.displayFor(a))
}

@Test
fun samplesAreNeverTranslated() {
val a = sampleArticle("sample-1")
val state = TranslationUiState(
visible = true, modelState = ModelState.READY, showJapanese = true,
translations = mapOf(a.id to Translation("訳", "訳")),
)
assertNull(state.displayFor(a))
}

@Test
fun fakeTranslatorTranslatesAndFailsPerArticle() {
val fake = FakeTranslator(failHeadlines = setOf("bad headline"))
var ok: Translation? = null
fake.translate("good headline", "excerpt") { ok = it}
assertEquals(Translation("訳文：good headline", "訳文：excerpt"), ok)
var failed: Translation? = Translation("x", "y")
fake.translate("bad headline", "excerpt") { failed = it}
assertNull(failed)
assertTrue(fake.translateCalls == 2)
}

@Test
fun fakeTranslatorDownloadFlow() {
val fake = FakeTranslator(state = ModelState.NOT_DOWNLOADED)
assertEquals(ModelState.NOT_DOWNLOADED, fake.currentState())
var result: Boolean? = null
fake.downloadModel { result = it}
assertEquals(true, result)
assertEquals(ModelState.READY, fake.currentState())

val failing = FakeTranslator(
state = ModelState.NOT_DOWNLOADED, downloadSucceeds = false,
)
var result2: Boolean? = null
failing.downloadModel { result2 = it}
assertEquals(false, result2)
assertEquals(ModelState.FAILED, failing.currentState())
}
}
