package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.data.ModelState
import com.taigashinohara.worldnews.data.Translation
import com.taigashinohara.worldnews.data.Translator

/**
 * Synchronous fake for JVM tests (real ML Kit needs Play services).
 * Translations are the original text prefixed with 訳文： so tests can
 * tell original and translation apart at a glance; [failHeadlines]
 * simulates per-article translation failures.
 */
class FakeTranslator(
    private var state: ModelState = ModelState.READY,
    private val downloadSucceeds: Boolean = true,
    private val failHeadlines: Set<String> = emptySet(),
) : Translator {

    var downloadCalls = 0
        private set
    var translateCalls = 0
        private set

    override fun currentState(): ModelState = state

    override fun refreshState(onDone: (ModelState) -> Unit) {
        onDone(state)
    }

    override fun downloadModel(onDone: (Boolean) -> Unit) {
        downloadCalls++
        if (downloadSucceeds) {
            state = ModelState.READY
            onDone(true)
        } else {
            state = ModelState.FAILED
            onDone(false)
        }
    }

    override fun translate(headline: String, description: String, onDone: (Translation?) -> Unit) {
        translateCalls++
        if (headline in failHeadlines) {
            onDone(null)
        } else {
            onDone(
                Translation(
                    headlineJa = "訳文：$headline",
                    descriptionJa = if (description.isBlank()) "" else "訳文：$description",
                ),
            )
        }
    }
}
