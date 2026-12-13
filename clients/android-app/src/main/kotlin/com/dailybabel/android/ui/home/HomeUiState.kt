package com.dailybabel.android.ui.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.presentation.home.HomeEffect
import com.dailybabel.shared.presentation.home.HomeStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

/** One SRS lane summarised on the desk (counts only — no scheduling math here). */
@Immutable
data class DueLane(
    val label: String,
    val count: Int
)

/** Day-1 offline voice-pack state for the non-blocking TTS dialog. */
enum class TtsAvailability {
    Unchecked,
    Available,
    Missing,
    OptedOut
}

/** Per-tier newspaper progress projected from the edition catalog (Milestone 7). */
@Immutable
data class TierProgress(
    val tier: String,
    val totalEditions: Int,
    val publishedEditions: Int,
    val averagePercent: Int,
)

@Immutable
data class HomeUiState(
    val editionNumber: Int = 128,
    val editionTier: String = "N5",
    val deskHeadlineMarkup: String = "[朝|あさ]の[紙面|しめん]が[届|とど]きました",
    val deskStandfirst: String =
        "Your morning edition is set. Twelve words return from the archive today, " +
            "and the lead story is waiting at the press.",
    val streakDays: Int = 6,
    val dueToday: Int = 12,
    val dueLanes: List<DueLane> = listOf(
        DueLane(label = "Lexical", count = 7),
        DueLane(label = "Kanji", count = 4),
        DueLane(label = "Grammar", count = 1)
    ),
    val firstTryAccuracyPercent: Int = 82,
    val ttsAvailability: TtsAvailability = TtsAvailability.Unchecked,
    val showTtsDialog: Boolean = false,
    val placementTierRange: String = "N5 → N1",
    /** `N5`–`N1` ladder rows for the desk tier-progress card (Milestone 7). */
    val tierProgress: List<TierProgress> = emptyList(),
)

sealed interface HomeUiEvent {
    data object StartDailyEdition : HomeUiEvent
    data object OpenDueQueue : HomeUiEvent
    data object StartPlacementBenchmark : HomeUiEvent
    data class ReportTtsAvailability(val available: Boolean) : HomeUiEvent
    data object TtsInstallRequested : HomeUiEvent
    data object TtsDialogDismissed : HomeUiEvent
    data object ContinueWithoutAudio : HomeUiEvent
}

/**
 * Desk ViewModel — a thin adapter over the shared [HomeStateHolder].
 *
 * Scheduling and the due counter live in `shared/`; this class only projects
 * that state onto the broadsheet chrome and keeps the Day-1 TTS probe local.
 * The `tierProgress` ladder reads the same edition catalog the newspaper tab
 * owns, resolved lazily from the Koin graph so the DI wiring stays frozen.
 */
class HomeViewModel(
    private val holder: HomeStateHolder
) : ViewModel(), KoinComponent {

    private companion object {
        /** Display order of the JLPT ladder on the desk card. */
        val TIER_LADDER = listOf("N5", "N4", "N3", "N2", "N1")
    }

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            holder.state.collect { shared ->
                _uiState.update { state ->
                    state.copy(
                        streakDays = shared.streakDays,
                        dueToday = shared.dueReviewCount,
                        dueLanes = if (shared.dueReviewCount > 0) {
                            listOf(DueLane(label = "Due in the SM-2 queue", count = shared.dueReviewCount))
                        } else {
                            emptyList()
                        }
                    )
                }
            }
        }
        viewModelScope.launch {
            holder.effects.collect { effect ->
                if (effect is HomeEffect.ShowError) {
                    _uiState.update { it.copy(deskStandfirst = effect.message) }
                }
            }
        }
        loadTierProgress()
        holder.refresh()
    }

    /**
     * Project the edition catalog into the `N5`–`N1` desk ladder (Milestone 7).
     *
     * Counts only; the newspaper tier completion and publishing logic stay in
     * `shared/`. Resolution is best-effort: when the store is unavailable the
     * ladder simply stays empty rather than crashing the desk.
     */
    private fun loadTierProgress() {
        val store = runCatching { get<NewspaperContentStore>() }.getOrNull() ?: return
        viewModelScope.launch {
            runCatching { store.editions() }
                .onSuccess { rows ->
                    val ladder = TIER_LADDER.mapNotNull { tier ->
                        val tierRows = rows.filter { it.jlptLevel.equals(tier, ignoreCase = true) }
                        if (tierRows.isEmpty()) return@mapNotNull null
                        TierProgress(
                            tier = tier,
                            totalEditions = tierRows.size,
                            publishedEditions = tierRows.count { it.isPublished },
                            averagePercent = tierRows.sumOf { it.percentComplete } / tierRows.size,
                        )
                    }
                    _uiState.update { state ->
                        state.copy(
                            tierProgress = ladder,
                            placementTierRange = if (ladder.size >= 2) {
                                "${ladder.first().tier} → ${ladder.last().tier}"
                            } else {
                                state.placementTierRange
                            },
                        )
                    }
                }
        }
    }

    fun onEvent(event: HomeUiEvent) {
        when (event) {
            HomeUiEvent.StartDailyEdition -> holder.openNewspaper()
            HomeUiEvent.OpenDueQueue -> holder.openTheRip()
            HomeUiEvent.StartPlacementBenchmark -> holder.openScriptLab()

            is HomeUiEvent.ReportTtsAvailability -> {
                if (_uiState.value.ttsAvailability != TtsAvailability.OptedOut) {
                    _uiState.update {
                        it.copy(
                            ttsAvailability = if (event.available) {
                                TtsAvailability.Available
                            } else {
                                TtsAvailability.Missing
                            },
                            showTtsDialog = !event.available
                        )
                    }
                }
            }

            HomeUiEvent.TtsInstallRequested -> _uiState.update {
                it.copy(
                    ttsAvailability = TtsAvailability.Unchecked,
                    showTtsDialog = false
                )
            }

            HomeUiEvent.TtsDialogDismissed -> _uiState.update {
                it.copy(showTtsDialog = false)
            }

            HomeUiEvent.ContinueWithoutAudio -> _uiState.update {
                // TODO(M6): persist the opt-out through multiplatform-settings.
                it.copy(
                    ttsAvailability = TtsAvailability.OptedOut,
                    showTtsDialog = false
                )
            }
        }
    }

    /** Called when the newspaper reports a solved block (streak/goal bookkeeping). */
    fun recordTaskCompleted() = holder.recordTaskCompleted()
}
