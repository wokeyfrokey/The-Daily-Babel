package com.dailybabel.android.ui.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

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
    val placementTierRange: String = "N5 → N1"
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
 * Desk ViewModel — pure UI state, no scheduling, no SQL, no JSON.
 *
 * The real repository lands in M5; this ViewModel already exposes the exact
 * StateFlow/UiEvent contract the screen consumes, so swapping the data source
 * is a constructor change only.
 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun onEvent(event: HomeUiEvent) {
        when (event) {
            HomeUiEvent.StartDailyEdition -> Unit // navigation emitted by the screen
            HomeUiEvent.OpenDueQueue -> Unit // M5: route to THE RIP due queue
            HomeUiEvent.StartPlacementBenchmark -> Unit // M5: placement flow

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
                // TODO(M5): persist the opt-out through multiplatform-settings.
                it.copy(
                    ttsAvailability = TtsAvailability.OptedOut,
                    showTtsDialog = false
                )
            }
        }
    }
}
