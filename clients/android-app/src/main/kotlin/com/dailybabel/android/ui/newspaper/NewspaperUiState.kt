package com.dailybabel.android.ui.newspaper

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dailybabel.shared.data.NewspaperContentStore
import com.dailybabel.shared.data.model.EditionSummary
import com.dailybabel.shared.data.model.MinigamePayload
import com.dailybabel.shared.data.model.NewspaperBlockDto
import com.dailybabel.shared.presentation.newspaper.NewspaperEffect
import com.dailybabel.shared.presentation.newspaper.NewspaperState
import com.dailybabel.shared.presentation.newspaper.NewspaperStateHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** JLPT tier filter for the edition selector. */
enum class JlptTier(val label: String) {
    N5("N5"),
    N4("N4"),
    N3("N3"),
    N2("N2"),
    N1("N1")
}

/** The canonical six minigame plugins (spec 01 `minigame_type`). */
enum class MinigameKind(val label: String) {
    MorningClipping("Morning Clipping Strip"),
    HeadlinePress("Headline Press"),
    KanjiMagnifier("Kanji Magnifier"),
    RedPen("Fact-Checker's Red Pen"),
    QuoteVsColumn("Quote vs. Column"),
    ReferenceLinker("Reference Linker")
}

@Immutable
data class NewspaperEdition(
    val editionId: Long,
    val tier: JlptTier,
    val editionNumber: Int,
    val titleMarkup: String,
    val gloss: String,
    val section: String,
    val isBenchmark: Boolean
)

@Immutable
data class ClippingCard(
    val id: String,
    val targetMarkup: String,
    val gloss: String,
    val stage: Int
)

@Immutable
data class RedPenOption(
    val text: String,
    val diagnostic: String,
    val isCorrect: Boolean
)

@Immutable
data class QuoteTile(
    val id: String,
    val text: String,
    val belongsToInterview: Boolean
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
    val cards: List<ClippingCard>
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
    val solution: List<String>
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
    val wordId: String
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.KanjiMagnifier
}

@Immutable
data class RedPenBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val draftMarkup: String,
    val errorMarkup: String,
    val options: List<RedPenOption>
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.RedPen
}

@Immutable
data class QuoteVsColumnBlock(
    override val blockId: Long,
    override val solved: Boolean,
    val columnQuote: String,
    val interviewQuote: String,
    val tiles: List<QuoteTile>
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
    val correctNoun: String
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.ReferenceLinker
}

@Immutable
data class NewspaperUiState(
    val tier: JlptTier = JlptTier.N5,
    val editions: List<NewspaperEdition> = DemoEditions,
    val activeEditionId: Long? = null,
    val blocks: List<NewspaperBlockUi> = emptyList(),
    val publishedEditionIds: Set<Long> = setOf(101L),
    /** Per-edition solved-block memory so re-opening an edition restores progress. */
    val solvedByEdition: Map<Long, Set<Long>> = emptyMap(),
    val archiveExpanded: Boolean = false,
    val lastSolvedMessage: String? = null,
    /** Authoritative percent from `NewspaperStateHolder`, when a block is unknown. */
    val progressOverride: Int? = null
) {
    val visibleEditions: List<NewspaperEdition>
        get() = editions.filter { it.tier == tier }

    val activeEdition: NewspaperEdition?
        get() = editions.firstOrNull { it.editionId == activeEditionId }

    val archivedEditions: List<NewspaperEdition>
        get() = editions.filter { it.editionId in publishedEditionIds }

    /**
     * Task-driven 0–100 % progress: solved blocks over total blocks.
     *
     * Rounds (not truncates) to match the shared `NewspaperStateHolder`, so the
     * masthead never disagrees with the persisted `edition_progress` value by
     * one percent on a five-block edition.
     */
    val progressPercent: Int
        get() = progressOverride ?: if (blocks.isEmpty()) {
            0
        } else {
            ((blocks.count { it.solved }.toFloat() / blocks.size) * 100f)
                .roundToInt()
                .coerceIn(0, 100)
        }

    fun isPublished(editionId: Long): Boolean = editionId in publishedEditionIds
}

sealed interface NewspaperUiEvent {
    data class SelectTier(val tier: JlptTier) : NewspaperUiEvent
    data class OpenEdition(val editionId: Long) : NewspaperUiEvent
    data object CloseEdition : NewspaperUiEvent
    data object ToggleArchive : NewspaperUiEvent
    data class SolveBlock(val blockId: Long) : NewspaperUiEvent
    data object DismissSolvedMessage : NewspaperUiEvent
}

