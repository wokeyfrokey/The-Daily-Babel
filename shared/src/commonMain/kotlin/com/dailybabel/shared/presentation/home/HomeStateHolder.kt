package com.dailybabel.shared.presentation.home

import com.dailybabel.shared.data.SrsQueueStore
import com.dailybabel.shared.presentation.base.BaseStateHolder
import kotlinx.coroutines.CoroutineScope
import kotlinx.datetime.Clock

/**
 * Loads the due-review counter that anchors the Home dashboard.
 *
 * The streak / goal counters are updated by [recordTaskCompleted], which the
 * platform layer calls when a loop reports a solved block.
 */
class HomeStateHolder(
    private val srsQueue: SrsQueueStore,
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
