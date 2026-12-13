package com.dailybabel.shared.presentation.home

import com.dailybabel.shared.config.FeatureFlags
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.domain.model.JlptLevel
import com.dailybabel.shared.domain.model.TierProgressSummary
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.Clock

/**
 * Loads the due-review counter and the multi-tier ladder that anchor Home.
 *
 * The streak / goal counters are updated by [recordTaskCompleted], which the
 * platform layer calls when a loop reports a solved block.
 *
 * M7: [contentStore] is optional so a Home that only needs the due counter
 * (and every existing unit test) keeps working; when bound, [refresh] also
 * aggregates per-tier edition progress and derives placement unlocks.
 */
class HomeStateHolder(
    private val srsQueue: SrsQueueStore,
    private val contentStore: NewspaperContentStore? = null,
    scope: CoroutineScope,
    private val nowMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
) : BaseStateHolder<HomeState, HomeEffect>(scope, HomeState()) {

    fun refresh() {
        if (currentState.isLoading) return
        updateState { it.copy(isLoading = true, errorMessage = null) }
        launch {
            runCatching { srsQueue.dueCount(nowMillis()) }
                .onSuccess { due ->
                    updateState { it.copy(isLoading = false, dueReviewCount = due) }
                }
                .onFailure { error ->
                    updateState {
                        it.copy(isLoading = false, errorMessage = error.message ?: "Unable to load queue")
                    }
                    emitEffect(HomeEffect.ShowError(error.message ?: "Unable to load queue"))
                }
        }
        loadTierProgress()
    }

    /**
     * Recompute [HomeState.tierProgress] and [HomeState.unlockedTiers].
     *
     * Publishing editions (or passing a placement benchmark) is the only input;
     * SRS mastery never gates a tier. An empty `player_srs_state` therefore
     * still shows a fully distributable tier ladder.
     */
    fun loadTierProgress() {
        val store = contentStore ?: return
        launch {
            runCatching { store.editions() }
                .onSuccess { editions -> applyTierProgress(editions) }
                .onFailure { error ->
                    emitEffect(HomeEffect.ShowError(error.message ?: "Unable to load tiers"))
                }
        }
    }

    /**
     * Adaptive placement (M7): passing the benchmark for [level] unlocks that
     * tier and every easier tier. Failing it changes nothing.
     */
    fun recordBenchmarkResult(level: String, passed: Boolean) {
        val normalized = JlptLevel.normalize(level) ?: return
        if (!passed || !FeatureFlags.ENABLE_BENCHMARK_SKIP_TEST) return
        updateState { state ->
            val current = state.tierProgress[normalized]
                ?: TierProgressSummary(jlptLevel = normalized)
            val progress = state.tierProgress + (normalized to current.copy(isBenchmarkPassed = true))
            state.copy(
                tierProgress = progress,
                unlockedTiers = resolveUnlockedTiers(progress, state.unlockedTiers),
            )
        }
    }

    private fun applyTierProgress(editions: List<EditionSummary>) {
        val progress = summarizeTierProgress(editions)
        updateState { state ->
            state.copy(
                tierProgress = progress,
                unlockedTiers = resolveUnlockedTiers(progress, state.unlockedTiers),
            )
        }
    }

    fun recordTaskCompleted(count: Int = 1) {
        if (count <= 0) return
        updateState { it.copy(completedTasksToday = it.completedTasksToday + count) }
    }

    fun setStreak(days: Int) {
        updateState { it.copy(streakDays = days.coerceAtLeast(0)) }
    }

    fun setLatestEdition(title: String?, percentComplete: Int) {
        updateState {
            it.copy(
                latestEditionTitle = title,
                latestEditionPercent = percentComplete.coerceIn(0, 100),
            )
        }
    }

    fun openNewspaper() = emitEffect(HomeEffect.OpenNewspaper)

    fun openTheRip() = emitEffect(HomeEffect.OpenTheRip)

    fun openScriptLab() = emitEffect(HomeEffect.OpenScriptLab)
}

/**
 * Aggregate one tier summary per known JLPT level present in [editions].
 *
 * A tier is "completed" only when every edition reports 100%; a benchmark
 * pass additionally requires the benchmark edition itself to be finished.
 */
internal fun summarizeTierProgress(
    editions: List<EditionSummary>,
): Map<String, TierProgressSummary> = editions
    .groupBy { JlptLevel.normalize(it.jlptLevel) }
    .entries
    .mapNotNull { (level, rows) ->
        level?.let {
            it to TierProgressSummary(
                jlptLevel = it,
                completedEditions = rows.count { row -> row.percentComplete >= 100 },
                totalEditions = rows.size,
                isBenchmarkPassed = rows.any { row ->
                    row.isBenchmarkTest && row.percentComplete >= 100
                },
            )
        }
    }
    .toMap()

/**
 * Placement ladder (M7): N5 is always open. Passing the benchmark for a tier
 * proves the learner already owns that tier, so it unlocks the tier itself and
 * lets them place one step harder ("benchmark skip test"). Every easier tier
 * is implied by the pass as well. [explicitlyUnlocked] is preserved so a
 * restored/unlocked tier never regresses when the catalog is reloaded.
 */
internal fun resolveUnlockedTiers(
    progress: Map<String, TierProgressSummary>,
    explicitlyUnlocked: Set<String> = emptySet(),
): Set<String> {
    val unlocked = linkedSetOf(JlptLevel.N5)
    if (FeatureFlags.ENABLE_BENCHMARK_SKIP_TEST) {
        JlptLevel.ALL.forEachIndexed { index, level ->
            if (progress[level]?.isBenchmarkPassed != true) return@forEachIndexed
            // Everything at or below the passed tier is already known.
            JlptLevel.ALL.take(index + 1).forEach { unlocked += it }
            JlptLevel.next(level)?.let { unlocked += it }
        }
    }
    explicitlyUnlocked.mapNotNull { JlptLevel.normalize(it) }.forEach { unlocked += it }
    return unlocked
}
