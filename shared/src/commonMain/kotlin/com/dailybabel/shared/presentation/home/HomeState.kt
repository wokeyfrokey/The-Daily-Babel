package com.dailybabel.shared.presentation.home

import com.dailybabel.shared.domain.model.JlptLevel
import com.dailybabel.shared.domain.model.TierProgressSummary
import com.dailybabel.shared.presentation.base.UiEffect
import com.dailybabel.shared.presentation.base.UiState

/**
 * Home tab state: the day's study plan at a glance (five-tab skeleton,
 * amendment 5: Home → Script → Newspaper → THE RIP → Library).
 */
data class HomeState(
    val isLoading: Boolean = false,
    val streakDays: Int = 0,
    val dueReviewCount: Int = 0,
    val dailyGoalTasks: Int = DEFAULT_DAILY_GOAL,
    val completedTasksToday: Int = 0,
    val latestEditionTitle: String? = null,
    val latestEditionPercent: Int = 0,
    val errorMessage: String? = null,
    /** Completed/total editions and benchmark state per tier (M7). */
    val tierProgress: Map<String, TierProgressSummary> = emptyMap(),
    /** Tiers the learner may enter; N5 on a fresh install. */
    val unlockedTiers: Set<String> = JlptLevel.DEFAULT_UNLOCKED,
) : UiState {

    /** Tier summaries in N5 -> N1 order for a stable Home ladder. */
    val orderedTierProgress: List<TierProgressSummary>
        get() = JlptLevel.ALL.mapNotNull { tierProgress[it] }

    /** First tier still locked by the placement benchmark, if any. */
    val nextLockedTier: String?
        get() = JlptLevel.ALL.firstOrNull { it !in unlockedTiers }

    fun isTierUnlocked(level: String?): Boolean {
        val normalized = JlptLevel.normalize(level) ?: return true
        return normalized in unlockedTiers
    }

    val dailyGoalPercent: Int
        get() = if (dailyGoalTasks <= 0) {
            0
        } else {
            ((completedTasksToday.toFloat() / dailyGoalTasks) * 100f).toInt().coerceIn(0, 100)
        }

    val isDailyGoalMet: Boolean
        get() = completedTasksToday >= dailyGoalTasks

    companion object {
        const val DEFAULT_DAILY_GOAL: Int = 3
    }
}

sealed interface HomeEffect : UiEffect {
    data object OpenNewspaper : HomeEffect
    data object OpenTheRip : HomeEffect
    data object OpenScriptLab : HomeEffect
    data class ShowError(val message: String) : HomeEffect
}
