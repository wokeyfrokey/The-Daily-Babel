package com.dailybabel.shared.presentation.home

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
) : UiState {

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