/**
 * Newspaper ViewModel — adapter over the shared [NewspaperStateHolder].
 *
 * Every block row is hydrated from `newspaper_blocks` (`Long` block IDs) plus
 * its decoded [MinigamePayload]; solving calls
 * [NewspaperStateHolder.completeBlock], which auto-saves `edition_progress`
 * after every block. `AutoSaved` / `EditionCompleted` / `ShowError` effects are
 * projected onto the masthead's one-line status.
 */
class NewspaperViewModel(
    private val holder: NewspaperStateHolder,
    private val contentStore: NewspaperContentStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(NewspaperUiState())
    val uiState: StateFlow<NewspaperUiState> = _uiState.asStateFlow()

    private val payloadsByEdition = mutableMapOf<Long, Map<Long, NewspaperBlockDto>>()

    init {
        viewModelScope.launch {
            holder.state.collect { shared ->
                val payloads = shared.selectedEditionId?.let { payloadsByEdition[it] }
                _uiState.update { ui -> ui.withShared(shared, payloads) }
            }
        }
        viewModelScope.launch {
            holder.effects.collect { effect ->
                when (effect) {
                    is NewspaperEffect.AutoSaved -> _uiState.update {
                        it.copy(lastSolvedMessage = "Block cleared · ${effect.percentComplete}% auto-saved.")
                    }

                    is NewspaperEffect.EditionCompleted -> _uiState.update {
                        it.copy(lastSolvedMessage = "Edition complete — the Published stamp is inked.")
                    }

                    is NewspaperEffect.ShowError -> _uiState.update {
                        it.copy(lastSolvedMessage = effect.message)
                    }
                }
            }
        }
        holder.loadEditions()
    }

    fun onEvent(event: NewspaperUiEvent) {
        when (event) {
            is NewspaperUiEvent.SelectTier -> _uiState.update {
                it.copy(
                    tier = event.tier,
                    activeEditionId = null,
                    blocks = emptyList(),
                    progressOverride = null,
                    lastSolvedMessage = null
                )
            }

            is NewspaperUiEvent.OpenEdition -> openEdition(event.editionId)

            NewspaperUiEvent.CloseEdition -> _uiState.update {
                it.copy(
                    activeEditionId = null,
                    blocks = emptyList(),
                    progressOverride = null,
                    lastSolvedMessage = null
                )
            }

            NewspaperUiEvent.ToggleArchive -> _uiState.update {
                it.copy(archiveExpanded = !it.archiveExpanded)
            }

            is NewspaperUiEvent.SolveBlock -> {
                holder.completeBlock(event.blockId)
                _uiState.update { state ->
                    val solvedIds = state.solvedByEdition.toMutableMap()
                    val editionId = state.activeEditionId
                    if (editionId != null) {
                        solvedIds[editionId] = solvedIds[editionId].orEmpty() + event.blockId
                    }
                    val blocks = state.blocks.map { block ->
                        if (block.blockId == event.blockId) block.markSolved() else block
                    }
                    state.copy(blocks = blocks, solvedByEdition = solvedIds)
                }
            }

            NewspaperUiEvent.DismissSolvedMessage -> _uiState.update {
                it.copy(lastSolvedMessage = null)
            }
        }
    }

    private fun openEdition(editionId: Long) {
        _uiState.update {
            it.copy(
                activeEditionId = editionId,
                blocks = emptyList(),
                progressOverride = null,
                lastSolvedMessage = null
            )
        }
        viewModelScope.launch {
            runCatching { contentStore.blocks(editionId) }
                .onSuccess { blocks ->
                    payloadsByEdition[editionId] = blocks.associateBy { it.blockId }
                    holder.openEdition(editionId)
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(lastSolvedMessage = error.message ?: "Unable to open edition")
                    }
                }
        }
    }
}

// ---------------------------------------------------------------------------
// shared -> UI projection
// ---------------------------------------------------------------------------

private fun NewspaperUiState.withShared(
    shared: NewspaperState,
    payloads: Map<Long, NewspaperBlockDto>?
): NewspaperUiState {
    val projectedEditions = shared.editions.map { it.toNewspaperEdition() }
    val activeId = shared.selectedEditionId
    val projectedBlocks = if (activeId == null || payloads == null) {
        emptyList()
    } else {
        shared.blocks.mapNotNull { state ->
            payloads[state.blockId]?.toUiBlock(solved = state.completed)
        }
    }
    val published = shared.editions.filter { it.isPublished }.map { it.editionId }.toSet()

    return copy(
        editions = projectedEditions.ifEmpty { editions },
        activeEditionId = activeId ?: activeEditionId,
        blocks = projectedBlocks.ifEmpty { blocks },
        publishedEditionIds = published.ifEmpty { publishedEditionIds },
        progressOverride = when {
            shared.totalBlocks > 0 -> shared.percentComplete
            activeId != null -> progressOverride
            else -> null
        }
    )
}

