package com.taigashinohara.worldnews.data

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
// NOTE: com.google.mlkit.nl.translate.Translation is deliberately NOT
// imported — it would shadow this package's own [Translation] data class.
// The ML Kit entry point is referenced fully qualified where used.
import com.google.mlkit.nl.translate.TranslatorOptions
import java.io.File
import org.json.JSONObject

/*
 * On-device English -> Japanese translation (v0.6, the user's choice:
 * ML Kit). No API key, no billing, no server: ML Kit Translation runs
 * entirely on the device once its ~30MB language model is downloaded
 * (via Google Play services on a real device).
 *
 * Honesty rules carried over from the feed layer:
 * - A translation is a MACHINE translation and is labelled as such in
 *   the UI; it is never presented as the concept's "日本語3行要約".
 * - Before the model is ready, articles stay in the original English
 *   with a quiet preparation prompt — nothing is faked.
 * - A failed translation leaves that article in the original, quietly
 *   marked, and never blocks the rest of the app.
 *
 * The [Translator] interface exists so JVM tests can run against a fake:
 * real ML Kit needs Play services and cannot run under Robolectric.
 */

enum class ModelState { NOT_DOWNLOADED, DOWNLOADING, READY, FAILED }

/** One article's translated pair (headline + excerpt). */
data class Translation(
    val headlineJa: String,
    val descriptionJa: String,
)

interface Translator {
    /** Last known model state (synchronous snapshot). */
    fun currentState(): ModelState

    /** Re-check whether the model is on the device; reports via [onDone]. */
    fun refreshState(onDone: (ModelState) -> Unit)

    /** Download the language model; [onDone] gets true on success. */
    fun downloadModel(onDone: (Boolean) -> Unit)

    /** Translate one headline + excerpt pair; null on failure. */
    fun translate(headline: String, description: String, onDone: (Translation?) -> Unit)

    fun close() {}
}

/**
 * ML Kit implementation. The ML Kit client is created lazily so merely
 * constructing this class never touches Play services (Robolectric-safe);
 * every entry point swallows failures into the state/callback contract.
 */
class MlKitTranslator(context: Context) : Translator {

    @Suppress("unused")
    private val appContext: Context = context.applicationContext

    private var client: com.google.mlkit.nl.translate.Translator? = null

    @Volatile
    private var state: ModelState = ModelState.NOT_DOWNLOADED

    private fun client(): com.google.mlkit.nl.translate.Translator {
        client?.let { return it }
        val options = TranslatorOptions.Builder()
            .setSourceLanguage(TranslateLanguage.ENGLISH)
            .setTargetLanguage(TranslateLanguage.JAPANESE)
            .build()
        return com.google.mlkit.nl.translate.Translation.getClient(options).also { client = it }
    }

    override fun currentState(): ModelState = state

    override fun refreshState(onDone: (ModelState) -> Unit) {
        try {
            val model = TranslateRemoteModel.Builder(TranslateLanguage.JAPANESE).build()
            RemoteModelManager.getInstance()
                .getDownloadedModels(TranslateRemoteModel::class.java)
                .addOnSuccessListener { models ->
                    state = if (models.contains(model)) {
                        ModelState.READY
                    } else {
                        ModelState.NOT_DOWNLOADED
                    }
                    onDone(state)
                }
                .addOnFailureListener { onDone(state) }
        } catch (_: Exception) {
            // Play services unavailable (e.g. JVM tests): keep the snapshot.
            onDone(state)
        }
    }

    override fun downloadModel(onDone: (Boolean) -> Unit) {
        state = ModelState.DOWNLOADING
        try {
            // No Wi-Fi-only condition: the UI recommends Wi-Fi, but the
            // download itself must not silently fail on mobile data.
            client().downloadModelIfNeeded(DownloadConditions.Builder().build())
                .addOnSuccessListener {
                    state = ModelState.READY
                    onDone(true)
                }
                .addOnFailureListener {
                    state = ModelState.FAILED
                    onDone(false)
                }
        } catch (_: Exception) {
            state = ModelState.FAILED
            onDone(false)
        }
    }

    override fun translate(headline: String, description: String, onDone: (Translation?) -> Unit) {
        try {
            val c = client()
            val headlineTask = c.translate(headline)
            if (description.isBlank()) {
                headlineTask
                    .addOnSuccessListener { onDone(Translation(it, "")) }
                    .addOnFailureListener { onDone(null) }
                return
            }
            val descriptionTask = c.translate(description)
            Tasks.whenAllSuccess<String>(headlineTask, descriptionTask)
                .addOnSuccessListener { results -> onDone(Translation(results[0], results[1])) }
                .addOnFailureListener { onDone(null) }
        } catch (_: Exception) {
            onDone(null)
        }
    }

    override fun close() {
        try {
            client?.close()
        } catch (_: Exception) {
            // Closing is best-effort.
        }
        client = null
    }
}

/**
 * On-device cache of finished translations, keyed by article id (the
 * article URL). An article is translated at most once; saved articles
 * keep their translation because their snapshot keeps the same id.
 * Same JSON-file approach as the other stores (see Store.kt).
 */
class TranslationCache(private val file: File?) {

    private val entries = mutableMapOf<String, Translation>()

    init {
        if (file != null && file.exists()) {
            try {
                val root = JSONObject(file.readText())
                val obj = root.optJSONObject("translations") ?: JSONObject()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val id = keys.next()
                    val o = obj.getJSONObject(id)
                    entries[id] = Translation(o.getString("h"), o.optString("d"))
                }
            } catch (_: Exception) {
                // A corrupt cache must never crash the app; start clean.
            }
        }
    }

    @Synchronized
    fun get(articleId: String): Translation? = entries[articleId]

    @Synchronized
    fun all(): Map<String, Translation> = entries.toMap()

    @Synchronized
    fun put(articleId: String, translation: Translation) {
        if (entries[articleId] == translation) return
        entries[articleId] = translation
        persist()
    }

    private fun persist() {
        val f = file ?: return
        try {
            f.parentFile?.mkdirs()
            val obj = JSONObject()
            entries.forEach { (id, t) ->
                obj.put(id, JSONObject().put("h", t.headlineJa).put("d", t.descriptionJa))
            }
            val root = JSONObject().put("translations", obj)
            val tmp = File(f.parentFile, f.name + ".tmp")
            tmp.writeText(root.toString())
            tmp.renameTo(f)
        } catch (_: Exception) {
            // Keep the in-memory state; the next put retries the write.
        }
    }
}

object TranslationStore {
    fun create(context: Context): TranslationCache =
        TranslationCache(File(context.applicationContext.filesDir, "world-news-translations.json"))

    fun inMemory(): TranslationCache = TranslationCache(null)

    fun fromFile(file: File): TranslationCache = TranslationCache(file)
}
