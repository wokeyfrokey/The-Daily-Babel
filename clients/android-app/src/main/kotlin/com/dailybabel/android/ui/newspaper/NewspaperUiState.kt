package com.dailybabel.android.ui.newspaper

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    val editionId: Int,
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
    val blockId: String
    val kind: MinigameKind
    val solved: Boolean
}

@Immutable
data class MorningClippingBlock(
    override val blockId: String,
    override val solved: Boolean,
    val cards: List<ClippingCard>
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.MorningClipping
}

@Immutable
data class HeadlinePressBlock(
    override val blockId: String,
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
    override val blockId: String,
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
    override val blockId: String,
    override val solved: Boolean,
    val draftMarkup: String,
    val errorMarkup: String,
    val options: List<RedPenOption>
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.RedPen
}

@Immutable
data class QuoteVsColumnBlock(
    override val blockId: String,
    override val solved: Boolean,
    val columnQuote: String,
    val interviewQuote: String,
    val tiles: List<QuoteTile>
) : NewspaperBlockUi {
    override val kind: MinigameKind = MinigameKind.QuoteVsColumn
}

@Immutable
data class ReferenceLinkerBlock(
    override val blockId: String,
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
    val activeEditionId: Int? = null,
    val blocks: List<NewspaperBlockUi> = emptyList(),
    val publishedEditionIds: Set<Int> = setOf(101),
    /** Per-edition solved-block memory so re-opening an edition restores progress. */
    val solvedByEdition: Map<Int, Set<String>> = emptyMap(),
    val archiveExpanded: Boolean = false,
    val lastSolvedMessage: String? = null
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
        get() = if (blocks.isEmpty()) {
            0
        } else {
            ((blocks.count { it.solved }.toFloat() / blocks.size) * 100f)
                .roundToInt()
                .coerceIn(0, 100)
        }

    fun isPublished(editionId: Int): Boolean = editionId in publishedEditionIds
}

sealed interface NewspaperUiEvent {
    data class SelectTier(val tier: JlptTier) : NewspaperUiEvent
    data class OpenEdition(val editionId: Int) : NewspaperUiEvent
    data object CloseEdition : NewspaperUiEvent
    data object ToggleArchive : NewspaperUiEvent
    data class SolveBlock(val blockId: String) : NewspaperUiEvent
    data object DismissSolvedMessage : NewspaperUiEvent
}

class NewspaperViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(NewspaperUiState())
    val uiState: StateFlow<NewspaperUiState> = _uiState.asStateFlow()

    fun onEvent(event: NewspaperUiEvent) {
        when (event) {
            is NewspaperUiEvent.SelectTier -> _uiState.update {
                it.copy(tier = event.tier, activeEditionId = null, blocks = emptyList())
            }

            is NewspaperUiEvent.OpenEdition -> {
                val edition = _uiState.value.editions.firstOrNull { it.editionId == event.editionId }
                    ?: return
                _uiState.update { state ->
                    val solvedIds = state.solvedByEdition[edition.editionId].orEmpty()
                    state.copy(
                        activeEditionId = edition.editionId,
                        blocks = DemoBlocks.map { block ->
                            if (block.blockId in solvedIds) block.markSolved() else block
                        },
                        lastSolvedMessage = null
                    )
                }
            }

            NewspaperUiEvent.CloseEdition -> _uiState.update {
                it.copy(activeEditionId = null, blocks = emptyList(), lastSolvedMessage = null)
            }

            NewspaperUiEvent.ToggleArchive -> _uiState.update {
                it.copy(archiveExpanded = !it.archiveExpanded)
            }

            is NewspaperUiEvent.SolveBlock -> _uiState.update { state ->
                val updated = state.blocks.map { block ->
                    if (block.blockId == event.blockId) block.markSolved() else block
                }
                val complete = updated.isNotEmpty() && updated.all { it.solved }
                val editionId = state.activeEditionId
                val solvedIds = state.solvedByEdition.toMutableMap()
                if (editionId != null) {
                    solvedIds[editionId] = solvedIds[editionId].orEmpty() + event.blockId
                }
                val published = if (complete && editionId != null) {
                    state.publishedEditionIds + editionId
                } else {
                    state.publishedEditionIds
                }
                state.copy(
                    blocks = updated,
                    solvedByEdition = solvedIds,
                    publishedEditionIds = published,
                    lastSolvedMessage = if (complete) {
                        "Edition complete — the Published stamp is inked."
                    } else {
                        "Block cleared. Progress saved."
                    }
                )
            }

            NewspaperUiEvent.DismissSolvedMessage -> _uiState.update {
                it.copy(lastSolvedMessage = null)
            }
        }
    }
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
            editionId = 101 + index * 10,
            tier = tier,
            editionNumber = 12 + index,
            titleMarkup = "[静|しず]かな[朝|あさ]の[市場|いちば]",
            gloss = "A quiet morning at the market",
            section = "Bulletin",
            isBenchmark = false
        ),
        NewspaperEdition(
            editionId = 102 + index * 10,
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
        blockId = "blk-clipping",
        solved = false,
        cards = listOf(
            ClippingCard("clip-1", "[約束|やくそく]", "a promise", stage = 2),
            ClippingCard("clip-2", "[梅雨|つゆ]", "rainy season", stage = 1),
            ClippingCard("clip-3", "[活気|かっき]", "liveliness", stage = 3)
        )
    ),
    HeadlinePressBlock(
        blockId = "blk-headline",
        solved = false,
        prompt = "Assemble the headline from the Typesetter Tray.",
        slots = listOf("①", "②", "③"),
        tray = listOf("早く", "市場は", "開く"),
        solution = listOf("市場は", "早く", "開く")
    ),
    KanjiMagnifierBlock(
        blockId = "blk-magnifier",
        solved = false,
        jukugo = "朝市",
        sentenceMarkup = "[朝市|あさいち]は[午前|ごぜん][五時|ごじ]に[始|はじ]まる。",
        gloss = "The morning market opens at five.",
        readingOptions = listOf("あさいち", "ちょうし", "あさし"),
        correctReading = "あさいち",
        wordId = "lex-0455"
    ),
    RedPenBlock(
        blockId = "blk-redpen",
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
        blockId = "blk-quote",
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
        blockId = "blk-linker",
        solved = false,
        paragraphMarkup = "[駅員|えきいん]は[傘|かさ]を[拾|ひろ]った。[彼|かれ]は[忘|わす]れ[物|もの]の[棚|たな]に[置|お]いた。",
        verb = "置いた",
        nounOptions = listOf("傘", "駅員", "棚"),
        correctNoun = "傘"
    )
)
