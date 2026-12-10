package com.taigashinohara.worldnews

import com.taigashinohara.worldnews.data.Summarizer
import com.taigashinohara.worldnews.data.Summary
import com.taigashinohara.worldnews.data.SummaryFailure
import com.taigashinohara.worldnews.data.SummaryModelState
import com.taigashinohara.worldnews.data.SummaryOutcome

/**
 * Synchronous fake for JVM tests (the real GenAI stack needs AICore).
 *
 * Mirrors the v0.12 pipeline contract: a success is ENGLISH 3 lines
 * (the activity translates them for display, so tests see the fake
 * translator's 訳文： prefix on top of these). Failure knobs:
 * [failIfContains] always fails with GENERATION_ERROR,
 * [parseFailIfContains] always fails with PARSE_ERROR, and
 * [failFirstCalls] fails the first N calls with GENERATION_ERROR
 * (to exercise the one automatic retry).
 *
 * v0.13 knobs: [parseFailFirstCalls] fails the first N calls with
 * PARSE_ERROR (to exercise parse regeneration rounds), and
 * [failureDetail] is attached to every failure outcome as the raw
 * diagnostic detail. A CHECK_FAILED [state] exercises the probe
 * path (the check "failed" but generation may still succeed).
 */
class FakeSummarizer(
    private var state: SummaryModelState = SummaryModelState.AVAILABLE,
    private val downloadSucceeds: Boolean = true,
    private val failIfContains: Set<String> = emptySet(),
    private val parseFailIfContains: Set<String> = emptySet(),
    private val failFirstCalls: Int = 0,
    private val parseFailFirstCalls: Int = 0,
    private val failureDetail: String? = null,
) : Summarizer {

    var downloadCalls = 0
        private set
    var summarizeCalls = 0
        private set
    val inputs = mutableListOf<Pair<String, String>>()

    override fun currentState(): SummaryModelState = state

    override fun refreshState(onDone: (SummaryModelState) -> Unit) {
        onDone(state)
    }

    override fun downloadModel(onDone: (Boolean) -> Unit) {
        downloadCalls++
        if (downloadSucceeds) {
            state = SummaryModelState.AVAILABLE
            onDone(true)
        } else {
            state = SummaryModelState.FAILED
            onDone(false)
        }
    }

    override fun summarize(
        headline: String,
        description: String,
        onDone: (SummaryOutcome) -> Unit,
    ) {
        summarizeCalls++
        inputs += headline to description
        when {
            summarizeCalls <= failFirstCalls ->
                onDone(SummaryOutcome.Failed(SummaryFailure.GENERATION_ERROR, failureDetail))
            summarizeCalls <= parseFailFirstCalls ->
                onDone(SummaryOutcome.Failed(SummaryFailure.PARSE_ERROR, failureDetail))
            failIfContains.any { headline.contains(it) } ->
                onDone(SummaryOutcome.Failed(SummaryFailure.GENERATION_ERROR, failureDetail))
            parseFailIfContains.any { headline.contains(it) } ->
                onDone(SummaryOutcome.Failed(SummaryFailure.PARSE_ERROR, failureDetail))
            else -> onDone(
                SummaryOutcome.Success(
                    Summary(
                        happened = "What happened EN: $headline",
                        whyItMatters = "Why it matters EN",
                        impact = "Impact EN",
                    ),
                ),
            )
        }
    }
}
