package com.taigashinohara.worldnews.data

import android.content.Context
import java.io.File
import org.json.JSONArray
import org.json.JSONObject

/*
 * Storage note: SPEC_v1 names Room for the on-device store. Room 2.6.1's
 * annotation processor cannot read Kotlin 2.4 metadata in this build
 * environment, so the same contract is kept with a small JSON store: all
 * data stays on the device, in one JSON file under filesDir, written
 * through on every mutation. No network, no external storage.
 * Persisted (SPEC_v1): actively saved articles and read marks. Read marks
 * never become badges or counts in the UI. Since v0.2 a saved live-RSS
 * article also stores a content snapshot (see [SavedEntry.snapshot]); the
 * last fetched feed itself is cached separately (FeedCache).
 */

data class SavedEntry(
    val articleId: String,
    val savedDate: String,
    /**
     * Full copy of the article for items that are not part of the bundled
     * data (live RSS items): a saved RSS article must stay readable after
     * it rotates out of the latest 10, so its content is stored with the
     * save. Null for bundled articles (resolved from the bundles).
     */
    val snapshot: Article? = null,
)

interface NewsDao {
    fun saved(): List<SavedEntry>
    fun readIds(): Set<String>
    fun save(articleId: String, savedDate: String, snapshot: Article? = null)
    fun unsave(articleId: String)
    fun markRead(articleId: String)
    fun isSaved(articleId: String): Boolean
    fun snapshot(articleId: String): Article?
}

/** Write-through JSON store. [file] == null keeps everything in memory. */
class JsonNewsDao(private val file: File?) : NewsDao {

    private val savedEntries = mutableListOf<SavedEntry>()
    private val read = mutableSetOf<String>()

    init {
        if (file != null && file.exists()) {
            try {
                load(JSONObject(file.readText()))
            } catch (_: Exception) {
                // A corrupt store must never crash the app; start clean.
            }
        }
    }

    @Synchronized
    override fun saved(): List<SavedEntry> =
        savedEntries.sortedWith(compareByDescending<SavedEntry> { it.savedDate }.thenBy { it.articleId })

    @Synchronized
    override fun readIds(): Set<String> = read.toSet()

    @Synchronized
    override fun save(articleId: String, savedDate: String, snapshot: Article?) {
        savedEntries.removeAll { it.articleId == articleId }
        savedEntries += SavedEntry(articleId, savedDate, snapshot)
        persist()
    }

    @Synchronized
    override fun snapshot(articleId: String): Article? =
        savedEntries.firstOrNull { it.articleId == articleId }?.snapshot

    @Synchronized
    override fun unsave(articleId: String) {
        savedEntries.removeAll { it.articleId == articleId }
        persist()
    }

    @Synchronized
    override fun markRead(articleId: String) {
        if (read.add(articleId)) persist()
    }

    @Synchronized
    override fun isSaved(articleId: String): Boolean = savedEntries.any { it.articleId == articleId }

    private fun persist() {
        val f = file ?: return
        try {
            f.parentFile?.mkdirs()
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(toJson().toString())
            tmp.renameTo(f)
        } catch (_: Exception) {
            // Keep the in-memory state; the next mutation retries the write.
        }
    }

    private fun toJson(): JSONObject {
        val root = JSONObject()
        root.put("saved", JSONArray().apply {
            savedEntries.forEach { entry ->
                val o = JSONObject().put("articleId", entry.articleId).put("savedDate", entry.savedDate)
                entry.snapshot?.let { o.put("snapshot", ArticleJson.toJson(it)) }
                put(o)
            }
        })
        root.put("read", JSONArray().apply { read.forEach { put(it) } })
        return root
    }

    private fun load(root: JSONObject) {
        val sa = root.optJSONArray("saved") ?: JSONArray()
        for (i in 0 until sa.length()) {
            val o = sa.getJSONObject(i)
            val snap = o.optJSONObject("snapshot")?.let { ArticleJson.fromJson(it) }
            savedEntries += SavedEntry(o.getString("articleId"), o.getString("savedDate"), snap)
        }
        val ra = root.optJSONArray("read") ?: JSONArray()
        for (i in 0 until ra.length()) read += ra.getString(i)
    }
}

/** Shared JSON (de)serialisation for [Article] (saved snapshots + feed cache). */
object ArticleJson {
    fun toJson(a: Article): JSONObject = JSONObject()
        .put("id", a.id)
        .put("headline", a.headline)
        .put("happened", a.happened)
        .put("whyItMatters", a.whyItMatters)
        .put("impact", a.impact)
        .put("sourceName", a.sourceName)
        .put("sourceUrl", a.sourceUrl)
        .put("region", a.region)
        .put("field", a.field)
        .put("order", a.order)
        .put("description", a.description)
        .put("publishedAtMillis", a.publishedAtMillis)
        .put("thumbnailUrl", a.thumbnailUrl)

    fun fromJson(o: JSONObject): Article = Article(
        id = o.getString("id"),
        headline = o.getString("headline"),
        happened = o.optString("happened"),
        whyItMatters = o.optString("whyItMatters"),
        impact = o.optString("impact"),
        sourceName = o.getString("sourceName"),
        sourceUrl = o.getString("sourceUrl"),
        region = o.optString("region"),
        field = o.optString("field"),
        order = o.optInt("order"),
        description = o.optString("description"),
        publishedAtMillis = o.optLong("publishedAtMillis"),
        // optString: stores written before v0.8 have no thumbnail field.
        thumbnailUrl = o.optString("thumbnailUrl"),
    )
}

object NewsStore {
    fun create(context: Context): NewsDao =
        JsonNewsDao(File(context.applicationContext.filesDir, "world-news.json"))

    fun inMemory(): NewsDao = JsonNewsDao(null)

    fun fromFile(file: File): NewsDao = JsonNewsDao(file)
}
