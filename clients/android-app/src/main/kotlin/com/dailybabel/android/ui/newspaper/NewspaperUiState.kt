package com.dailybabel.android.ui.newspaper

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.presentation.newspaper.EditionEffect
import com.dailybabel.shared.presentation.newspaper.EditionSessionState
import com.dailybabel.shared.presentation.newspaper.EditionStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** JLPT tier filter for the edition selector. */
enum class JlptTier(val label: String) {
    N5("N5"),
    N4("N4"),
    N3("N3"),
    N2("N2"),
    N1("N1")
}

/**
 * Edition-selector chip filter (Milestone 7): `All` plus the five JLPT tiers.
 * Names mirror [JlptTier] so `JlptFilter.valueOf(tier.name)` always resolves.
 */
enum class JlptFilter(val label: String) {
    All("ぜんぶ"),
    N5("N5"),
    N4("N4"),
    N3("N3"),
    N2("N2"),
    N1("N1")
}

/** Read/publish tally for one tier, rendered inside its filter chip (M7). */
@Immutable
data class TierCompletion(
    val tier: JlptTier,
    val total: Int,
    val published: Int,
)

/** The canonical six minigame plugins (spec 01 `minigame_type`). */
enum class MinigameKind(val label: String) {
    MorningClipping("朝の切り抜き"),
    HeadlinePress("見出し活版"),
    KanjiMagnifier("漢字ルーペ"),
    RedPen("赤ペン校閲"),
    QuoteVsColumn("引用 vs コラム"),
    ReferenceLinker("指示語つなぎ")
}

@Immutable
data class NewspaperEdition(
    val editionId: Long,
    val tier: JlptTier,
    val editionNumber: Int,
    val titleMarkup: String,
    val gloss: String,
    val section: String,
    val isBenchmark: Boolean,
    /** v5.0.0 non-verbal scene cue (`bulletin`, `weather`, `train`, ...). */
    val sceneBadgeId: String = "bulletin",
    /** True once the edition reached 100% and entered the archive. */
    val isPublished: Boolean = false,
)

@Immutable
data class ClippingCard(
    val id: String,
    val targetMarkup: String,
    val gloss: String,
    val stage: Int,
)

@Immutable
data class RedPenOption(
    val text: String,
    val diagnostic: String,
    val isCorrect: Boolean,
)

@Immutable
data class QuoteTile(
    val id: String,
    val text: String,
    val belongsToInterview: Boolean,
)

/** UI projection of `newspaper_blocks` rows. */
sealed interface NewspaperBlockUi {
    val blockId: Long
    val kind: MinigameKind
    val solved: Boolean
}

@Immutable
data class MorningClippingBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val cards: List<ClippingCard>,
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.MorningClipping
}

@Immutable
data class HeadlinePressBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val prompt: String,
    val slots: List<String>,
    val tray: List<String>,
    /** Correct socket order; supplied by the repository, never hardcoded in UI. */
    val solution: List<String>,
    val sceneBadgeId: String = "bulletin",
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.HeadlinePress
}

@Immutable
data class KanjiMagnifierBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val jukugo: String,
    val sentenceMarkup: String,
    val gloss: String,
    val readingOptions: List<String>,
    val correctReading: String,
    val wordId: String,
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.KanjiMagnifier
}

@Immutable
data class RedPenBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val draftMarkup: String,
    val errorMarkup: String,
    val options: List<RedPenOption>,
    /** Concise one-line Japanese diagnostic revealed after a repair (v5.0.0). */
    val diagnosticJa: String = "",
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.RedPen
}

@Immutable
data class QuoteVsColumnBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val columnQuote: String,
    val interviewQuote: String,
    val tiles: List<QuoteTile>,
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.QuoteVsColumn
}

@Immutable
data class ReferenceLinkerBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val paragraphMarkup: String,
    val verb: String,
    val nounOptions: List<String>,
    val correctNoun: String,
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.ReferenceLinker
}

/**
 * v5.0.0 screen state: edition catalog + the shared hub-and-spoke session.
 *
 * The selector is shown while [selectedEditionId] is `null`; once an edition is
 * opened the route is driven entirely by [session]
 * (`Dashboard -> ActiveMinigame -> DistributionGrading`).
 */