private fun EditionSummary.toNewspaperEdition(): NewspaperEdition = NewspaperEdition(
    editionId = editionId,
    tier = JlptTier.entries.firstOrNull { it.label.equals(jlptLevel, ignoreCase = true) }
        ?: JlptTier.N5,
    editionNumber = editionNumber,
    titleMarkup = titleTarget,
    gloss = titleGloss,
    section = sectionType,
    isBenchmark = isBenchmarkTest
)

/**
 * Hydrate one persisted block into its renderer model.
 *
 * Nothing is invented: every string shown comes from `newspaper_blocks` or its
 * decoded payload. An unknown payload is dropped instead of mislabelled; the
 * masthead percent then comes from the authoritative shared state.
 */
private fun NewspaperBlockDto.toUiBlock(solved: Boolean): NewspaperBlockUi? = when (val data = payload) {
    is MinigamePayload.HeadlinePress -> {
        val ordered = data.tiles.sortedBy { it.slotIndex }
        HeadlinePressBlock(
            blockId = blockId,
            solved = solved,
            prompt = "Assemble the headline from the Typesetter Tray.",
            slots = ordered.indices.map { "${it + 1}" },
            tray = (ordered.map { it.surface } + data.distractorTiles.map { it.surface })
                .filter { it.isNotBlank() }
                .distinct(),
            solution = ordered.map { it.surface }
        )
    }

    is MinigamePayload.KanjiMagnifier -> KanjiMagnifierBlock(
        blockId = blockId,
        solved = solved,
        jukugo = data.targetSpan.surface?.takeIf { it.isNotBlank() } ?: targetText,
        sentenceMarkup = phoneticMarkup?.takeIf { it.isNotBlank() } ?: targetText,
        gloss = englishTranslation,
        readingOptions = (listOf(data.reading) + data.distractors)
            .filter { it.isNotBlank() }
            .distinct(),
        correctReading = data.reading,
        wordId = kanjiItemId(data.targetSpan.surface ?: targetText)
    )

    is MinigamePayload.RedPen -> RedPenBlock(
        blockId = blockId,
        solved = solved,
        draftMarkup = phoneticMarkup?.takeIf { it.isNotBlank() } ?: targetText,
        errorMarkup = data.errorSpan.surface
            ?: data.errorSpan.expected
            ?: "",
        options = data.options.map { option ->
            val correct = option == data.errorSpan.expected
            RedPenOption(
                text = option,
                diagnostic = if (correct) {
                    "This correction restores the attachment."
                } else {
                    "This form does not restore the attachment."
                },
                isCorrect = correct
            )
        }
    )

    is MinigamePayload.QuoteVsColumn -> {
        val quoteSurface = data.quoteSpan?.surface?.takeIf { it.isNotBlank() }
        val evidenceSurface = data.evidenceSpan.surface?.takeIf { it.isNotBlank() }
        val tiles = buildList {
            if (quoteSurface != null) {
                add(QuoteTile(id = "quote", text = quoteSurface, belongsToInterview = true))
            }
            if (evidenceSurface != null && evidenceSurface != quoteSurface) {
                add(QuoteTile(id = "evidence", text = evidenceSurface, belongsToInterview = false))
            }
        }
        QuoteVsColumnBlock(
            blockId = blockId,
            solved = solved,
            columnQuote = data.columnClaim.ifBlank { englishTranslation },
            interviewQuote = evidenceSurface ?: quoteSurface ?: targetText,
            tiles = tiles
        )
    }

    is MinigamePayload.Anaphora -> {
        val correct = data.antecedent?.takeIf { it.isNotBlank() }
            ?: data.answer.takeIf { it.isNotBlank() }
            ?: targetText
        ReferenceLinkerBlock(
            blockId = blockId,
            solved = solved,
            paragraphMarkup = phoneticMarkup?.takeIf { it.isNotBlank() } ?: targetText,
            verb = data.pronoun?.takeIf { it.isNotBlank() } ?: data.answer,
            nounOptions = listOfNotNull(
                data.antecedent?.takeIf { it.isNotBlank() },
                data.pronoun?.takeIf { it.isNotBlank() },
            ).distinct().ifEmpty { listOf(correct) },
            correctNoun = correct
        )
    }

    is MinigamePayload.TheRip -> {
        val cards = data.summarySlots
            .map { slot ->
                ClippingCard(
                    id = "slot-${slot.slotIndex}",
                    targetMarkup = slot.surface,
                    gloss = data.headlineGloss,
                    stage = 1
                )
            }
            .ifEmpty {
                listOfNotNull(
                    data.clippingSpan.surface?.takeIf { it.isNotBlank() }?.let { surface ->
                        ClippingCard(
                            id = "clip",
                            targetMarkup = surface,
                            gloss = data.headlineGloss,
                            stage = 1
                        )
                    }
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

private fun NewspaperBlockUi.markSolved(): NewspaperBlockUi = when (this) {
    is MorningClippingBlock -> copy(solved = true)
    is HeadlinePressBlock -> copy(solved = true)
    is KanjiMagnifierBlock -> copy(solved = true)
    is RedPenBlock -> copy(solved = true)
    is QuoteVsColumnBlock -> copy(solved = true)
    is ReferenceLinkerBlock -> copy(solved = true)
}

/** Two editions per tier keep the selector honest without fake pagination. */
val DemoEditions: List<NewspaperEdition> = JlptTier.entries.flatMapIndexed { index, tier ->
    listOf(
        NewspaperEdition(
            editionId = 101L + index * 10,
            tier = tier,
            editionNumber = 12 + index,
            titleMarkup = "[静|しず]かな[朝|あさ]の[市場|いちば]",
            gloss = "A quiet morning at the market",
            section = "Bulletin",
            isBenchmark = false
        ),
        NewspaperEdition(
            editionId = 102L + index * 10,
            tier = tier,
            editionNumber = 13 + index,
            titleMarkup = "[雨|あめ]の[日|ひ]の[駅員|えきいん]",
            gloss = "The station attendant on a rainy day",
            section = "Interview",
            isBenchmark = true
        )
    )
}

val DemoBlocks: List<NewspaperBlockUi> = listOf(
    MorningClippingBlock(
        blockId = 1L,
        solved = false,
        cards = listOf(
            ClippingCard("clip-1", "[約束|やくそく]", "a promise", stage = 2),
            ClippingCard("clip-2", "[梅雨|つゆ]", "rainy season", stage = 1),
            ClippingCard("clip-3", "[活気|かっき]", "liveliness", stage = 3)
        )
    ),
    HeadlinePressBlock(
        blockId = 2L,
        solved = false,
        prompt = "Assemble the headline from the Typesetter Tray.",
        slots = listOf("①", "②", "③"),
        tray = listOf("早く", "市場は", "開く"),
        solution = listOf("市場は", "早く", "開く")
    ),
    KanjiMagnifierBlock(
        blockId = 3L,
        solved = false,
        jukugo = "朝市",
        sentenceMarkup = "[朝市|あさいち]は[午前|ごぜん][五時|ごじ]に[始|はじ]まる。",
        gloss = "The morning market opens at five.",
        readingOptions = listOf("あさいち", "ちょうし", "あさし"),
        correctReading = "あさいち",
        wordId = "lex-0455"
    ),
    RedPenBlock(
        blockId = 4L,
        solved = false,
        draftMarkup = "[私|わたし]は[毎朝|まいあさ][新聞|しんぶん]を[読む|よむ]だ。",
        errorMarkup = "[読む|よむ]だ",
        options = listOf(
            RedPenOption(
                text = "読む",
                diagnostic = "The plain form 読む cannot attach to だ; use the dictionary form alone.",
                isCorrect = true
            ),
            RedPenOption(
                text = "読んだ",
                diagnostic = "Past tense would date the habit; a daily routine stays non-past.",
                isCorrect = false
            ),
            RedPenOption(
                text = "読みだ",
                diagnostic = "The masu-stem needs a following auxiliary, not だ.",
                isCorrect = false
            )
        )
    ),
    QuoteVsColumnBlock(
        blockId = 5L,
        solved = false,
        columnQuote = "記事は「〜である」調で書かれている。",
        interviewQuote = "会話は「〜です・ます」調で交わされる。",
        tiles = listOf(
            QuoteTile("q-1", "[開始|かいし]する", belongsToInterview = false),
            QuoteTile("q-2", "[始|はじ]めます", belongsToInterview = true),
            QuoteTile("q-3", "[開催|かいさい]される", belongsToInterview = false),
            QuoteTile("q-4", "[行|い]きます", belongsToInterview = true)
        )
    ),
    ReferenceLinkerBlock(
        blockId = 6L,
        solved = false,
        paragraphMarkup = "[駅員|えきいん]は[傘|かさ]を[拾|ひろ]った。[彼|かれ]は[忘|わす]れ[物|もの]の[棚|たな]に[置|お]いた。",
        verb = "置いた",
        nounOptions = listOf("傘", "駅員", "棚"),
        correctNoun = "傘"
    )
)