@Immutable
data class NewspaperUiState(
    val selectedJlptFilter: JlptFilter = JlptFilter.All,
    val editions: List<NewspaperEdition> = emptyList(),
    val isLoadingCatalog: Boolean = true,
    val selectedEditionId: Long? = null,
    val session: EditionSessionState = EditionSessionState.Loading,
    val archiveExpanded: Boolean = false,
    val statusMessage: String? = null,
) {
    val visibleEditions: List<NewspaperEdition>
        get() = if (selectedJlptFilter == JlptFilter.All) {
            editions
        } else {
            editions.filter { it.tier.name == selectedJlptFilter.name }
        }

    val archivedEditions: List<NewspaperEdition>
        get() = editions.filter { it.isPublished }

    /** Per-tier read/publish counters for the filter chips (Milestone 7). */
    val tierCompletion: List<TierCompletion>
        get() = JlptTier.entries.map { tier ->
            TierCompletion(
                tier = tier,
                total = editions.count { it.tier == tier },
                published = editions.count { it.tier == tier && it.isPublished },
            )
        }

    /** Benchmark (認定テスト) edition of the active tier; `null` while `All`. */
    val tierBenchmark: NewspaperEdition?
        get() = when (selectedJlptFilter) {
            JlptFilter.All -> null
            else -> editions.firstOrNull {
                it.tier.name == selectedJlptFilter.name && it.isBenchmark
            }
        }

    val activeEdition: NewspaperEdition?
        get() = selectedEditionId?.let { id ->
            editions.firstOrNull { it.editionId == id }
        }
}

sealed interface NewspaperUiEvent {
    data class SelectJlptFilter(val filter: JlptFilter) : NewspaperUiEvent
    data class OpenEdition(val editionId: Long) : NewspaperUiEvent
    data object CloseEdition : NewspaperUiEvent
    data object ToggleArchive : NewspaperUiEvent
    data class StartBlock(val blockId: Long) : NewspaperUiEvent
    data object CloseMinigame : NewspaperUiEvent
    data class SolveBlock(
        val blockId: Long,
        val usedHint: Boolean,
        val wrongAttempts: Int = 0,
    ) : NewspaperUiEvent
    data object GoToPress : NewspaperUiEvent
    data object ReturnToDashboard : NewspaperUiEvent
    data object DismissStatus : NewspaperUiEvent
}

/**
 * Newspaper ViewModel — thin adapter over the shared [EditionStateHolder].
 *
 * The catalog (tier filter, archive) is Android-only; every gameplay decision
 * (progress, completion, publishing, grading) stays in `shared/`.
 */
class NewspaperViewModel(
    private val editionHolder: EditionStateHolder,
    private val contentStore: NewspaperContentStore,
) : ViewModel() {

    private val _uiState = MutableStateFlow(NewspaperUiState())
    val uiState: StateFlow<NewspaperUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            editionHolder.state.collect { session ->
                _uiState.update { it.copy(session = session) }
            }
        }
        viewModelScope.launch {
            editionHolder.effects.collect { effect ->
                val message = when (effect) {
                    is EditionEffect.AutoSaved -> "記事 完了 · ${effect.percentComplete}% 保存ずみ。"
                    is EditionEffect.EditionCompleted -> "ぜん号 完成 — 「発行済」スタンプがおかれました。"
                    is EditionEffect.Published -> "発行済 · 号外ラックにのりました。"
                    is EditionEffect.ShowError -> effect.message
                    is EditionEffect.BlockCompleted -> null
                }
                if (message != null) {
                    _uiState.update { it.copy(statusMessage = message) }
                }
            }
        }
        loadCatalog()
    }

    /** Switch the edition-selector tier filter (Milestone 7 chip row). */
    fun selectJlptFilter(level: JlptFilter) = onEvent(NewspaperUiEvent.SelectJlptFilter(level))

    fun onEvent(event: NewspaperUiEvent) {
        when (event) {
            is NewspaperUiEvent.SelectJlptFilter -> _uiState.update {
                it.copy(selectedJlptFilter = event.filter, selectedEditionId = null)
            }

            is NewspaperUiEvent.OpenEdition -> {
                _uiState.update {
                    it.copy(selectedEditionId = event.editionId, statusMessage = null)
                }
                editionHolder.openEdition(event.editionId)
            }

            NewspaperUiEvent.CloseEdition -> {
                _uiState.update { it.copy(selectedEditionId = null, statusMessage = null) }
                loadCatalog()
            }

            NewspaperUiEvent.ToggleArchive -> _uiState.update {
                it.copy(archiveExpanded = !it.archiveExpanded)
            }

            is NewspaperUiEvent.StartBlock -> editionHolder.startBlock(event.blockId)
            NewspaperUiEvent.CloseMinigame -> editionHolder.closeMinigame()
            is NewspaperUiEvent.SolveBlock -> editionHolder.submitBlock(
                blockId = event.blockId,
                result = com.dailybabel.shared.domain.srs.SrsReviewResult(
                    // A desk only counts as first-try-clean when no rejected
                    // attempt preceded the solve (spec 12 §1 rule 2).
                    firstTrySuccess = event.wrongAttempts == 0,
                    usedHint = event.usedHint,
                    wrongOrderCount = event.wrongAttempts,
                ),
            )

            NewspaperUiEvent.GoToPress -> editionHolder.goToPress()
            NewspaperUiEvent.ReturnToDashboard -> editionHolder.returnToDashboard()
            NewspaperUiEvent.DismissStatus -> _uiState.update { it.copy(statusMessage = null) }
        }
    }

    private fun loadCatalog() {
        viewModelScope.launch {
            runCatching { contentStore.editions() }
                .onSuccess { rows ->
                    _uiState.update {
                        it.copy(
                            editions = rows.map { edition -> edition.toNewspaperEdition() },
                            isLoadingCatalog = false,
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            isLoadingCatalog = false,
                            statusMessage = error.message ?: "号外の一覧をよみこめませんでした。",
                        )
                    }
                }
        }
    }
}

// ---------------------------------------------------------------------------
// shared -> UI projection
// ---------------------------------------------------------------------------

private fun EditionSummary.toNewspaperEdition(): NewspaperEdition = NewspaperEdition(
    editionId = editionId,
    tier = JlptTier.entries.firstOrNull { it.label.equals(jlptLevel, ignoreCase = true) }
        ?: JlptTier.N5,
    editionNumber = editionNumber,
    titleMarkup = titleTarget,
    gloss = titleGloss,
    section = sectionType,
    isBenchmark = isBenchmarkTest,
    sceneBadgeId = sceneBadgeId,
    isPublished = isPublished,
)

/**
 * Hydrate one persisted block into its renderer model.
 *
 * Nothing is invented: every string shown comes from `newspaper_blocks` or its
 * decoded payload. An unknown payload is dropped instead of mislabelled.
 */
fun NewspaperBlockDto.toUiBlock(solved: Boolean): NewspaperBlockUi? = when (val data = payload) {
    is MinigamePayload.HeadlinePress -> {
        val ordered = data.tiles.sortedBy { it.slotIndex }
        val pieces = ordered.map { it.surface } + data.distractorTiles.map { it.surface }
        // v5.1 (DEF-04): render the tray in the baked shuffled order when the
        // payload carries one; old payloads keep the identity fallback.
        val tray = data.trayOrder
            .filter { it in pieces.indices }
            .map { pieces[it] }
            .ifEmpty { pieces }
            .filter { it.isNotBlank() }
        HeadlinePressBlock(
            blockId = blockId,
            solved = solved,
            prompt = "活字盤から、見出しを組んでください。",
            slots = ordered.indices.map { "${it + 1}" },
            // Repeated particles are distinct physical tiles: never dedupe.
            tray = tray,
            solution = ordered.map { it.surface },
            sceneBadgeId = data.sceneBadgeId.ifBlank { "bulletin" },
        )
    }

    is MinigamePayload.KanjiMagnifier -> KanjiMagnifierBlock(
        blockId = blockId,
        solved = solved,
        jukugo = data.targetSpan.surface?.takeIf { it.isNotBlank() } ?: targetText,
        sentenceMarkup = phoneticMarkup?.takeIf { it.isNotBlank() }
            ?: data.contextSentence.takeIf { it.isNotBlank() }
            ?: targetText,
        gloss = englishTranslation,
        // v5.1 (DEF-03): use the baked option order (answer off index 0);
        // pre-v5.1 payloads fall back to correct-first assembly.
        readingOptions = data.readingOptions
            .filter { it.isNotBlank() }
            .distinct()
            .ifEmpty {
                (listOf(data.correctReading) + data.distractors)
                    .filter { it.isNotBlank() }
                    .distinct()
            },
        correctReading = data.correctReading,
        wordId = kanjiItemId(data.targetSpan.surface ?: targetText),
    )

    is MinigamePayload.RedPen -> RedPenBlock(
        blockId = blockId,
        solved = solved,
        draftMarkup = phoneticMarkup?.takeIf { it.isNotBlank() }
            ?: data.draftSentence.takeIf { it.isNotBlank() }
            ?: targetText,
        errorMarkup = data.mutatedToken.takeIf { it.isNotBlank() }
            ?: data.errorSpan.surface
            ?: data.errorSpan.expected
            ?: "",
        options = data.options.map { option ->
            val correct = option == data.correctToken ||
                (data.correctToken.isBlank() && option == data.errorSpan.expected)
            RedPenOption(
                text = option,
                diagnostic = if (correct) {
                    "このつぎかたで、てにをはがもどります。"
                } else {
                    "このかたちでは、つながりがなおせません。"
                },
                isCorrect = correct,
            )
        },
        diagnosticJa = data.diagnosticJa,
    )

    is MinigamePayload.QuoteVsColumn -> {
        val tiles = data.strips
            .mapIndexed { index, strip ->
                QuoteTile(
                    id = "strip-$index",
                    text = strip.text,
                    belongsToInterview = strip.register.equals("spoken", ignoreCase = true),
                )
            }
            .ifEmpty {
                val quoteSurface = data.quoteSpan?.surface?.takeIf { it.isNotBlank() }
                val evidenceSurface = data.evidenceSpan.surface?.takeIf { it.isNotBlank() }
                buildList {
                    if (quoteSurface != null) {
                        add(QuoteTile(id = "quote", text = quoteSurface, belongsToInterview = true))
                    }
                    if (evidenceSurface != null && evidenceSurface != quoteSurface) {
                        add(
                            QuoteTile(
                                id = "evidence",
                                text = evidenceSurface,
                                belongsToInterview = false,
                            ),
                        )
                    }
                }
            }
        QuoteVsColumnBlock(
            blockId = blockId,
            solved = solved,
            columnQuote = data.strips.firstOrNull {
                it.register.equals("written", ignoreCase = true)
            }?.text ?: data.columnClaim,
            interviewQuote = data.strips.firstOrNull {
                it.register.equals("spoken", ignoreCase = true)
            }?.text ?: data.evidenceSpan.surface ?: targetText,
            tiles = tiles,
        )
    }

    is MinigamePayload.Anaphora -> {
        val correct = data.antecedent?.takeIf { it.isNotBlank() }
            ?: data.answer.takeIf { it.isNotBlank() }
            ?: targetText
        ReferenceLinkerBlock(
            blockId = blockId,
            solved = solved,
            paragraphMarkup = phoneticMarkup?.takeIf { it.isNotBlank() }
                ?: data.paragraphText.takeIf { it.isNotBlank() }
                ?: targetText,
            verb = data.pronoun?.takeIf { it.isNotBlank() } ?: data.answer,
            // v5.1 (DEF-06): project the payload's shuffled candidate spans
            // (≥2, answer off first position) instead of inventing a 2-item
            // list from just the antecedent + pronoun.
            nounOptions = data.candidateSpans
                .mapNotNull { it.surface?.takeIf { s -> s.isNotBlank() } }
                .distinct()
                .ifEmpty {
                    listOfNotNull(
                        data.antecedent?.takeIf { it.isNotBlank() },
                        data.pronoun?.takeIf { it.isNotBlank() },
                    )
                }
                .ifEmpty { listOf(correct) },
            correctNoun = correct,
        )
    }

    is MinigamePayload.TheRip -> {
        val cards = data.cards
            .mapIndexed { index, card ->
                ClippingCard(
                    id = "clip-$index",
                    targetMarkup = if (card.reading.isBlank()) {
                        card.surface
                    } else {
                        "[${card.surface}|${card.reading}]"
                    },
                    gloss = data.headlineGloss,
                    stage = 1,
                )
            }
            .ifEmpty {
                data.summarySlots.map { slot ->
                    ClippingCard(
                        id = "slot-${slot.slotIndex}",
                        targetMarkup = slot.surface,
                        gloss = data.headlineGloss,
                        stage = 1,
                    )
                }
            }
            .ifEmpty {
                listOfNotNull(
                    data.clippingSpan.surface?.takeIf { it.isNotBlank() }?.let { surface ->
                        ClippingCard(
                            id = "clip",
                            targetMarkup = surface,
                            gloss = data.headlineGloss,
                            stage = 1,
                        )
                    },
                )
            }
        MorningClippingBlock(blockId = blockId, solved = solved, cards = cards)
    }

    is MinigamePayload.Unknown -> null
}

/** Deep-link id for THE RIP: `kanji:<glyph>`, or the lexical row as a fallback. */
private fun kanjiItemId(surface: String): String {
    val glyph = surface.firstOrNull { it in '\u4E00'..'\u9FFF' } ?: return "lex:$surface"
    return "kanji:$glyph"
}
